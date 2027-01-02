package net.gegy1000.psf.server.spacecraft;

import net.gegy1000.psf.PracticalSpaceFireworks;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Safely reconstructs an orbiting spacecraft at the original assembly
 * coordinates. Recovery is deliberately all-or-nothing: the destination must
 * be loaded and clear before any block is placed.
 */
public final class SpacecraftRecoveryService {
    private SpacecraftRecoveryService() {
    }

    public static Result recover(ServerLevel level, UUID craftId) {
        Optional<OrbitingSpacecraftData.CraftInfo> found =
                OrbitingSpacecraftData.get(level).find(craftId);
        if (found.isEmpty()) return Result.UNAVAILABLE;

        final SpacecraftSnapshot snapshot;
        try {
            snapshot = SpacecraftSnapshot.load(found.get().snapshot(), level.registryAccess());
        } catch (RuntimeException exception) {
            PracticalSpaceFireworks.LOGGER.error(
                    "Cannot recover malformed spacecraft {}", craftId, exception);
            return Result.INVALID_SNAPSHOT;
        }

        List<Placement> placements = new ArrayList<>(snapshot.size());
        for (SpacecraftSnapshot.Part part : snapshot.parts()) {
            BlockPos position = snapshot.minimum().offset(part.relativePosition());
            if (!level.hasChunkAt(position)) return Result.CHUNKS_NOT_LOADED;
            // Do not overwrite even replaceable blocks. Recovery must never
            // silently destroy plants, fluids, or player-placed components.
            if (!level.getBlockState(position).isAir() || level.getBlockEntity(position) != null) {
                return Result.DESTINATION_OCCUPIED;
            }
            placements.add(new Placement(position, part));
        }

        List<BlockPos> placed = new ArrayList<>(placements.size());
        try {
            for (Placement placement : placements) {
                BlockPos position = placement.position();
                SpacecraftSnapshot.Part part = placement.part();
                boolean changed = level.setBlock(position, part.state(), 3);
                if (!changed && !level.getBlockState(position).equals(part.state())) {
                    rollback(level, placed);
                    return Result.PLACEMENT_FAILED;
                }
                placed.add(position);

                CompoundTag data = part.blockEntityData();
                if (data != null) {
                    data.putInt("x", position.getX());
                    data.putInt("y", position.getY());
                    data.putInt("z", position.getZ());
                    BlockEntity blockEntity = BlockEntity.loadStatic(
                            position, part.state(), data, level.registryAccess());
                    if (blockEntity == null) {
                        rollback(level, placed);
                        return Result.BLOCK_ENTITY_FAILED;
                    }
                    level.setBlockEntity(blockEntity);
                    blockEntity.setChanged();
                }
            }
        } catch (RuntimeException exception) {
            rollback(level, placed);
            PracticalSpaceFireworks.LOGGER.error(
                    "Spacecraft {} recovery failed; rolling back placed blocks", craftId, exception);
            return Result.PLACEMENT_FAILED;
        }

        if (!OrbitingSpacecraftData.get(level).remove(craftId)) {
            rollback(level, placed);
            return Result.UNAVAILABLE;
        }

        PracticalSpaceFireworks.LOGGER.info(
                "Recovered spacecraft {} with {} components at {}",
                found.get().name(), snapshot.size(), snapshot.minimum());
        return Result.SUCCESS;
    }

    private static void rollback(ServerLevel level, List<BlockPos> placed) {
        for (int index = placed.size() - 1; index >= 0; index--) {
            BlockPos position = placed.get(index);
            level.removeBlock(position, false);
        }
    }

    private record Placement(BlockPos position, SpacecraftSnapshot.Part part) {
    }

    public enum Result {
        SUCCESS,
        UNAVAILABLE,
        INVALID_SNAPSHOT,
        CHUNKS_NOT_LOADED,
        DESTINATION_OCCUPIED,
        PLACEMENT_FAILED,
        BLOCK_ENTITY_FAILED
    }
}
