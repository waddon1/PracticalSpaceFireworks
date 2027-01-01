package net.gegy1000.psf.server.spacecraft;

import net.gegy1000.psf.server.block.module.ModuleBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Extracts the propulsion data required by the spacecraft launch stage.
 *
 * <p>Positions are relative to the controller, matching the coordinate
 * convention used by the legacy spacecraft builder.</p>
 */
public final class SpacecraftPropulsion {
    private static final LogisticCurve FORCE_CURVE = new LogisticCurve(1.0D, 8.0D, -1.7D);

    private SpacecraftPropulsion() {}

    private record LogisticCurve(double capacity, double a, double b) {
        private double value(double x) {
            return capacity / (1.0D + Math.exp(a + b * x));
        }
    }

    public static Result inspect(Level level, BlockPos controllerPosition,
                                 SpacecraftStructureScanner.Result scan) {
        if (level.isClientSide()) {
            throw new IllegalArgumentException("Propulsion must be inspected on the logical server");
        }
        if (!scan.isValid()) {
            return Result.empty();
        }

        List<Thruster> thrusters = new ArrayList<>();
        double totalThrust = 0.0D;
        int totalFuelDrain = 0;

        for (BlockPos worldPosition : scan.positions()) {
            if (!level.hasChunkAt(worldPosition)) {
                return Result.empty();
            }

            BlockEntity blockEntity = level.getBlockEntity(worldPosition);
            if (!(blockEntity instanceof ModuleBlockEntity module)) {
                continue;
            }

            ModuleBlockEntity.ThrusterStats stats = module.thrusterStats();
            if (stats == null) {
                continue;
            }

            Thruster thruster = new Thruster(
                    worldPosition.subtract(controllerPosition),
                    stats.thrust(),
                    stats.fuelDrain()
            );
            thrusters.add(thruster);
            totalThrust += thruster.thrust();
            totalFuelDrain += thruster.fuelDrain();
        }

        return new Result(thrusters, totalThrust, totalFuelDrain);
    }

    /**
     * Inspects thrusters from a detached spacecraft snapshot. The stored
     * block-entity metadata is authoritative; no blocks need to remain in the
     * construction world after launch.
     */
    public static Result inspect(SpacecraftSnapshot snapshot, HolderLookup.Provider registries) {
        if (snapshot == null || registries == null) {
            throw new IllegalArgumentException("Snapshot and registries are required");
        }

        List<Thruster> thrusters = new ArrayList<>();
        double totalThrust = 0.0D;
        int totalFuelDrain = 0;
        for (SpacecraftSnapshot.Part part : snapshot.parts()) {
            CompoundTag blockEntityData = part.blockEntityData();
            if (blockEntityData == null) continue;

            BlockEntity blockEntity = BlockEntity.loadStatic(
                    part.relativePosition(), part.state(), blockEntityData, registries);
            if (!(blockEntity instanceof ModuleBlockEntity module)) continue;

            ModuleBlockEntity.ThrusterStats stats = module.thrusterStats();
            if (stats == null) continue;

            Thruster thruster = new Thruster(
                    part.relativePosition(), stats.thrust(), stats.fuelDrain());
            thrusters.add(thruster);
            totalThrust += thruster.thrust();
            totalFuelDrain = Math.addExact(totalFuelDrain, thruster.fuelDrain());
        }
        return new Result(thrusters, totalThrust, totalFuelDrain);
    }

    public record Thruster(BlockPos relativePosition, double thrust, int fuelDrain) {
        public Thruster {
            relativePosition = relativePosition.immutable();
            if (!Double.isFinite(thrust) || thrust < 0.0D || fuelDrain < 0) {
                throw new IllegalArgumentException("Invalid thruster specification");
            }
        }
    }

    public record LaunchStep(double forcePercentage, double force,
                             int fuelPerFluid, double acceleration) {
        public LaunchStep {
            if (!Double.isFinite(forcePercentage) || forcePercentage < 0.0D
                    || !Double.isFinite(force) || force < 0.0D
                    || fuelPerFluid < 0 || !Double.isFinite(acceleration) || acceleration < 0.0D) {
                throw new IllegalArgumentException("Invalid launch propulsion step");
            }
        }
    }

    public record Result(List<Thruster> thrusters, double totalThrust, int totalFuelDrain) {
        public Result {
            thrusters = Collections.unmodifiableList(new ArrayList<>(thrusters));
        }

        public static Result empty() {
            return new Result(List.of(), 0.0D, 0);
        }

        public boolean hasPropulsion() {
            return !thrusters.isEmpty() && totalThrust > 0.0D && totalFuelDrain > 0;
        }

        public int thrusterCount() {
            return thrusters.size();
        }

        /**
         * Reproduces the legacy launch curve. The old implementation divided
         * the aggregate per-second drain by 20, then scaled the integer
         * FluidStack amount by the force percentage (truncating toward zero).
         */
        public LaunchStep launchStep(int stateTicks, double spacecraftMass) {
            if (stateTicks < 0 || !Double.isFinite(spacecraftMass) || spacecraftMass <= 0.0D) {
                throw new IllegalArgumentException("Invalid launch tick or spacecraft mass");
            }
            double forcePercentage = FORCE_CURVE.value(stateTicks / 20.0D);
            double force = totalThrust * forcePercentage;
            int baseDrain = totalFuelDrain / 20;
            int fuelPerFluid = (int) (baseDrain * forcePercentage);
            double acceleration = force / spacecraftMass / 20.0D;
            return new LaunchStep(forcePercentage, force, fuelPerFluid, acceleration);
        }

        /**
         * Consumes the launch tick's legacy-scaled quantities of both
         * propellants atomically. If either tank supply is short, neither is
         * consumed.
         */
        public boolean consumeFuelForTick(Level level, List<BlockPos> connectedComponents,
                                          int stateTicks, double spacecraftMass) {
            LaunchStep step = launchStep(stateTicks, spacecraftMass);
            if (fuelRequiredPerTick() <= 0) return false;
            return SpacecraftFuelMass.consume(level, connectedComponents,
                    step.fuelPerFluid(), step.fuelPerFluid());
        }

        /**
         * Performs one launch-tick propellant transaction against a detached
         * snapshot. The returned snapshot contains updated fuel tank data only
         * when both propellants were fully consumed.
         */
        public SnapshotLaunchTick consumeFuelForTick(SpacecraftSnapshot snapshot,
                                                       HolderLookup.Provider registries,
                                                       int stateTicks, double spacecraftMass) {
            LaunchStep step = launchStep(stateTicks, spacecraftMass);
            if (fuelRequiredPerTick() <= 0) {
                return new SnapshotLaunchTick(snapshot, step, false);
            }
            SpacecraftFuelMass.SnapshotConsumption consumption =
                    SpacecraftFuelMass.consume(snapshot, registries,
                            step.fuelPerFluid(), step.fuelPerFluid());
            return new SnapshotLaunchTick(consumption.snapshot(), step, consumption.consumed());
        }

        public int fuelRequiredPerTick() {
            return totalFuelDrain / 20;
        }
    }

    public record SnapshotLaunchTick(SpacecraftSnapshot snapshot,
                                     LaunchStep launchStep, boolean fuelConsumed) {
        public SnapshotLaunchTick {
            if (snapshot == null || launchStep == null) {
                throw new IllegalArgumentException("Launch tick snapshot and step are required");
            }
        }
    }
}
