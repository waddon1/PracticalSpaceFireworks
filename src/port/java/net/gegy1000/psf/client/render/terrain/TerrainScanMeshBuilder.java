package net.gegy1000.psf.client.render.terrain;

import net.gegy1000.psf.server.network.TerrainScanPayload;
import net.minecraft.world.level.material.MapColor;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.InflaterInputStream;

/**
 * Decodes a selected spacecraft's compressed terrain survey and builds the
 * exposed-face mesh used by the rotating terrain preview.
 *
 * <p>Coordinates remain in scan-relative X/Z and world-space Y so the caller
 * can centre the survey and apply the same vertical offset as the original
 * preview. Bottom faces are omitted; top and exposed side faces are retained.</p>
 */
public final class TerrainScanMeshBuilder {
    private static final int MAX_WORLD_HEIGHT = 4096;
    private static final int MAX_TOTAL_DECOMPRESSED_BYTES = 25 * 16 * 16 * MAX_WORLD_HEIGHT;

    private TerrainScanMeshBuilder() {}

    public static Mesh build(TerrainScanPayload payload) throws IOException {
        int height = payload.maxY() - payload.minY();
        if (height <= 0 || height > MAX_WORLD_HEIGHT) {
            throw new IOException("Invalid terrain survey height: " + height);
        }

        Map<Long, byte[]> chunks = new HashMap<>();
        int totalBytes = 0;
        for (TerrainScanPayload.ChunkData chunk : payload.chunks()) {
            if (chunk.offsetX() < -2 || chunk.offsetX() > 2
                    || chunk.offsetZ() < -2 || chunk.offsetZ() > 2) {
                throw new IOException("Terrain survey chunk offset is outside the 5x5 scan");
            }
            byte[] decoded = decompress(chunk.compressedColors(), 256 * height);
            totalBytes += decoded.length;
            if (totalBytes > MAX_TOTAL_DECOMPRESSED_BYTES) {
                throw new IOException("Terrain survey exceeds decompressed size limit");
            }
            if (chunks.put(key(chunk.offsetX(), chunk.offsetZ()), decoded) != null) {
                throw new IOException("Duplicate terrain survey chunk");
            }
        }

        FloatArray positionsAndNormals = new FloatArray();
        IntArray colors = new IntArray();
        for (TerrainScanPayload.ChunkData chunk : payload.chunks()) {
            byte[] samples = chunks.get(key(chunk.offsetX(), chunk.offsetZ()));
            int baseX = chunk.offsetX() * 16;
            int baseZ = chunk.offsetZ() * 16;
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    for (int y = payload.minY(); y < payload.maxY(); y++) {
                        int packed = sample(samples, x, y, z, payload.minY(), height);
                        if (packed == 0) continue;
                        int rgb = MapColor.byId(packed >> 2)
                                .col;
                        int worldX = baseX + x;
                        int worldZ = baseZ + z;

                        if (sample(chunks, worldX, y + 1, worldZ, payload.minY(), payload.maxY(), height) == 0) {
                            face(positionsAndNormals, colors, worldX, y, worldZ, Face.UP, rgb);
                        }
                        if (sample(chunks, worldX, y, worldZ - 1, payload.minY(), payload.maxY(), height) == 0) {
                            face(positionsAndNormals, colors, worldX, y, worldZ, Face.NORTH, rgb);
                        }
                        if (sample(chunks, worldX, y, worldZ + 1, payload.minY(), payload.maxY(), height) == 0) {
                            face(positionsAndNormals, colors, worldX, y, worldZ, Face.SOUTH, rgb);
                        }
                        if (sample(chunks, worldX - 1, y, worldZ, payload.minY(), payload.maxY(), height) == 0) {
                            face(positionsAndNormals, colors, worldX, y, worldZ, Face.WEST, rgb);
                        }
                        if (sample(chunks, worldX + 1, y, worldZ, payload.minY(), payload.maxY(), height) == 0) {
                            face(positionsAndNormals, colors, worldX, y, worldZ, Face.EAST, rgb);
                        }
                    }
                }
            }
        }
        return new Mesh(positionsAndNormals.toArray(), colors.toArray(),
                payload.minY(), payload.maxY(), payload.minHeight(), payload.maxHeight());
    }

    private static byte[] decompress(byte[] compressed, int expectedBytes) throws IOException {
        try (InflaterInputStream input = new InflaterInputStream(
                new java.io.ByteArrayInputStream(compressed));
             ByteArrayOutputStream output = new ByteArrayOutputStream(expectedBytes)) {
            byte[] buffer = new byte[8192];
            int total = 0;
            int read;
            while ((read = input.read(buffer)) != -1) {
                total += read;
                if (total > expectedBytes) {
                    throw new IOException("Terrain chunk expands beyond its declared height");
                }
                output.write(buffer, 0, read);
            }
            if (total != expectedBytes) {
                throw new IOException("Terrain chunk has an unexpected decompressed length");
            }
            return output.toByteArray();
        }
    }

    private static int sample(byte[] colors, int x, int y, int z, int minY, int height) {
        if (y < minY || y >= minY + height) return 0;
        return colors[((x * 16 + z) * height) + y - minY] & 0xFF;
    }

    private static int sample(Map<Long, byte[]> chunks, int x, int y, int z,
                              int minY, int maxY, int height) {
        if (y < minY || y >= maxY) return 0;
        int chunkX = Math.floorDiv(x, 16);
        int chunkZ = Math.floorDiv(z, 16);
        byte[] colors = chunks.get(key(chunkX, chunkZ));
        if (colors == null) return 0;
        return sample(colors, Math.floorMod(x, 16), y, Math.floorMod(z, 16), minY, height);
    }

    private static long key(int x, int z) {
        return ((long) x << 32) ^ (z & 0xFFFFFFFFL);
    }

    private static void face(FloatArray vertices, IntArray colors,
                             int x, int y, int z, Face face, int rgb) {
        float[][] points = face.points;
        for (float[] point : points) {
            vertices.add(x + point[0], y + point[1], z + point[2],
                    face.normal[0], face.normal[1], face.normal[2]);
            colors.add(rgb);
        }
    }

    private enum Face {
        UP(new float[]{0, 1, 0}, new float[][]{
                {0,1,1},{1,1,1},{1,1,0},{0,1,0}}),
        NORTH(new float[]{0, 0, -1}, new float[][]{
                {0,0,0},{0,1,0},{1,1,0},{1,0,0}}),
        SOUTH(new float[]{0, 0, 1}, new float[][]{
                {0,0,1},{1,0,1},{1,1,1},{0,1,1}}),
        WEST(new float[]{-1, 0, 0}, new float[][]{
                {0,0,0},{0,0,1},{0,1,1},{0,1,0}}),
        EAST(new float[]{1, 0, 0}, new float[][]{
                {1,1,0},{1,1,1},{1,0,1},{1,0,0}});

        private final float[] normal;
        private final float[][] points;

        Face(float[] normal, float[][] points) {
            this.normal = normal;
            this.points = points;
        }
    }

    public record Mesh(float[] positionsAndNormals, int[] colors,
                       int minY, int maxY, int minHeight, int maxHeight) {
        public Mesh {
            positionsAndNormals = positionsAndNormals.clone();
            colors = colors.clone();
        }
        @Override public float[] positionsAndNormals() { return positionsAndNormals.clone(); }
        @Override public int[] colors() { return colors.clone(); }
        float[] rawPositionsAndNormals() { return positionsAndNormals; }
        int[] rawColors() { return colors; }
        public int vertexCount() { return colors.length; }
    }

    private static final class FloatArray {
        private float[] values = new float[4096];
        private int size;
        void add(float x, float y, float z, float nx, float ny, float nz) {
            ensure(6);
            values[size++] = x;
            values[size++] = y;
            values[size++] = z;
            values[size++] = nx;
            values[size++] = ny;
            values[size++] = nz;
        }
        private void ensure(int count) {
            if (size + count > values.length) values = java.util.Arrays.copyOf(values,
                    Math.max(values.length * 2, size + count));
        }
        float[] toArray() { return java.util.Arrays.copyOf(values, size); }
    }

    private static final class IntArray {
        private int[] values = new int[1024];
        private int size;
        void add(int value) {
            if (size == values.length) values = java.util.Arrays.copyOf(values, values.length * 2);
            values[size++] = value;
        }
        int[] toArray() { return java.util.Arrays.copyOf(values, size); }
    }
}
