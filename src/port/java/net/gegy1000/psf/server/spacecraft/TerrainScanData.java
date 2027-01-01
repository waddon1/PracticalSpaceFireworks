package net.gegy1000.psf.server.spacecraft;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.gegy1000.psf.api.module.IScannedChunk;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.chunk.LevelChunk;

/** Persistent 5x5-chunk map-colour survey produced by an orbital scanner. */
public final class TerrainScanData {
    public static final int SCAN_RANGE = 2;
    private static final String ROOT_KEY = "psf_terrain_scan";

    private TerrainScanData() {}

    public static CompoundTag scan(ServerLevel level, int originChunkX, int originChunkZ) {
        int minY = level.getMinY();
        int maxY = level.getMaxY();
        int worldHeight = maxY - minY;
        if (worldHeight <= 0 || worldHeight > 4096) {
            throw new IllegalStateException("Invalid world height for terrain scan: " + worldHeight);
        }

        CompoundTag result = new CompoundTag();
        result.putInt("origin_chunk_x", originChunkX);
        result.putInt("origin_chunk_z", originChunkZ);
        result.putInt("min_y", minY);
        result.putInt("max_y", maxY);

        ListTag chunks = new ListTag();
        int minHeight = Integer.MAX_VALUE;
        int maxHeight = Integer.MIN_VALUE;
        BlockPos.MutableBlockPos position = new BlockPos.MutableBlockPos();

        for (int offsetZ = -SCAN_RANGE; offsetZ <= SCAN_RANGE; offsetZ++) {
            for (int offsetX = -SCAN_RANGE; offsetX <= SCAN_RANGE; offsetX++) {
                int chunkX = originChunkX + offsetX;
                int chunkZ = originChunkZ + offsetZ;
                LevelChunk chunk = level.getChunk(chunkX, chunkZ);
                byte[] colors = new byte[16 * 16 * worldHeight];
                int index = 0;

                for (int localX = 0; localX < 16; localX++) {
                    int worldX = (chunkX << 4) + localX;
                    for (int localZ = 0; localZ < 16; localZ++) {
                        int worldZ = (chunkZ << 4) + localZ;
                        for (int y = minY; y < maxY; y++) {
                            position.set(worldX, y, worldZ);
                            BlockState state = chunk.getBlockState(position);
                            MapColor color = state.getMapColor(level, position);
                            colors[index++] = color == null || color == MapColor.NONE
                                    ? 0 : color.getPackedId(MapColor.Brightness.NORMAL);
                        }
                    }
                }

                int chunkTopHeight = minY;
                for (int localX = 0; localX < 16; localX++) {
                    for (int localZ = 0; localZ < 16; localZ++) {
                        int surfaceHeight = level.getHeight(Heightmap.Types.WORLD_SURFACE,
                                (chunkX << 4) + localX, (chunkZ << 4) + localZ);
                        chunkTopHeight = Math.max(chunkTopHeight, surfaceHeight);
                    }
                }
                // Legacy Chunk#getTopFilledSegment() returned the base of the
                // highest occupied 16-block section; preserve its +8 midpoint.
                int legacySectionHeight = Math.floorDiv(chunkTopHeight - 1, 16) * 16 + 8;
                minHeight = Math.min(minHeight, legacySectionHeight);
                maxHeight = Math.max(maxHeight, legacySectionHeight);

                CompoundTag chunkTag = new CompoundTag();
                chunkTag.putInt("chunk_x", offsetX);
                chunkTag.putInt("chunk_z", offsetZ);
                chunkTag.putByteArray("block_data", colors);
                chunks.add(chunkTag);
            }
        }

        result.putInt("min_height", minHeight);
        result.putInt("max_height", maxHeight);
        result.put("chunks", chunks);
        result.putInt("format_version", 1);
        return result;
    }

    /** Returns the base map colour for a world-space block coordinate. */
    public static MapColor getMapColor(CompoundTag data, int worldX, int y, int worldZ) {
        int minY = data.getIntOr("min_y", 0);
        int maxY = data.getIntOr("max_y", 0);
        if (y < minY || y >= maxY) return null;

        int originX = data.getIntOr("origin_chunk_x", 0);
        int originZ = data.getIntOr("origin_chunk_z", 0);
        int relativeChunkX = (worldX >> 4) - originX;
        int relativeChunkZ = (worldZ >> 4) - originZ;
        if (Math.abs(relativeChunkX) > SCAN_RANGE || Math.abs(relativeChunkZ) > SCAN_RANGE) return null;

        ListTag chunks = data.getListOrEmpty("chunks");
        for (int i = 0; i < chunks.size(); i++) {
            CompoundTag chunk = chunks.getCompoundOrEmpty(i);
            if (chunk.getIntOr("chunk_x", Integer.MIN_VALUE) != relativeChunkX
                    || chunk.getIntOr("chunk_z", Integer.MIN_VALUE) != relativeChunkZ) continue;

            byte[] colors = chunk.getByteArray("block_data").orElse(new byte[0]);
            int height = maxY - minY;
            if (colors.length != 256 * height) return null;
            int index = ((worldX & 15) * 16 + (worldZ & 15)) * height + (y - minY);
            int packedColor = colors[index] & 0xFF;
            return packedColor == 0 ? null : MapColor.byId(packedColor >> 2);
        }
        return null;
    }

    /** Returns a map colour using scan-relative world coordinates, matching the legacy ITerrainScan API. */
    public static MapColor getMapColorRelative(CompoundTag data, int x, int y, int z) {
        int minY = data.getIntOr("min_y", 0);
        int maxY = data.getIntOr("max_y", 0);
        if (y < minY || y >= maxY) return null;

        int relativeChunkX = x >> 4;
        int relativeChunkZ = z >> 4;
        if (Math.abs(relativeChunkX) > SCAN_RANGE || Math.abs(relativeChunkZ) > SCAN_RANGE) return null;

        ListTag chunks = data.getListOrEmpty("chunks");
        for (int i = 0; i < chunks.size(); i++) {
            CompoundTag chunk = chunks.getCompoundOrEmpty(i);
            if (chunk.getIntOr("chunk_x", Integer.MIN_VALUE) != relativeChunkX
                    || chunk.getIntOr("chunk_z", Integer.MIN_VALUE) != relativeChunkZ) continue;

            byte[] colors = chunk.getByteArray("block_data").orElse(new byte[0]);
            int height = maxY - minY;
            if (colors.length != 256 * height) return null;
            int index = ((x & 15) * 16 + (z & 15)) * height + (y - minY);
            int packedColor = colors[index] & 0xFF;
            return packedColor == 0 ? null : MapColor.byId(packedColor >> 2);
        }
        return null;
    }

    public static int getMinHeight(CompoundTag data) {
        return data.getIntOr("min_height", 0);
    }

    public static int getMaxHeight(CompoundTag data) {
        return data.getIntOr("max_height", 0);
    }

    /** Returns immutable chunk views, positioned relative to the scan origin. */
    public static java.util.List<IScannedChunk> getChunks(CompoundTag data) {
        java.util.List<IScannedChunk> result = new java.util.ArrayList<>();
        int minY = data.getIntOr("min_y", 0);
        int maxY = data.getIntOr("max_y", 0);
        ListTag chunks = data.getListOrEmpty("chunks");
        for (int i = 0; i < chunks.size(); i++) {
            CompoundTag chunk = chunks.getCompoundOrEmpty(i);
            byte[] colors = chunk.getByteArray("block_data").orElse(new byte[0]);
            result.add(new ScannedChunk(
                    chunk.getIntOr("chunk_x", 0),
                    chunk.getIntOr("chunk_z", 0),
                    colors, minY, maxY));
        }
        return java.util.List.copyOf(result);
    }

    public record ScannedChunk(int offsetX, int offsetZ, byte[] blockColors,
                               int minY, int maxY) implements IScannedChunk {
        public ScannedChunk {
            blockColors = blockColors.clone();
        }

        @Override
        public byte[] blockColors() {
            return blockColors.clone();
        }

        @Override
        public ChunkPos getChunkPos() {
            return new ChunkPos(offsetX, offsetZ);
        }

        @Override
        public MapColor getMapColor(int localX, int y, int localZ) {
            if (localX < 0 || localX >= 16 || localZ < 0 || localZ >= 16
                    || y < minY || y >= maxY) return null;
            int height = maxY - minY;
            if (blockColors.length != 256 * height) return null;
            int index = (localX * 16 + localZ) * height + (y - minY);
            int packedColor = blockColors[index] & 0xFF;
            return packedColor == 0 ? null : MapColor.byId(packedColor >> 2);
        }
    }

    public static CompoundTag readFromBlockEntity(CompoundTag blockEntityData) {
        return blockEntityData.getCompound(ROOT_KEY).map(CompoundTag::copy).orElseGet(CompoundTag::new);
    }

    public static void writeToBlockEntity(CompoundTag blockEntityData, CompoundTag scanData) {
        blockEntityData.put(ROOT_KEY, scanData.copy());
    }

    public static boolean hasScan(CompoundTag blockEntityData) {
        return blockEntityData.getCompound(ROOT_KEY).isPresent();
    }
}
