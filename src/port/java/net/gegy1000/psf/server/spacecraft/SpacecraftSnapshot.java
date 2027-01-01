package net.gegy1000.psf.server.spacecraft;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Immutable, in-memory representation of a validated spacecraft structure.
 *
 * <p>Positions are stored relative to the structure's minimum corner. Block
 * states are retained as registry-backed values and block entities are saved
 * with their full metadata using the world's registry access. This stage does
 * not remove blocks from the world or create an entity; that must happen only
 * after a later launch transaction validates destination space and ownership.</p>
 */
public final class SpacecraftSnapshot {
    private final BlockPos minimum;
    private final BlockPos maximum;
    private final List<Part> parts;

    private SpacecraftSnapshot(BlockPos minimum, BlockPos maximum, List<Part> parts) {
        this.minimum = minimum.immutable();
        this.maximum = maximum.immutable();
        this.parts = Collections.unmodifiableList(new ArrayList<>(parts));
    }

    public static SpacecraftSnapshot capture(Level level, BlockPos controllerPosition,
                                              SpacecraftStructureScanner.Result scan) {
        SpacecraftAssemblyValidator.Validation validation =
                SpacecraftAssemblyValidator.validate(level, controllerPosition, scan);
        if (!validation.isValid()) {
            throw new IllegalArgumentException("Invalid spacecraft assembly: "
                    + String.join(" ", validation.errors()));
        }
        return capture(level, scan);
    }

    public static SpacecraftSnapshot capture(Level level, SpacecraftStructureScanner.Result scan) {
        if (level.isClientSide()) {
            throw new IllegalArgumentException("Spacecraft snapshots must be captured on the logical server");
        }
        if (!scan.isValid()) {
            throw new IllegalArgumentException("Cannot capture an empty or truncated spacecraft structure");
        }

        List<Part> parts = new ArrayList<>(scan.size());
        for (BlockPos worldPosition : scan.positions()) {
            if (!level.hasChunkAt(worldPosition)) {
                throw new IllegalStateException("Spacecraft structure crosses an unloaded chunk at " + worldPosition);
            }

            BlockState state = level.getBlockState(worldPosition);
            if (state.isAir()) {
                throw new IllegalStateException("Spacecraft structure changed during capture at " + worldPosition);
            }

            BlockPos relative = worldPosition.subtract(scan.minimum());
            BlockEntity blockEntity = level.getBlockEntity(worldPosition);
            CompoundTag blockEntityData = blockEntity == null
                    ? null
                    : blockEntity.saveWithFullMetadata(level.registryAccess()).copy();

            parts.add(new Part(relative, state, blockEntityData));
        }

        return new SpacecraftSnapshot(scan.minimum(), scan.maximum(), parts);
    }

    public BlockPos minimum() {
        return minimum;
    }

    public BlockPos maximum() {
        return maximum;
    }

    public List<Part> parts() {
        return parts;
    }

    public int size() {
        return parts.size();
    }

    /**
     * Checks that every captured component still has the same block state and
     * block-entity data in the world. Intended as a final guard immediately
     * before a future launch transaction mutates the world.
     */
    public boolean isUnchanged(Level level) {
        if (level.isClientSide()) {
            throw new IllegalArgumentException("Spacecraft snapshots must be validated on the logical server");
        }

        for (Part part : parts) {
            BlockPos worldPosition = minimum.offset(part.relativePosition());
            if (!level.hasChunkAt(worldPosition)) {
                return false;
            }

            if (!part.state().equals(level.getBlockState(worldPosition))) {
                return false;
            }

            BlockEntity blockEntity = level.getBlockEntity(worldPosition);
            CompoundTag currentData = blockEntity == null
                    ? null
                    : blockEntity.saveWithFullMetadata(level.registryAccess());
            if (!Objects.equals(part.blockEntityData(), currentData)) {
                return false;
            }
        }
        return true;
    }

    public record Part(BlockPos relativePosition, BlockState state, CompoundTag blockEntityData) {
        public Part {
            relativePosition = relativePosition.immutable();
            blockEntityData = blockEntityData == null ? null : blockEntityData.copy();
        }

        @Override
        public CompoundTag blockEntityData() {
            return blockEntityData == null ? null : blockEntityData.copy();
        }
    }
}
