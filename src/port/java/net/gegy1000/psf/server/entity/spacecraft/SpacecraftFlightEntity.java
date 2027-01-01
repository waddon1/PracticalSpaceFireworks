package net.gegy1000.psf.server.entity.spacecraft;

import net.gegy1000.psf.PracticalSpaceFireworks;
import net.gegy1000.psf.server.spacecraft.OrbitingSpacecraftData;
import net.gegy1000.psf.server.spacecraft.SpacecraftFlightRuntime;
import net.gegy1000.psf.server.spacecraft.SpacecraftFuelMass;
import net.gegy1000.psf.server.spacecraft.SpacecraftPropulsion;
import net.gegy1000.psf.server.spacecraft.SpacecraftSnapshot;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.Level;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.network.syncher.SynchedEntityData;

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

    private String craftName = "Unnamed Craft";
    private BlockPos launchAnchor = BlockPos.ZERO;
    private SpacecraftSnapshot snapshot;
    private SpacecraftFlightRuntime flight;
    private SpacecraftPropulsion.Result propulsion = SpacecraftPropulsion.Result.empty();
    private double dryMass;
    private boolean configured;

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
        this.flight = new SpacecraftFlightRuntime(new Vec3(centerX, baseY, centerZ));
        if (!flight.beginLaunch()) {
            throw new IllegalStateException("Could not initialise spacecraft launch state");
        }
        setCraftBoundingBox();
        this.configured = true;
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

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide() || !configured || snapshot == null) {
            return;
        }
        if (!(level() instanceof ServerLevel serverLevel)) {
            return;
        }

        if (flight.stage() == SpacecraftFlightRuntime.Stage.ORBITING) {
            enterOrbit(serverLevel);
            return;
        }
        if (flight.stage() != SpacecraftFlightRuntime.Stage.LAUNCH) {
            return;
        }

        final SpacecraftFuelMass.Result fuelMass;
        try {
            fuelMass = SpacecraftFuelMass.calculate(snapshot, serverLevel.registryAccess());
        } catch (RuntimeException exception) {
            PracticalSpaceFireworks.LOGGER.error(
                    "Unable to inspect propellant for spacecraft {}", craftName, exception);
            flight.stop();
            return;
        }

        if (!fuelMass.complete()) {
            flight.stop();
            return;
        }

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
            // Match the original launch state: without both propellants, thrust
            // is cut and the flight returns to its static state.
            flight.stop();
            setDeltaMovement(Vec3.ZERO);
            return;
        }

        snapshot = launchTick.snapshot();
        SpacecraftFlightRuntime.TickResult previousTick = flight.tick(
                launchTick.launchStep().acceleration(),
                launchTick.launchStep().force());

        Vec3 previousPosition = position();
        Vec3 targetPosition = previousTick.position();
        Vec3 desiredMovement = targetPosition.subtract(previousPosition);
        move(MoverType.SELF, desiredMovement);
        setDeltaMovement(previousTick.velocity());
        setCraftBoundingBox();

        if (verticalCollision && previousTick.velocity().y < -1.0D) {
            flight.crash();
            discard();
            return;
        }

        if (previousTick.enteredOrbit()) {
            enterOrbit(serverLevel);
        }
    }

    private void enterOrbit(ServerLevel serverLevel) {
        if (snapshot == null) {
            discard();
            return;
        }
        try {
            OrbitingSpacecraftData.get(serverLevel).add(
                    getUUID(), craftName, launchAnchor, snapshot);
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
        if (snapshot == null) return;
        double width = snapshot.maximum().getX() - snapshot.minimum().getX() + 1.0D;
        double height = snapshot.maximum().getY() - snapshot.minimum().getY() + 1.0D;
        double depth = snapshot.maximum().getZ() - snapshot.minimum().getZ() + 1.0D;
        double halfWidth = width / 2.0D;
        double halfDepth = depth / 2.0D;
        setBoundingBox(new AABB(
                getX() - halfWidth, getY(), getZ() - halfDepth,
                getX() + halfWidth, getY() + height, getZ() + halfDepth
        ));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        // Position and velocity use the base Entity synchronisation. The
        // complete craft snapshot remains server-owned until render packets
        // for the visual spacecraft body are introduced.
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
