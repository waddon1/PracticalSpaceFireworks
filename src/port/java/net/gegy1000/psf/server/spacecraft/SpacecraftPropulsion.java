package net.gegy1000.psf.server.spacecraft;

import net.gegy1000.psf.server.block.module.ModuleBlockEntity;
import net.minecraft.core.BlockPos;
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
    private SpacecraftPropulsion() {}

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

    public record Thruster(BlockPos relativePosition, double thrust, int fuelDrain) {
        public Thruster {
            relativePosition = relativePosition.immutable();
            if (!Double.isFinite(thrust) || thrust < 0.0D || fuelDrain < 0) {
                throw new IllegalArgumentException("Invalid thruster specification");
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
         * Matches the legacy launch tick: the summed per-thruster drain is
         * divided by 20 because propulsion updates once per game tick.
         */
        public int fuelRequiredPerTick() {
            return totalFuelDrain / 20;
        }

        /**
         * Consumes equal quantities of kerosene and liquid oxygen for one
         * propulsion tick. The underlying transaction rolls back both
         * propellants if either quantity is unavailable.
         */
        public boolean consumeFuelForTick(Level level, List<BlockPos> connectedComponents) {
            int required = fuelRequiredPerTick();
            return SpacecraftFuelMass.consume(level, connectedComponents, required, required);
        }
    }
}
