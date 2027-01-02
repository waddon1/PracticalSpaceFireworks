package net.gegy1000.psf.server.spacecraft;

import net.gegy1000.psf.server.block.module.BlockFuelTank;
import net.gegy1000.psf.server.block.module.BlockModule;
import net.gegy1000.psf.server.init.PSFBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Calculates spacecraft dry mass using the legacy PSF material densities.
 *
 * <p>Modern Minecraft no longer exposes the old block Material classification,
 * so map colours provide the closest built-in classification. PSF modules are
 * handled separately to preserve their legacy full-cube flags and bounding
 * boxes, which are not equivalent to their modern collision shapes.</p>
 */
public final class SpacecraftMass {
    private SpacecraftMass() {}

    public static Result calculate(Level level, SpacecraftSnapshot snapshot) {
        if (level == null || snapshot == null || level.isClientSide()) {
            throw new IllegalArgumentException("Dry mass must be calculated server-side from a snapshot");
        }

        double totalMass = 0.0D;
        for (SpacecraftSnapshot.Part part : snapshot.parts()) {
            BlockPos position = snapshot.minimum().offset(part.relativePosition());
            if (!level.hasChunkAt(position)) {
                return Result.incomplete();
            }

            BlockState state = level.getBlockState(position);
            if (!part.state().equals(state)) {
                return Result.incomplete();
            }
            if (state.isAir()) continue;

            double density = density(state.getMapColor(level, position));
            double occupiedVolume = legacyModuleVolume(state);
            if (Double.isNaN(occupiedVolume)) {
                VoxelShape shape = state.getCollisionShape(level, position);
                if (shape.isEmpty()) continue;

                occupiedVolume = 1.0D;
                if (!Block.isShapeFullBlock(shape)) {
                    AABB bounds = shape.bounds();
                    occupiedVolume = Math.max(0.0D,
                            (bounds.maxX - bounds.minX)
                                    * (bounds.maxY - bounds.minY)
                                    * (bounds.maxZ - bounds.minZ)) * 0.8D;
                }
            }
            totalMass += density * occupiedVolume;
        }

        if (!Double.isFinite(totalMass) || totalMass <= 0.0D) {
            return Result.incomplete();
        }
        // Slightly reduce calculated dry mass to make the original launch
        // curve more forgiving for practical spacecraft builds.
        // Fuel mass remains unchanged and still contributes to total mass.
        return new Result(totalMass * 0.85D, true);
    }

    /**
     * Reproduces BlockMassHandler's old state.isFullBlock() and
     * state.getBoundingBox() behaviour for the migrated PSF modules.
     */
    private static double legacyModuleVolume(BlockState state) {
        if (state.getBlock() instanceof BlockFuelTank) {
            // The legacy fuel tank explicitly overrode isFullCube() to true.
            return 1.0D;
        }
        if (state.is(PSFBlocks.THRUSTER_SIMPLE.get())) {
            // Legacy BlockThruster used different bounds for wall and floor/ceiling mounting.
            double boundsVolume = state.getValue(BlockModule.FACING).getAxis() == Direction.Axis.Y
                    ? 0.875D * 0.875D * 0.875D
                    : 0.875D * 0.875D * 0.6875D;
            return boundsVolume * 0.8D;
        }
        if (state.is(PSFBlocks.SOLAR_PANEL_LARGE.get())) {
            // Legacy BlockLargeSolarPanel occupied the middle half of the block.
            return 0.5D * 0.8D;
        }
        if (state.getBlock() instanceof BlockModule) {
            // BlockModule explicitly returned false from isFullCube(); its default
            // bounding box fills the block, so BlockMassHandler applied 1.0 * 0.8.
            return 0.8D;
        }
        return Double.NaN;
    }

    private static double density(MapColor color) {
        if (color == MapColor.NONE || color == MapColor.FIRE) return 0.0D;

        if (color == MapColor.GRASS || color == MapColor.DIRT
                || color == MapColor.PODZOL || color == MapColor.SAND) {
            return 1_600.0D;
        }
        if (color == MapColor.CLAY) return 1_330.0D;

        if (color == MapColor.WOOD || color == MapColor.CRIMSON_STEM
                || color == MapColor.CRIMSON_HYPHAE || color == MapColor.WARPED_STEM
                || color == MapColor.WARPED_HYPHAE) {
            return 500.0D;
        }

        if (color == MapColor.STONE || color == MapColor.DEEPSLATE
                || color == MapColor.QUARTZ || color == MapColor.NETHER) {
            return 2_650.0D;
        }
        if (color == MapColor.METAL || color == MapColor.RAW_IRON
                || color == MapColor.GOLD) {
            return 7_874.0D;
        }

        if (color == MapColor.WATER) return 1_000.0D;
        if (color == MapColor.ICE || color == MapColor.SNOW) return 910.0D;
        if (color == MapColor.WOOL) return 100.0D;
        if (color == MapColor.PLANT || color == MapColor.GLOW_LICHEN) {
            return 150.0D;
        }

        // The original BlockMassHandler used 500 kg/m³ for unknown materials.
        return 500.0D;
    }

    public record Result(double dryMass, boolean complete) {
        public Result {
            if (!Double.isFinite(dryMass) || dryMass < 0.0D) {
                throw new IllegalArgumentException("Invalid spacecraft dry mass");
            }
        }

        public static Result incomplete() {
            return new Result(0.0D, false);
        }
    }
}
