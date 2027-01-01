package net.gegy1000.psf.server.spacecraft;

import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.util.RandomSource;

/**
 * Server-side state machine for the original orbital space laser.
 *
 * <p>The original module charges from spacecraft batteries at 250 energy per
 * tick, then spends five seconds firing at the selected surface target. The
 * orbital owner supplies the energy actually extracted for this tick and
 * resolves the target's surface position. This class deliberately has no
 * world or networking dependency: its events are applied by the orbital
 * runtime, which owns persistence, dimension routing and client effects.</p>
 */
public final class SpaceLaserRuntime {
    public static final int ENERGY_PER_TICK = 250;
    public static final int FIRE_DELAY_TICKS = 5 * 20;
    public static final double MAX_TARGET_DISTANCE_SQUARED = 4096.0D;

    public enum Strength {
        LOW(0.5D),
        NORMAL(1.0D),
        HIGH(2.0D);

        private final double multiplier;

        Strength(double multiplier) {
            this.multiplier = multiplier;
        }

        public double multiplier() {
            return multiplier;
        }

        public int requiredEnergy() {
            return (int) (100_000 * multiplier);
        }
    }

    public enum BeamState {
        CHARGING,
        FIRING,
        IMPACT,
        COMPLETE
    }

    public sealed interface Event permits BeamEvent, ExplosionEvent {}

    public record BeamEvent(BlockPos target, BeamState state) implements Event {
        public BeamEvent {
            target = Objects.requireNonNull(target).immutable();
            Objects.requireNonNull(state);
        }
    }

    public record ExplosionEvent(BlockPos position, float strength) implements Event {
        public ExplosionEvent {
            position = Objects.requireNonNull(position).immutable();
            if (!Float.isFinite(strength) || strength <= 0.0F) {
                throw new IllegalArgumentException("Explosion strength must be positive and finite");
            }
        }
    }

    private Strength strength;
    private BlockPos target;
    private int storedCharge;
    private int fireTicks;

    public SpaceLaserRuntime() {
        this(Strength.NORMAL, null, 0, 0);
    }

    public SpaceLaserRuntime(Strength strength, BlockPos target, int storedCharge, int fireTicks) {
        this.strength = Objects.requireNonNull(strength);
        if (storedCharge < 0 || fireTicks < 0 || fireTicks > FIRE_DELAY_TICKS) {
            throw new IllegalArgumentException("Invalid space laser progress");
        }
        this.target = target == null ? null : target.immutable();
        this.storedCharge = storedCharge;
        this.fireTicks = fireTicks;
        if (this.target == null && (storedCharge != 0 || fireTicks != 0)) {
            throw new IllegalArgumentException("Inactive laser cannot retain charge or firing progress");
        }
    }

    /** Serialises active targeting and charge progress for the orbital save record. */
    public net.minecraft.nbt.CompoundTag save() {
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        tag.putString("strength", strength.name());
        tag.putBoolean("active", target != null);
        if (target != null) {
            tag.putInt("target_x", target.getX());
            tag.putInt("target_y", target.getY());
            tag.putInt("target_z", target.getZ());
        }
        tag.putInt("stored_charge", storedCharge);
        tag.putInt("fire_ticks", fireTicks);
        return tag;
    }

    /** Loads persisted laser state, rejecting invalid enum/progress combinations. */
    public static SpaceLaserRuntime load(net.minecraft.nbt.CompoundTag tag) {
        Objects.requireNonNull(tag, "tag");
        Strength strength;
        try {
            strength = Strength.valueOf(tag.getStringOr("strength", Strength.NORMAL.name()));
        } catch (IllegalArgumentException exception) {
            strength = Strength.NORMAL;
        }
        BlockPos target = tag.getBooleanOr("active", false)
                ? new BlockPos(tag.getIntOr("target_x", 0),
                        tag.getIntOr("target_y", 0), tag.getIntOr("target_z", 0))
                : null;
        int charge = Math.max(0, tag.getIntOr("stored_charge", 0));
        int fireTicks = Math.max(0, Math.min(FIRE_DELAY_TICKS, tag.getIntOr("fire_ticks", 0)));
        if (target == null) {
            charge = 0;
            fireTicks = 0;
        }
        return new SpaceLaserRuntime(strength, target, charge, fireTicks);
    }

    public Strength strength() {
        return strength;
    }

    public void setStrength(Strength strength) {
        this.strength = Objects.requireNonNull(strength);
    }

    /**
     * Cancels an active shot and clears its accumulated charge and firing delay.
     * This is an explicit modern control; the original module had no cancel action.
     */
    public List<Event> cancel() {
        if (target == null) return List.of();
        List<Event> events = List.of(new BeamEvent(target, BeamState.COMPLETE));
        target = null;
        storedCharge = 0;
        fireTicks = 0;
        return events;
    }

    public BlockPos target() {
        return target == null ? null : target.immutable();
    }

    public int storedCharge() {
        return storedCharge;
    }

    public int fireTicks() {
        return fireTicks;
    }

    public boolean isActive() {
        return target != null;
    }

    /** Maximum energy the orbital owner should attempt to extract this tick. */
    public int energyNeededThisTick() {
        return target == null || storedCharge >= strength.requiredEnergy()
                ? 0 : ENERGY_PER_TICK;
    }

    /**
     * Selects a target using the original 64-block squared-distance limit.
     * Replacing an active target first emits completion for the old beam.
     */
    public List<Event> activate(BlockPos spacecraftSurface, BlockPos requestedTarget) {
        Objects.requireNonNull(spacecraftSurface);
        Objects.requireNonNull(requestedTarget);
        List<Event> events = new ArrayList<>(2);
        if (target != null) {
            events.add(new BeamEvent(target, BeamState.COMPLETE));
        }
        if (spacecraftSurface.distSqr(requestedTarget) <= MAX_TARGET_DISTANCE_SQUARED) {
            // The legacy module retained accumulated charge and firing delay
            // when retargeted; only the target and client beam state changed.
            target = requestedTarget.immutable();
            events.add(new BeamEvent(target, BeamState.CHARGING));
        }
        // The original implementation left the previous target active when
        // a replacement target was out of range, despite completing its
        // previous client beam indicator. Preserve that observable behaviour.
        return List.copyOf(events);
    }

    /**
     * Advances one orbital tick. energyExtracted must be the amount actually
     * removed from spacecraft batteries during this tick (0..250).
     * landingTarget is the resolved surface-height position for the selected
     * target. Returned events must be applied by the owning orbital runtime.
     */
    public List<Event> tick(int energyExtracted, BlockPos landingTarget, RandomSource random) {
        if (energyExtracted < 0 || energyExtracted > ENERGY_PER_TICK) {
            throw new IllegalArgumentException("Extracted laser energy must be between 0 and 250");
        }
        if (target == null) return List.of();
        Objects.requireNonNull(random, "random");

        List<Event> events = new ArrayList<>(9);
        if (storedCharge < strength.requiredEnergy()) {
            storedCharge = Math.min(strength.requiredEnergy(), storedCharge + energyExtracted);
        }

        if (storedCharge < strength.requiredEnergy()) {
            return List.of();
        }

        Objects.requireNonNull(landingTarget, "landingTarget");
        if (fireTicks == 0) {
            events.add(new BeamEvent(target, BeamState.FIRING));
        }

        if (fireTicks < FIRE_DELAY_TICKS) {
            if (FIRE_DELAY_TICKS - fireTicks < 30
                    && random.nextInt((int) (5.0D / strength.multiplier())) == 0) {
                int offsetX = random.nextInt(7) - 3;
                int offsetZ = random.nextInt(7) - 3;
                events.add(new ExplosionEvent(landingTarget.offset(offsetX, 1, offsetZ), 1.0F));
            }
            fireTicks++;
            return List.copyOf(events);
        }

        BlockPos landing = landingTarget.immutable();
        events.add(new ExplosionEvent(landing, 15.0F));
        if (strength == Strength.NORMAL || strength == Strength.HIGH) {
            events.add(new ExplosionEvent(landing.below(3), 15.0F));
            events.add(new ExplosionEvent(landing.below(6), 15.0F));
        }
        if (strength == Strength.HIGH) {
            events.add(new ExplosionEvent(landing.offset(10, -3, 10), 15.0F));
            events.add(new ExplosionEvent(landing.offset(10, -3, -10), 15.0F));
            events.add(new ExplosionEvent(landing.offset(-10, -3, 10), 15.0F));
            events.add(new ExplosionEvent(landing.offset(-10, -3, -10), 15.0F));
        }
        events.add(new BeamEvent(target, BeamState.IMPACT));
        events.add(new BeamEvent(target, BeamState.COMPLETE));
        target = null;
        storedCharge = 0;
        fireTicks = 0;
        return List.copyOf(events);
    }
}
