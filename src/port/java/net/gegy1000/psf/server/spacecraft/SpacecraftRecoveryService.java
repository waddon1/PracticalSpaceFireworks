package net.gegy1000.psf.server.spacecraft;

import net.gegy1000.psf.PracticalSpaceFireworks;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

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

        float snappedYaw = normalizeQuarterTurn(found.get().yaw());
        float snappedPitch = Math.round(found.get().pitch() / 90.0F) * 90.0F;
        Rotation blockRotation = blockRotation(snappedYaw);
        List<Placement> placements = new ArrayList<>(snapshot.size());
        for (SpacecraftSnapshot.Part part : snapshot.parts()) {
            BlockPos position = rotatedPosition(
                    snapshot, found.get().anchor(), part.relativePosition(), snappedYaw, snappedPitch);
            if (!level.hasChunkAt(position)) return Result.CHUNKS_NOT_LOADED;
            // Do not overwrite even replaceable blocks. Recovery must never
            // silently destroy plants, fluids, or player-placed components.
            if (!level.getBlockState(position).isAir() || level.getBlockEntity(position) != null) {
                return Result.DESTINATION_OCCUPIED;
            }
            BlockState rotatedState = part.state().rotate(blockRotation);
            SpacecraftSnapshot.Part rotatedPart = new SpacecraftSnapshot.Part(
                    part.relativePosition(), rotatedState, part.blockEntityData());
            placements.add(new Placement(position, rotatedPart));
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


    /**
     * The legacy spacecraft body rotates its local coordinates by
     * Y(180 - yaw) followed by X(pitch), around the launch controller origin.
     * Recovery keeps the original assembly location while applying the saved,
     * quarter-turn-snapped flight orientation.
     */
    private static BlockPos rotatedPosition(SpacecraftSnapshot snapshot, BlockPos anchor,
                                            BlockPos relativePosition, float yaw, float pitch) {
        BlockPos absolute = snapshot.minimum().offset(relativePosition);
        double x = absolute.getX() - anchor.getX();
        double y = absolute.getY() - anchor.getY();
        double z = absolute.getZ() - anchor.getZ();

        double pitchRadians = Math.toRadians(pitch);
        double pitchCos = Math.cos(pitchRadians);
        double pitchSin = Math.sin(pitchRadians);
        double pitchedY = y * pitchCos - z * pitchSin;
        double pitchedZ = y * pitchSin + z * pitchCos;

        double yawRadians = Math.toRadians(180.0D - yaw);
        double yawCos = Math.cos(yawRadians);
        double yawSin = Math.sin(yawRadians);
        double rotatedX = x * yawCos + pitchedZ * yawSin;
        double rotatedZ = -x * yawSin + pitchedZ * yawCos;

        return anchor.offset((int) Math.round(rotatedX),
                (int) Math.round(pitchedY), (int) Math.round(rotatedZ));
    }

    private static float normalizeQuarterTurn(float angle) {
        int quarterTurns = Math.floorMod(Math.round(angle / 90.0F), 4);
        return quarterTurns * 90.0F;
    }

    private static Rotation blockRotation(float yaw) {
        // Use explicit names: the Rotation enum declaration order changed
        // between the legacy Forge version and modern Minecraft.
        return switch (Math.floorMod(Math.round(yaw / 90.0F) + 2, 4)) {
            case 0 -> Rotation.NONE;
            case 1 -> Rotation.CLOCKWISE_90;
            case 2 -> Rotation.CLOCKWISE_180;
            default -> Rotation.COUNTERCLOCKWISE_90;
        };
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
