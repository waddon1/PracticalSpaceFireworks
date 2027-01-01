package net.gegy1000.psf.server.spacecraft;

import net.gegy1000.psf.server.block.module.ModuleBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.List;

/**
 * Read-only electrical inventory for a controller-owned spacecraft assembly.
 *
 * <p>Solar output is reported as potential generation per game tick. This
 * class does not generate energy while the assembly is sitting in the world;
 * the eventual orbit/flight tick is responsible for applying that output to
 * batteries.</p>
 */
public final class SpacecraftPower {
    private SpacecraftPower() {}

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
    }
}
