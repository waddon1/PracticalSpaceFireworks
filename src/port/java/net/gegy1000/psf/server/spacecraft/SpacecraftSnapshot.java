package net.gegy1000.psf.server.spacecraft;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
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
                    : normalizeBlockEntityData(
                            blockEntity.saveWithFullMetadata(level.registryAccess()), relative);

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
                    : normalizeBlockEntityData(
                            blockEntity.saveWithFullMetadata(level.registryAccess()), part.relativePosition());
            if (!Objects.equals(part.blockEntityData(), currentData)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Serialises every spacecraft component into a self-contained NBT payload.
     * Block-entity coordinates are relative to the snapshot origin so the
     * saved craft can be reconstructed without depending on its former world
     * position.
     */
    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("min_x", minimum.getX());
        tag.putInt("min_y", minimum.getY());
        tag.putInt("min_z", minimum.getZ());
        tag.putInt("max_x", maximum.getX());
        tag.putInt("max_y", maximum.getY());
        tag.putInt("max_z", maximum.getZ());

        ListTag partList = new ListTag();
        for (Part part : parts) {
            CompoundTag partTag = new CompoundTag();
            partTag.putInt("x", part.relativePosition().getX());
            partTag.putInt("y", part.relativePosition().getY());
            partTag.putInt("z", part.relativePosition().getZ());
            partTag.put("state", NbtUtils.writeBlockState(part.state()));
            CompoundTag blockEntityData = part.blockEntityData();
            if (blockEntityData != null) {
                partTag.put("block_entity", blockEntityData);
            }
            partList.add(partTag);
        }
        tag.put("parts", partList);
        return tag;
    }

    /**
     * Reconstructs the immutable snapshot using the world's current block
     * registry. Unknown or malformed block states are rejected rather than
     * silently replacing spacecraft components with air.
     */
    public static SpacecraftSnapshot load(CompoundTag tag, HolderLookup.Provider registries) {
        BlockPos minimum = new BlockPos(
                tag.getIntOr("min_x", 0),
                tag.getIntOr("min_y", 0),
                tag.getIntOr("min_z", 0));
        BlockPos maximum = new BlockPos(
                tag.getIntOr("max_x", 0),
                tag.getIntOr("max_y", 0),
                tag.getIntOr("max_z", 0));

        List<Part> parts = new ArrayList<>();
        ListTag partList = tag.getListOrEmpty("parts");
        for (int index = 0; index < partList.size(); index++) {
            CompoundTag partTag = partList.getCompoundOrEmpty(index);
            BlockPos relative = new BlockPos(
                    partTag.getIntOr("x", 0),
                    partTag.getIntOr("y", 0),
                    partTag.getIntOr("z", 0));
            CompoundTag stateTag = partTag.getCompoundOrEmpty("state");
            BlockState state = NbtUtils.readBlockState(
                    registries.lookupOrThrow(Registries.BLOCK), stateTag);
            CompoundTag blockEntityData = partTag.getCompound("block_entity")
                    .map(CompoundTag::copy)
                    .orElse(null);
            parts.add(new Part(relative, state, blockEntityData));
        }

        if (parts.isEmpty()) {
            throw new IllegalArgumentException("Saved spacecraft snapshot contains no components");
        }
        return new SpacecraftSnapshot(minimum, maximum, parts);
    }

    /**
     * Returns a new snapshot with updated block-entity payloads. Keys are
     * relative positions; components omitted from the map remain unchanged.
     */
    public SpacecraftSnapshot withBlockEntityData(Map<BlockPos, CompoundTag> updates) {
        if (updates.isEmpty()) return this;
        List<Part> updated = new ArrayList<>(parts.size());
        for (Part part : parts) {
            CompoundTag data = updates.get(part.relativePosition());
            updated.add(data == null
                    ? part
                    : new Part(part.relativePosition(), part.state(), data));
        }
        return new SpacecraftSnapshot(minimum, maximum, updated);
    }

    private static CompoundTag normalizeBlockEntityData(CompoundTag original, BlockPos relativePosition) {
        CompoundTag normalized = original.copy();
        normalized.putInt("x", relativePosition.getX());
        normalized.putInt("y", relativePosition.getY());
        normalized.putInt("z", relativePosition.getZ());
        return normalized;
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
