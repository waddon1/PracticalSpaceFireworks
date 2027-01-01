package net.gegy1000.psf.server.spacecraft;

import net.gegy1000.psf.server.block.module.ModuleBlockEntity;
import net.gegy1000.psf.server.init.PSFBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Read-only electrical inventory for a controller-owned spacecraft assembly.
 *
 * <p>Solar output is reported as potential generation per game tick. This
 * class does not generate energy while the assembly is sitting in the world;
 * the eventual orbit/flight tick is responsible for applying that output to
 * batteries.</p>
 */
public final class SpacecraftPower {
    private static final LogisticCurve DOWN_CURVE = new LogisticCurve(-0.9D, 0.0D, -80.0D);
    private static final LogisticCurve UP_CURVE = new LogisticCurve(0.9D, 0.0D, -80.0D);

    private SpacecraftPower() {}

    /**
     * Reproduces the original solar-panel celestial-angle response curve.
     * The supplied angle is the world's normalized celestial angle [0, 1].
     */
    public static double solarMultiplier(double celestialAngle) {
        if (!Double.isFinite(celestialAngle) || celestialAngle < 0.0D || celestialAngle > 1.0D) {
            throw new IllegalArgumentException("Celestial angle must be finite and within [0, 1]");
        }
        if (celestialAngle <= 0.5D) {
            return 1.0D + DOWN_CURVE.value(celestialAngle - 0.25D);
        }
        return 0.1D + UP_CURVE.value(celestialAngle - 0.75D);
    }

    private record LogisticCurve(double capacity, double a, double b) {
        private double value(double x) {
            return capacity / (1.0D + Math.exp(a + b * x));
        }
    }

    /**
     * Applies one orbital solar-production tick to the assembly's batteries.
     * This is deliberately explicit rather than called by placed solar-panel
     * block entities: ordinary spacecraft construction must not generate
     * energy until the assembly is in an orbiting runtime.
     *
     * @return energy accepted by batteries during this tick
     */
    public static int generateAndStore(Level level, List<BlockPos> componentPositions,
                                        double celestialAngle) {
        if (level.isClientSide()) {
            throw new IllegalArgumentException("Solar generation must run on the logical server");
        }

        Result stats = inspect(level, componentPositions);
        if (!stats.complete()) return 0;

        int generated = stats.generationAtCelestialAngle(celestialAngle);
        if (generated <= 0 || stats.batteryCount() == 0) return 0;

        int remaining = generated;
        try (Transaction transaction = Transaction.openRoot()) {
            for (BlockPos position : componentPositions) {
                BlockEntity blockEntity = level.getBlockEntity(position);
                if (!(blockEntity instanceof ModuleBlockEntity module) || !module.isBattery()) {
                    continue;
                }
                var battery = module.energyHandler();
                if (battery == null) continue;
                remaining -= battery.insert(remaining, transaction);
                if (remaining <= 0) break;
            }
            transaction.commit();
        }
        return generated - remaining;
    }

    /**
     * Generates solar energy for an orbiting, detached spacecraft snapshot.
     * Module block entities are reconstructed from their saved metadata,
     * charged transactionally, and written back into a new immutable snapshot.
     * No construction-world blocks are read or modified.
     */
    public static SnapshotGeneration generateAndStore(SpacecraftSnapshot snapshot,
                                                        HolderLookup.Provider registries,
                                                        double celestialAngle) {
        if (snapshot == null || registries == null) {
            throw new IllegalArgumentException("Snapshot and registries are required");
        }
        double multiplier = solarMultiplier(celestialAngle);
        int smallPanels = 0;
        int largePanels = 0;
        List<DetachedModule> modules = new java.util.ArrayList<>();

        for (SpacecraftSnapshot.Part part : snapshot.parts()) {
            if (part.state().is(PSFBlocks.SOLAR_PANEL_SMALL.get())) {
                smallPanels++;
                continue;
            }
            if (part.state().is(PSFBlocks.SOLAR_PANEL_LARGE.get())) {
                largePanels++;
                continue;
            }
            if (!part.state().is(PSFBlocks.BATTERY_SIMPLE.get())) {
                continue;
            }

            CompoundTag blockEntityData = part.blockEntityData();
            if (blockEntityData == null) continue;
            BlockEntity blockEntity = BlockEntity.loadStatic(
                    part.relativePosition(), part.state(), blockEntityData, registries);
            if (blockEntity instanceof ModuleBlockEntity module && module.isBattery()) {
                modules.add(new DetachedModule(part.relativePosition(), module));
            }
        }

        int smallOutput = (int) Math.ceil(8.0D * multiplier);
        int largeOutput = (int) Math.ceil(20.0D * multiplier);
        int generated = Math.addExact(
                Math.multiplyExact(smallPanels, smallOutput),
                Math.multiplyExact(largePanels, largeOutput));
        if (generated <= 0) return new SnapshotGeneration(snapshot, 0);

        int remaining = generated;
        try (Transaction transaction = Transaction.openRoot()) {
            for (DetachedModule detached : modules) {
                if (!detached.module().isBattery()) continue;
                var battery = detached.module().energyHandler();
                if (battery == null) continue;
                remaining -= battery.insert(remaining, transaction);
                if (remaining <= 0) break;
            }
            transaction.commit();
        }

        int accepted = generated - remaining;
        if (accepted <= 0) return new SnapshotGeneration(snapshot, 0);

        Map<BlockPos, CompoundTag> changedBlockEntities = new HashMap<>();
        for (DetachedModule detached : modules) {
            if (detached.module().isBattery()) {
                changedBlockEntities.put(detached.relativePosition(),
                        detached.module().saveWithFullMetadata(registries));
            }
        }
        return new SnapshotGeneration(snapshot.withBlockEntityData(changedBlockEntities), accepted);
    }

    /**
     * Withdraws up to the requested amount from the saved batteries of a
     * detached spacecraft. Battery updates are committed atomically and
     * returned as a new immutable snapshot.
     */
    public static SnapshotEnergy extractFromBatteries(SpacecraftSnapshot snapshot,
                                                       HolderLookup.Provider registries,
                                                       int requested) {
        if (snapshot == null || registries == null || requested < 0) {
            throw new IllegalArgumentException("Snapshot, registries and non-negative energy request are required");
        }
        if (requested == 0) return new SnapshotEnergy(snapshot, 0);

        List<DetachedModule> modules = new java.util.ArrayList<>();
        for (SpacecraftSnapshot.Part part : snapshot.parts()) {
            if (!part.state().is(PSFBlocks.BATTERY_SIMPLE.get()) || part.blockEntityData() == null) {
                continue;
            }
            BlockEntity blockEntity = BlockEntity.loadStatic(
                    part.relativePosition(), part.state(), part.blockEntityData(), registries);
            if (blockEntity instanceof ModuleBlockEntity module && module.isBattery()) {
                modules.add(new DetachedModule(part.relativePosition(), module));
            }
        }

        int remaining = requested;
        try (Transaction transaction = Transaction.openRoot()) {
            for (DetachedModule detached : modules) {
                var battery = detached.module().energyHandler();
                if (battery == null) continue;
                remaining -= battery.extract(remaining, transaction);
                if (remaining <= 0) break;
            }
            transaction.commit();
        }

        int extracted = requested - remaining;
        if (extracted <= 0) return new SnapshotEnergy(snapshot, 0);

        Map<BlockPos, CompoundTag> updates = new HashMap<>();
        for (DetachedModule detached : modules) {
            updates.put(detached.relativePosition(),
                    detached.module().saveWithFullMetadata(registries));
        }
        return new SnapshotEnergy(snapshot.withBlockEntityData(updates), extracted);
    }

    /**
     * Atomically extracts an exact amount from detached batteries. If the
     * craft cannot supply the full request, no battery is drained.
     */
    public static SnapshotEnergy extractExactFromBatteries(SpacecraftSnapshot snapshot,
                                                             HolderLookup.Provider registries,
                                                             int requested) {
        if (snapshot == null || registries == null || requested < 0) {
            throw new IllegalArgumentException("Snapshot, registries and non-negative energy request are required");
        }
        if (requested == 0) return new SnapshotEnergy(snapshot, 0);

        List<DetachedModule> modules = new java.util.ArrayList<>();
        for (SpacecraftSnapshot.Part part : snapshot.parts()) {
            if (!part.state().is(PSFBlocks.BATTERY_SIMPLE.get()) || part.blockEntityData() == null) continue;
            BlockEntity blockEntity = BlockEntity.loadStatic(
                    part.relativePosition(), part.state(), part.blockEntityData(), registries);
            if (blockEntity instanceof ModuleBlockEntity module && module.isBattery()) {
                modules.add(new DetachedModule(part.relativePosition(), module));
            }
        }

        int remaining = requested;
        try (Transaction transaction = Transaction.openRoot()) {
            for (DetachedModule detached : modules) {
                var battery = detached.module().energyHandler();
                if (battery == null) continue;
                remaining -= battery.extract(remaining, transaction);
                if (remaining <= 0) break;
            }
            if (remaining > 0) {
                return new SnapshotEnergy(snapshot, 0);
            }
            transaction.commit();
        }

        Map<BlockPos, CompoundTag> updates = new HashMap<>();
        for (DetachedModule detached : modules) {
            updates.put(detached.relativePosition(),
                    detached.module().saveWithFullMetadata(registries));
        }
        return new SnapshotEnergy(snapshot.withBlockEntityData(updates), requested);
    }

    public record SnapshotEnergy(SpacecraftSnapshot snapshot, int energyExtracted) {
        public SnapshotEnergy {
            if (snapshot == null || energyExtracted < 0) {
                throw new IllegalArgumentException("Invalid spacecraft energy extraction result");
            }
        }
    }

    private record DetachedModule(BlockPos relativePosition, ModuleBlockEntity module) {}

    public record SnapshotGeneration(SpacecraftSnapshot snapshot, int energyAccepted) {
        public SnapshotGeneration {
            if (snapshot == null || energyAccepted < 0) {
                throw new IllegalArgumentException("Invalid snapshot solar generation result");
            }
        }
    }

    public static Result inspect(Level level, List<BlockPos> componentPositions) {
        if (level.isClientSide()) {
            throw new IllegalArgumentException("Spacecraft power must be inspected on the logical server");
        }

        int smallSolarPanels = 0;
        int largeSolarPanels = 0;
        int batteryCount = 0;
        int batteryCapacity = 0;
        int generationPerTick = 0;

        for (BlockPos position : componentPositions) {
            if (!level.hasChunkAt(position)) {
                return Result.incomplete();
            }

            BlockEntity blockEntity = level.getBlockEntity(position);
            if (!(blockEntity instanceof ModuleBlockEntity module)) {
                continue;
            }

            ModuleBlockEntity.SolarPanelStats solar = module.solarPanelStats();
            if (solar != null) {
                generationPerTick = Math.addExact(generationPerTick, solar.energyPerTick());
                if (ModuleBlockEntity.SOLAR_PANEL_SMALL_MODULE_ID.equals(module.moduleId())) {
                    smallSolarPanels++;
                } else if (ModuleBlockEntity.SOLAR_PANEL_LARGE_MODULE_ID.equals(module.moduleId())) {
                    largeSolarPanels++;
                }
            }

            if (module.isBattery()) {
                batteryCount++;
                batteryCapacity = Math.addExact(batteryCapacity, module.batteryCapacity());
            }
        }

        return new Result(smallSolarPanels, largeSolarPanels, batteryCount,
                generationPerTick, batteryCapacity, true);
    }

    public record Result(int smallSolarPanels, int largeSolarPanels, int batteryCount,
                         int generationPerTick, int batteryCapacity, boolean complete) {
        public Result {
            if (smallSolarPanels < 0 || largeSolarPanels < 0 || batteryCount < 0
                    || generationPerTick < 0 || batteryCapacity < 0) {
                throw new IllegalArgumentException("Invalid spacecraft power result");
            }
        }

        public static Result incomplete() {
            return new Result(0, 0, 0, 0, 0, false);
        }

        public int solarPanelCount() {
            return smallSolarPanels + largeSolarPanels;
        }

        public boolean hasGeneration() {
            return complete && generationPerTick > 0;
        }

        public boolean hasStorage() {
            return complete && batteryCapacity > 0;
        }

        /**
         * Calculates this assembly's instantaneous solar output using the
         * original per-panel ceiling operation. This is still a prediction;
         * the orbit tick must distribute the returned energy to batteries.
         */
        public int generationAtCelestialAngle(double celestialAngle) {
            if (!complete) return 0;
            double multiplier = solarMultiplier(celestialAngle);
            int smallOutput = (int) Math.ceil(8.0D * multiplier);
            int largeOutput = (int) Math.ceil(20.0D * multiplier);
            return Math.addExact(
                    Math.multiplyExact(smallSolarPanels, smallOutput),
                    Math.multiplyExact(largeSolarPanels, largeOutput));
        }
    }
}
