package net.gegy1000.psf.server.entity.spacecraft;

import net.gegy1000.psf.PracticalSpaceFireworks;
import net.gegy1000.psf.server.spacecraft.OrbitingSpacecraftData;
import net.gegy1000.psf.server.spacecraft.SpacecraftFlightRuntime;
import net.gegy1000.psf.server.spacecraft.SpacecraftFuelMass;
import net.gegy1000.psf.server.spacecraft.SpacecraftPropulsion;
import net.gegy1000.psf.server.spacecraft.SpacecraftSnapshot;
import net.gegy1000.psf.server.init.PSFParticleTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.level.Level;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.particles.ParticleTypes;

import java.util.List;
import java.util.Objects;

/**
 * Server-authoritative flight entity for a detached spacecraft.
 *
 * <p>The entity owns a full spacecraft snapshot while it ascends. Thrusters
 * and fuel tanks are reconstructed from that snapshot every tick, so launch
 * simulation never reads block entities from the former construction site.
 * Once the entity reaches the original 1,000-block orbit boundary, ownership
 * is transferred to the dimension's persistent orbital registry.</p>
 */
public final class SpacecraftFlightEntity extends Entity {
    private static final String TAG_SNAPSHOT = "spacecraft_snapshot";
    private static final String TAG_FLIGHT = "flight_runtime";
    private static final int MAX_SYNCED_VISUAL_DATA_CHARS = 32_000;
    private static final EntityDataAccessor<String> VISUAL_DATA =
            SynchedEntityData.defineId(SpacecraftFlightEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> LAUNCH_VISUAL_TICKS =
            SynchedEntityData.defineId(SpacecraftFlightEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> LAUNCH_VISUAL_FORCE =
            SynchedEntityData.defineId(SpacecraftFlightEntity.class, EntityDataSerializers.FLOAT);

    private String craftName = "Unnamed Craft";
    private BlockPos launchAnchor = BlockPos.ZERO;
    private SpacecraftSnapshot snapshot;
    private SpacecraftFlightRuntime flight;
    private SpacecraftPropulsion.Result propulsion = SpacecraftPropulsion.Result.empty();
    private double dryMass;
    private boolean configured;
    private List<VisualPart> visualParts = List.of();

    public SpacecraftFlightEntity(EntityType<? extends SpacecraftFlightEntity> type, Level level) {
        super(type, level);
        this.flight = new SpacecraftFlightRuntime(Vec3.ZERO);
        setNoGravity(true);
    }

    /**
     * Configures the entity before it is added to the server level. The caller
     * must only remove the source assembly after addFreshEntity succeeds.
     */
    public void configureForLaunch(String name, BlockPos controllerPosition,
                                   SpacecraftSnapshot capturedSnapshot, double measuredDryMass) {
        if (level().isClientSide()) {
            throw new IllegalStateException("Spacecraft launch must be configured server-side");
        }
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(controllerPosition, "controllerPosition");
        Objects.requireNonNull(capturedSnapshot, "capturedSnapshot");
        if (!Double.isFinite(measuredDryMass) || measuredDryMass <= 0.0D) {
            throw new IllegalArgumentException("Spacecraft dry mass must be positive and finite");
        }

        this.craftName = name.isBlank() ? "Unnamed Craft" : name;
        this.launchAnchor = controllerPosition.immutable();
        this.snapshot = capturedSnapshot;
        this.dryMass = measuredDryMass;
        this.propulsion = SpacecraftPropulsion.inspect(snapshot, level().registryAccess());
        if (!propulsion.hasPropulsion()) {
            throw new IllegalArgumentException("Spacecraft assembly has no registered working thrusters");
        }

        int width = snapshot.maximum().getX() - snapshot.minimum().getX() + 1;
        int height = snapshot.maximum().getY() - snapshot.minimum().getY() + 1;
        int depth = snapshot.maximum().getZ() - snapshot.minimum().getZ() + 1;
        double centerX = snapshot.minimum().getX() + width / 2.0D;
        double centerZ = snapshot.minimum().getZ() + depth / 2.0D;
        double baseY = snapshot.minimum().getY();

        setPos(centerX, baseY, centerZ);
        syncVisualData();
        this.flight = new SpacecraftFlightRuntime(new Vec3(centerX, baseY, centerZ));
        if (!flight.beginLaunch()) {
            throw new IllegalStateException("Could not initialise spacecraft launch state");
        }
        setCraftBoundingBox();
        this.configured = true;
    }

    /**
     * Reconstitutes an orbiting spacecraft as a powerless falling entity.
     * The flight runtime keeps its normal gravity, collision and impact
     * handling, but the launch/thrust phase is permanently stopped.
     */
    public void configureForDeorbit(String name, BlockPos controllerPosition,
                                    SpacecraftSnapshot capturedSnapshot, double measuredDryMass,
                                    Vec3 orbitPosition, float yaw, float pitch) {
        if (level().isClientSide()) {
            throw new IllegalStateException("Spacecraft deorbit must be configured server-side");
        }
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(controllerPosition, "controllerPosition");
        Objects.requireNonNull(capturedSnapshot, "capturedSnapshot");
        Objects.requireNonNull(orbitPosition, "orbitPosition");
        if (!Double.isFinite(measuredDryMass) || measuredDryMass <= 0.0D
                || !Double.isFinite(orbitPosition.x) || !Double.isFinite(orbitPosition.y)
                || !Double.isFinite(orbitPosition.z) || !Float.isFinite(yaw) || !Float.isFinite(pitch)) {
            throw new IllegalArgumentException("Invalid spacecraft deorbit state");
        }

        this.craftName = name.isBlank() ? "Unnamed Craft" : name;
        this.launchAnchor = controllerPosition.immutable();
        this.snapshot = capturedSnapshot;
        this.dryMass = measuredDryMass;
        this.propulsion = SpacecraftPropulsion.inspect(snapshot, level().registryAccess());
        setPos(orbitPosition);
        setRot(yaw, pitch);
        syncVisualData();

        this.flight = new SpacecraftFlightRuntime(
                SpacecraftFlightRuntime.Stage.LAUNCH, orbitPosition, Vec3.ZERO, 0, 0.0D);
        flight.stop();
        setCraftBoundingBox();
        this.configured = true;
    }

    /** Returns the legacy launch camera-shake contribution for nearby clients. */
    public boolean isLaunchSoundActive() {
        return getEntityData().get(LAUNCH_VISUAL_TICKS) >= 0;
    }

    public double launchCameraShake() {
        if (!level().isClientSide() || getEntityData().get(LAUNCH_VISUAL_TICKS) < 0) return 0.0D;
        return Math.max(0.0D, getEntityData().get(LAUNCH_VISUAL_FORCE)) * 5.0E-7D;
    }

    public SpacecraftSnapshot spacecraftSnapshot() {
        return snapshot;
    }

    public SpacecraftFlightRuntime flightRuntime() {
        return flight;
    }

    public String craftName() {
        return craftName;
    }

    /** Client-side, block-state-only representation used by the entity renderer. */
    public List<VisualPart> visualParts() {
        return visualParts;
    }

    public record VisualPart(BlockPos relativePosition, BlockState state) {
        public VisualPart {
            relativePosition = relativePosition.immutable();
            Objects.requireNonNull(state);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) {
            spawnLaunchParticles();
            return;
        }
        if (!configured || snapshot == null) {
            return;
        }
        if (!(level() instanceof ServerLevel serverLevel)) {
            return;
        }

        if (flight.stage() == SpacecraftFlightRuntime.Stage.ORBITING) {
            enterOrbit(serverLevel);
            return;
        }
        if (flight.stage() == SpacecraftFlightRuntime.Stage.CRASHED) {
            discard();
            return;
        }
        if (flight.stage() == SpacecraftFlightRuntime.Stage.STATIC
                && !flight.shouldAdvanceMotion()) {
            return;
        }

        double acceleration = 0.0D;
        double appliedForce = 0.0D;
        if (flight.stage() == SpacecraftFlightRuntime.Stage.LAUNCH) {
            final SpacecraftFuelMass.Result fuelMass;
            try {
                fuelMass = SpacecraftFuelMass.calculate(snapshot, serverLevel.registryAccess());
            } catch (RuntimeException exception) {
                PracticalSpaceFireworks.LOGGER.error(
                        "Unable to inspect propellant for spacecraft {}", craftName, exception);
                flight.stop();
                return;
            }

            if (!fuelMass.complete() || fuelMass.keroseneAmount() <= 0
                    || fuelMass.liquidOxygenAmount() <= 0) {
                flight.stop();
            } else {
                double currentMass = dryMass + fuelMass.additionalMass();
                final SpacecraftPropulsion.SnapshotLaunchTick launchTick;
                try {
                    launchTick = propulsion.consumeFuelForTick(
                            snapshot, serverLevel.registryAccess(), flight.launchTicks(), currentMass);
                } catch (RuntimeException exception) {
                    PracticalSpaceFireworks.LOGGER.error(
                            "Unable to consume propellant for spacecraft {}", craftName, exception);
                    flight.stop();
                    return;
                }

                if (!launchTick.fuelConsumed()) {
                    // The original launch state cuts thrust as soon as either
                    // propellant tank can no longer supply the launch sequence.
                    flight.stop();
                } else {
                    snapshot = launchTick.snapshot();
                    acceleration = launchTick.launchStep().acceleration();
                    appliedForce = launchTick.launchStep().force();
                }
            }
        }

        if (flight.stage() == SpacecraftFlightRuntime.Stage.LAUNCH
                && flight.launchTicks() >= 45 && appliedForce > 0.0D) {
            applyThrusterExhaustDamage(serverLevel, appliedForce);
        }

        Vec3 previousPosition = new Vec3(getX(), getY(), getZ());
        SpacecraftFlightRuntime.TickResult tick = flight.tick(acceleration, appliedForce);
        Vec3 desiredMovement = tick.position().subtract(previousPosition);
        move(MoverType.SELF, desiredMovement);
        setDeltaMovement(tick.velocity());
        getEntityData().set(LAUNCH_VISUAL_TICKS,
                flight.stage() == SpacecraftFlightRuntime.Stage.LAUNCH ? flight.launchTicks() : -1);
        getEntityData().set(LAUNCH_VISUAL_FORCE, (float) appliedForce);

        // The original craft gradually pitches/yaws as upward velocity builds.
        // Keep the rotation server-authoritative so the rendered structure and
        // later recovery orientation follow the same flight state.
        if (flight.stage() == SpacecraftFlightRuntime.Stage.LAUNCH) {
            setYRot(getYRot() + (float) (Math.max(tick.velocity().y, 0.0D) * 0.5D));
        }
        setCraftBoundingBox();

        if (verticalCollision && tick.velocity().y < 0.0D
                && flight.stage() == SpacecraftFlightRuntime.Stage.LAUNCH) {
            // A launch vehicle can rest against its launch pad while the
            // original thrust curve spools up. Collision clipping must not
            // let the detached flight simulation accumulate downward speed
            // through the pad and mistake that for a destructive impact.
            flight.resolveLaunchGroundContact(new Vec3(getX(), getY(), getZ()));
            setDeltaMovement(getDeltaMovement().x, 0.0D, getDeltaMovement().z);
        } else if (verticalCollision && tick.velocity().y <= -1.0D) {
            double impactSpeed = -tick.velocity().y;
            double explosionStrength = Math.max(0.0D,
                    Math.log10(Math.max(impactSpeed * dryMass, 1.0E-6D)) + 1.0D);
            if (explosionStrength > 0.0D) {
                serverLevel.explode(this, getX(), getBoundingBox().minY, getZ(),
                        (float) explosionStrength, Level.ExplosionInteraction.TNT);
            }
            flight.crash();
            discard();
            return;
        }

        if (tick.enteredOrbit()) {
            enterOrbit(serverLevel);
        }
    }

    /**
     * Applies the original thruster exhaust hazard during sustained ignition.
     * Each thruster damages and ignites living entities directly beneath its
     * nozzle; the reach scales with the currently applied launch force.
     */
    private void applyThrusterExhaustDamage(ServerLevel serverLevel, double force) {
        if (propulsion == null || snapshot == null || force <= 0.0D) return;

        double width = snapshot.maximum().getX() - snapshot.minimum().getX() + 1.0D;
        double depth = snapshot.maximum().getZ() - snapshot.minimum().getZ() + 1.0D;
        double exhaustLength = Math.max(0.25D, force / 5_000.0D);

        for (SpacecraftPropulsion.Thruster thruster : propulsion.thrusters()) {
            BlockPos relative = thruster.relativePosition();
            // Rotate each nozzle around the craft centre exactly as the
            // block assembly renderer does. Otherwise exhaust remains aligned
            // to the launch heading while the spacecraft visibly yaws.
            double localX = relative.getX() - width / 2.0D + 0.5D;
            double localZ = relative.getZ() - depth / 2.0D + 0.5D;
            double yawRadians = Math.toRadians(-getYRot());
            double cosYaw = Math.cos(yawRadians);
            double sinYaw = Math.sin(yawRadians);
            double rotatedX = localX * cosYaw + localZ * sinYaw;
            double rotatedZ = -localX * sinYaw + localZ * cosYaw;
            double nozzleX = getX() + rotatedX;
            double nozzleY = getY() + relative.getY() + 0.5D;
            double nozzleZ = getZ() + rotatedZ;
            AABB exhaust = new AABB(
                    nozzleX - 0.25D, nozzleY - 1.0D - exhaustLength, nozzleZ - 0.25D,
                    nozzleX + 0.25D, nozzleY, nozzleZ + 0.25D);

            for (LivingEntity target : serverLevel.getEntitiesOfClass(
                    LivingEntity.class, exhaust, candidate -> candidate.isAlive())) {
                double distance = (nozzleY - target.getY()) / (exhaustLength + 1.0D);
                if (distance < 0.0D || distance > 1.0D) continue;

                float damage = (float) ((1.0D - distance) * 10.0D);
                if (damage > 0.0F) {
                    target.hurtServer(serverLevel, serverLevel.damageSources().inFire(), damage);
                }
                target.setRemainingFireTicks(Math.max(
                        target.getRemainingFireTicks(),
                        (int) Math.ceil(distance * 5.0D) * 20));
            }
        }
    }

    private void enterOrbit(ServerLevel serverLevel) {
        if (snapshot == null) {
            discard();
            return;
        }
        try {
            OrbitingSpacecraftData.get(serverLevel).add(
                    getUUID(), craftName, launchAnchor, position(), getYRot(), getXRot(), dryMass, snapshot);
            discard();
            PracticalSpaceFireworks.LOGGER.info(
                    "Spacecraft {} entered orbit at {}", craftName, position());
        } catch (RuntimeException exception) {
            // Keep the entity alive if ownership transfer fails. The craft
            // snapshot remains attached to it and can be retried next tick.
            PracticalSpaceFireworks.LOGGER.error(
                    "Could not transfer spacecraft {} into orbital storage", craftName, exception);
        }
    }

    private void setCraftBoundingBox() {
        if (snapshot == null && visualParts.isEmpty()) return;
        int minX = snapshot != null ? 0 : visualParts.stream().mapToInt(part -> part.relativePosition().getX()).min().orElse(0);
        int minY = snapshot != null ? 0 : visualParts.stream().mapToInt(part -> part.relativePosition().getY()).min().orElse(0);
        int minZ = snapshot != null ? 0 : visualParts.stream().mapToInt(part -> part.relativePosition().getZ()).min().orElse(0);
        int maxX = snapshot != null ? snapshot.maximum().getX() - snapshot.minimum().getX()
                : visualParts.stream().mapToInt(part -> part.relativePosition().getX()).max().orElse(0);
        int maxY = snapshot != null ? snapshot.maximum().getY() - snapshot.minimum().getY()
                : visualParts.stream().mapToInt(part -> part.relativePosition().getY()).max().orElse(0);
        int maxZ = snapshot != null ? snapshot.maximum().getZ() - snapshot.minimum().getZ()
                : visualParts.stream().mapToInt(part -> part.relativePosition().getZ()).max().orElse(0);
        double width = maxX - minX + 1.0D;
        double height = maxY - minY + 1.0D;
        double depth = maxZ - minZ + 1.0D;
        double halfWidth = width / 2.0D;
        double halfDepth = depth / 2.0D;
        setBoundingBox(new AABB(
                getX() - halfWidth, getY(), getZ() - halfDepth,
                getX() + halfWidth, getY() + height, getZ() + halfDepth
        ));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(VISUAL_DATA, "");
        builder.define(LAUNCH_VISUAL_TICKS, -1);
        builder.define(LAUNCH_VISUAL_FORCE, 0.0F);
    }

    /**
     * Recreates the original launch's ignition sparks and sustained rocket
     * exhaust on the client. Particle positions are derived from the synced
     * block-only spacecraft snapshot, so no module inventories are exposed.
     */
    private void spawnLaunchParticles() {
        int launchTicks = getEntityData().get(LAUNCH_VISUAL_TICKS);
        if (launchTicks < 0 || visualParts.isEmpty()) return;

        double width = visualParts.stream()
                .mapToInt(part -> part.relativePosition().getX()).max().orElse(0)
                - visualParts.stream()
                .mapToInt(part -> part.relativePosition().getX()).min().orElse(0) + 1.0D;
        double depth = visualParts.stream()
                .mapToInt(part -> part.relativePosition().getZ()).max().orElse(0)
                - visualParts.stream()
                .mapToInt(part -> part.relativePosition().getZ()).min().orElse(0) + 1.0D;
        for (VisualPart part : visualParts) {
            if (!part.state().is(net.gegy1000.psf.server.init.PSFBlocks.THRUSTER_SIMPLE.get())) continue;
            BlockPos relative = part.relativePosition();
            double nozzleX = getX() + relative.getX() - width / 2.0D + 0.5D;
            double nozzleY = getY() + relative.getY() + 0.5D;
            double nozzleZ = getZ() + relative.getZ() - depth / 2.0D + 0.5D;

            if (launchTicks < 45) {
                if (getRandom().nextBoolean()) {
                    level().addParticle(ParticleTypes.CRIT,
                            nozzleX + getRandom().nextDouble() - 0.5D,
                            nozzleY + getRandom().nextDouble() - 0.5D,
                            nozzleZ + getRandom().nextDouble() - 0.5D,
                            (getRandom().nextDouble() - 0.5D) * 0.1D,
                            getRandom().nextDouble() * 0.05D,
                            (getRandom().nextDouble() - 0.5D) * 0.1D);
                }
                continue;
            }

            int count = launchTicks == 45 ? 60 : 30;
            float force = getEntityData().get(LAUNCH_VISUAL_FORCE);
            for (int index = 0; index < count; index++) {
                double motionX = (getRandom().nextDouble() * 2.0D - 1.0D)
                        * (launchTicks == 45 ? 0.1D : 0.05D);
                double motionY = launchTicks == 45
                        ? -getRandom().nextDouble() * 0.2D
                        : -Math.min(force / 1_000.0D, 1.0D) - getRandom().nextDouble() * 0.1D;
                double motionZ = (getRandom().nextDouble() * 2.0D - 1.0D)
                        * (launchTicks == 45 ? 0.1D : 0.05D);
                double particleX = nozzleX + motionX;
                double particleY = nozzleY + getRandom().nextDouble() * motionY;
                double particleZ = nozzleZ + motionZ;
                level().addParticle(PSFParticleTypes.ROCKET_PLUME.get(),
                        particleX, particleY, particleZ, motionX, motionY, motionZ);
                if (index % 4 == 0) {
                    level().addParticle(ParticleTypes.SMOKE,
                            particleX, particleY, particleZ,
                            motionX * 0.5D, motionY * 0.5D, motionZ * 0.5D);
                }
            }
        }
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
        super.onSyncedDataUpdated(accessor);
        if (VISUAL_DATA.equals(accessor) && level().isClientSide()) {
            rebuildVisualParts(getEntityData().get(VISUAL_DATA));
        }
    }

    private void syncVisualData() {
        if (snapshot == null) return;
        CompoundTag root = new CompoundTag();
        ListTag parts = new ListTag();
        for (SpacecraftSnapshot.Part part : snapshot.parts()) {
            CompoundTag visualPart = new CompoundTag();
            visualPart.putInt("x", part.relativePosition().getX());
            visualPart.putInt("y", part.relativePosition().getY());
            visualPart.putInt("z", part.relativePosition().getZ());
            visualPart.put("state", NbtUtils.writeBlockState(part.state()));
            parts.add(visualPart);
        }
        root.put("parts", parts);
        String encoded = root.toString();
        if (encoded.length() > MAX_SYNCED_VISUAL_DATA_CHARS) {
            throw new IllegalArgumentException("Spacecraft visual data exceeds the entity synchronisation limit");
        }
        getEntityData().set(VISUAL_DATA, encoded);
    }

    private void rebuildVisualParts(String encoded) {
        if (encoded == null || encoded.isBlank()) {
            visualParts = List.of();
            return;
        }
        try {
            CompoundTag root = TagParser.parseCompoundFully(encoded);
            ListTag parts = root.getListOrEmpty("parts");
            List<VisualPart> decoded = new java.util.ArrayList<>(parts.size());
            for (int index = 0; index < parts.size(); index++) {
                CompoundTag part = parts.getCompoundOrEmpty(index);
                BlockPos relative = new BlockPos(
                        part.getIntOr("x", 0),
                        part.getIntOr("y", 0),
                        part.getIntOr("z", 0));
                BlockState state = NbtUtils.readBlockState(
                        level().registryAccess().lookupOrThrow(Registries.BLOCK),
                        part.getCompoundOrEmpty("state"));
                decoded.add(new VisualPart(relative, state));
            }
            visualParts = List.copyOf(decoded);
            setCraftBoundingBox();
        } catch (Exception exception) {
            visualParts = List.of();
            PracticalSpaceFireworks.LOGGER.error(
                    "Could not decode client spacecraft render data for {}", getUUID(), exception);
        }
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        output.putString("craft_name", craftName);
        output.putInt("anchor_x", launchAnchor.getX());
        output.putInt("anchor_y", launchAnchor.getY());
        output.putInt("anchor_z", launchAnchor.getZ());
        output.putDouble("dry_mass", dryMass);
        output.putBoolean("configured", configured);
        if (snapshot != null) {
            output.store(TAG_SNAPSHOT, CompoundTag.CODEC, snapshot.save());
        }
        if (flight != null) {
            output.store(TAG_FLIGHT, CompoundTag.CODEC, flight.save());
        }
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        craftName = input.getStringOr("craft_name", "Unnamed Craft");
        launchAnchor = new BlockPos(
                input.getIntOr("anchor_x", 0),
                input.getIntOr("anchor_y", 0),
                input.getIntOr("anchor_z", 0));
        dryMass = input.getDoubleOr("dry_mass", 0.0D);
        configured = input.getBooleanOr("configured", false);

        CompoundTag flightTag = input.read(TAG_FLIGHT, CompoundTag.CODEC).orElseGet(CompoundTag::new);
        flight = SpacecraftFlightRuntime.load(flightTag);

        CompoundTag snapshotTag = input.read(TAG_SNAPSHOT, CompoundTag.CODEC).orElse(null);
        if (snapshotTag == null) {
            snapshot = null;
            configured = false;
            return;
        }

        try {
            snapshot = SpacecraftSnapshot.load(snapshotTag, level().registryAccess());
            propulsion = SpacecraftPropulsion.inspect(snapshot, level().registryAccess());
            syncVisualData();
            if (!propulsion.hasPropulsion() || dryMass <= 0.0D) {
                configured = false;
            }
            setCraftBoundingBox();
        } catch (RuntimeException exception) {
            PracticalSpaceFireworks.LOGGER.error(
                    "Unable to restore saved flight entity {}", craftName, exception);
            snapshot = null;
            configured = false;
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        return false;
    }

    @Override
    public boolean isPickable() {
        return true;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isPushedByFluid() {
        return false;
    }
}
