package net.gegy1000.psf.client;

import net.gegy1000.psf.PracticalSpaceFireworks;
import net.gegy1000.psf.server.network.TerrainScanPayload;
import net.gegy1000.psf.client.render.terrain.TerrainScanMeshBuilder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.zip.InflaterInputStream;

/** Client cache of surveys explicitly requested by selecting a spacecraft. */
public final class TerrainScanClientState {
    private static final int MAX_WORLD_HEIGHT = 4096;
    private static final int MAX_CACHED_CRAFTS = 4;
    private static final int MAX_DECODED_BYTES = 25 * 16 * 16 * MAX_WORLD_HEIGHT;
    private static final Map<UUID, Survey> SCANS = new LinkedHashMap<>(16, 0.75F, true);

    private TerrainScanClientState() {}

    public static void accept(TerrainScanPayload payload) {
        if (payload.chunks().isEmpty()) {
            cache(payload.craftId(), Survey.empty());
            return;
        }

        int height = payload.maxY() - payload.minY();
        if (height <= 0 || height > MAX_WORLD_HEIGHT) {
            PracticalSpaceFireworks.LOGGER.warn("Ignoring invalid terrain survey height {} for craft {}",
                    height, payload.craftId());
            cache(payload.craftId(), Survey.empty());
            return;
        }

        Map<Long, ChunkSamples> chunks = new LinkedHashMap<>();
        int decodedTotal = 0;
        TerrainScanMeshBuilder.Mesh mesh;
        try {
            for (TerrainScanPayload.ChunkData chunk : payload.chunks()) {
                byte[] decoded = inflate(chunk.compressedColors(), 256 * height);
                decodedTotal = Math.addExact(decodedTotal, decoded.length);
                if (decodedTotal > MAX_DECODED_BYTES) {
                    throw new IOException("Decoded terrain survey exceeds cache limit");
                }
                long key = chunkKey(chunk.offsetX(), chunk.offsetZ());
                if (chunks.putIfAbsent(key,
                        new ChunkSamples(chunk.offsetX(), chunk.offsetZ(), decoded)) != null) {
                    throw new IOException("Duplicate terrain chunk in survey");
                }
            }
            mesh = TerrainScanMeshBuilder.build(payload);
        } catch (IOException | ArithmeticException exception) {
            PracticalSpaceFireworks.LOGGER.warn("Ignoring invalid terrain survey for craft {}",
                    payload.craftId(), exception);
            cache(payload.craftId(), Survey.empty());
            return;
        }

        cache(payload.craftId(), new Survey(payload.originChunkX(), payload.originChunkZ(),
                payload.minY(), payload.maxY(), payload.minHeight(), payload.maxHeight(), Map.copyOf(chunks), mesh));
    }

    private static void cache(UUID craftId, Survey survey) {
        SCANS.put(craftId, survey);
        while (SCANS.size() > MAX_CACHED_CRAFTS) {
            UUID eldest = SCANS.keySet().iterator().next();
            SCANS.remove(eldest);
        }
    }

    private static byte[] inflate(byte[] compressed, int expectedLength) throws IOException {
        if (compressed.length == 0 || expectedLength <= 0) {
            throw new IOException("Empty terrain chunk");
        }
        try (InflaterInputStream input = new InflaterInputStream(new ByteArrayInputStream(compressed));
             ByteArrayOutputStream output = new ByteArrayOutputStream(expectedLength)) {
            byte[] buffer = new byte[8192];
            int total = 0;
            int read;
            while ((read = input.read(buffer)) != -1) {
                total = Math.addExact(total, read);
                if (total > expectedLength) {
                    throw new IOException("Terrain chunk expands beyond expected size");
                }
                output.write(buffer, 0, read);
            }
            if (total != expectedLength) {
                throw new IOException("Terrain chunk has unexpected decoded size");
            }
            return output.toByteArray();
        } catch (ArithmeticException exception) {
            throw new IOException("Terrain chunk size overflow", exception);
        }
    }

    private static long chunkKey(int x, int z) {
        return ((long) x << 32) ^ (z & 0xFFFFFFFFL);
    }

    public static Survey get(UUID craftId) {
        return SCANS.get(craftId);
    }

    public static void clear() {
        SCANS.clear();
    }

    public record Survey(int originChunkX, int originChunkZ, int minY, int maxY,
                         int minHeight, int maxHeight, Map<Long, ChunkSamples> chunks,
                         TerrainScanMeshBuilder.Mesh mesh) {
        public Survey {
            chunks = Map.copyOf(chunks);
        }

        /** Returns the packed map-colour sample, or zero for an empty/out-of-range voxel. */
        public int packedColor(int x, int y, int z) {
            if (y < minY || y >= maxY) return 0;
            ChunkSamples chunk = chunks.get(chunkKey(Math.floorDiv(x, 16), Math.floorDiv(z, 16)));
            if (chunk == null) return 0;
            int localX = Math.floorMod(x, 16);
            int localZ = Math.floorMod(z, 16);
            int index = ((localX * 16 + localZ) * (maxY - minY)) + (y - minY);
            return chunk.colors[index] & 0xFF;
        }

        public static Survey empty() {
            return new Survey(0, 0, 0, 0, 0, 0, Map.of(), null);
        }

        public boolean hasData() {
            return !chunks.isEmpty();
        }

        public int chunkCount() {
            return chunks.size();
        }
    }

    public record ChunkSamples(int offsetX, int offsetZ, byte[] colors) {
        public ChunkSamples {
            colors = colors.clone();
        }

        @Override
        public byte[] colors() {
            return colors.clone();
        }
    }
}
