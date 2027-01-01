package net.gegy1000.psf.server.spacecraft;

import net.gegy1000.psf.server.block.module.ModuleBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.List;

/**
 * Calculates the propellant contribution to a spacecraft's mass.
 *
 * <p>The legacy module formula uses each tank's fill fraction multiplied by
 * the fluid density and a 0.4 scaling factor. Dry structural mass is handled
 * separately by the spacecraft construction stage.</p>
 */
public final class SpacecraftFuelMass {
    private SpacecraftFuelMass() {}

    public static Result calculate(Level level, List<BlockPos> componentPositions) {
        if (level.isClientSide()) {
            throw new IllegalArgumentException("Spacecraft mass must be calculated on the logical server");
        }

        double additionalMass = 0.0D;
        int tankCount = 0;
        int keroseneAmount = 0;
        int oxygenAmount = 0;

        for (BlockPos position : componentPositions) {
            if (!level.hasChunkAt(position)) {
                return Result.incomplete();
            }

            BlockEntity blockEntity = level.getBlockEntity(position);
            if (!(blockEntity instanceof ModuleBlockEntity module)
                    || !ModuleBlockEntity.FUEL_TANK_MODULE_ID.equals(module.moduleId())) {
                continue;
            }

            tankCount++;
            keroseneAmount += module.fuelAmount(0);
            oxygenAmount += module.fuelAmount(1);
            additionalMass += module.additionalFuelMass();
        }

        return new Result(tankCount, keroseneAmount, oxygenAmount, additionalMass, true);
    }

    public record Result(int tankCount, int keroseneAmount, int liquidOxygenAmount,
                         double additionalMass, boolean complete) {
        public Result {
            if (tankCount < 0 || keroseneAmount < 0 || liquidOxygenAmount < 0
                    || !Double.isFinite(additionalMass) || additionalMass < 0.0D) {
                throw new IllegalArgumentException("Invalid spacecraft fuel mass result");
            }
        }

        public static Result incomplete() {
            return new Result(0, 0, 0, 0.0D, false);
        }
    }
}
