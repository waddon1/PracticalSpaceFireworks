package net.gegy1000.psf.server.network;

import net.gegy1000.psf.PracticalSpaceFireworks;
import net.gegy1000.psf.server.spacecraft.OrbitingSpacecraftData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.zip.DeflaterOutputStream;

/**
 * Compressed terrain survey transfer sent only when a spacecraft is selected.
 * Chunk samples are compressed independently so the client can decode/build
 * meshes off-thread without transferring the entire spacecraft snapshot.
 */
public record TerrainScanPayload(UUID craftId, int originChunkX, int originChunkZ,
                                 int minY, int maxY, int minHeight, int maxHeight,
                                 List<ChunkData> chunks) implements CustomPacketPayload {
    public static final Type<TerrainScanPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(PracticalSpaceFireworks.MOD_ID, "terrain_scan"));

    private static final int MAX_CHUNKS = 25;
    private static final int MAX_COMPRESSED_CHUNK_BYTES = 1_000_000;
    private static final int MAX_TOTAL_COMPRESSED_BYTES = 1_800_000;

    public static final StreamCodec<RegistryFriendlyByteBuf, TerrainScanPayload> STREAM_CODEC =
            StreamCodec.of(TerrainScanPayload::encode, TerrainScanPayload::decode);

    public TerrainScanPayload {
        if (craftId == null || chunks == null) throw new NullPointerException("Terrain scan payload fields cannot be null");
        if (minY > maxY || chunks.size() > MAX_CHUNKS) throw new IllegalArgumentException("Invalid terrain scan bounds");
        chunks = List.copyOf(chunks);
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, STREAM_CODEC);
    }

    public static TerrainScanPayload empty(UUID craftId) {
        return new TerrainScanPayload(craftId, 0, 0, 0, 0, 0, 0, List.of());
    }

    public static TerrainScanPayload from(UUID craftId, OrbitingSpacecraftData.TerrainScanInfo scan) {
        CompoundTag data = scan.scanData();
        int minY = data.getIntOr("min_y", 0);
        int maxY = data.getIntOr("max_y", 0);
        List<ChunkData> chunks = new ArrayList<>();
        ListTag source = data.getListOrEmpty("chunks");
        for (int i = 0; i < source.size() && i < MAX_CHUNKS; i++) {
            CompoundTag chunk = source.getCompoundOrEmpty(i);
            byte[] raw = chunk.getByteArray("block_data").orElse(new byte[0]);
            byte[] compressed = compress(raw);
            chunks.add(new ChunkData(chunk.getIntOr("chunk_x", 0),
                    chunk.getIntOr("chunk_z", 0), compressed));
        }
        int total = chunks.stream().mapToInt(chunk -> chunk.compressedColors.length).sum();
        if (total > MAX_TOTAL_COMPRESSED_BYTES) {
            throw new IllegalStateException("Terrain survey exceeds safe network transfer size");
        }
        return new TerrainScanPayload(craftId,
                data.getIntOr("origin_chunk_x", 0), data.getIntOr("origin_chunk_z", 0),
                minY, maxY, data.getIntOr("min_height", 0),
                data.getIntOr("max_height", 0), chunks);
    }

    private static byte[] compress(byte[] input) {
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            try (DeflaterOutputStream deflater = new DeflaterOutputStream(output)) {
                deflater.write(input);
            }
            byte[] result = output.toByteArray();
            if (result.length > MAX_COMPRESSED_CHUNK_BYTES) {
                throw new IllegalStateException("Compressed terrain chunk exceeds safe network transfer size");
            }
            return result;
        } catch (IOException exception) {
            throw new IllegalStateException("Could not compress terrain survey chunk", exception);
        }
    }

    private static void encode(RegistryFriendlyByteBuf buffer, TerrainScanPayload payload) {
        buffer.writeUUID(payload.craftId);
        buffer.writeVarInt(payload.originChunkX);
        buffer.writeVarInt(payload.originChunkZ);
        buffer.writeVarInt(payload.minY);
        buffer.writeVarInt(payload.maxY);
        buffer.writeVarInt(payload.minHeight);
        buffer.writeVarInt(payload.maxHeight);
        buffer.writeVarInt(payload.chunks.size());
        for (ChunkData chunk : payload.chunks) {
            buffer.writeVarInt(chunk.offsetX);
            buffer.writeVarInt(chunk.offsetZ);
            buffer.writeByteArray(chunk.compressedColors);
        }
    }

    private static TerrainScanPayload decode(RegistryFriendlyByteBuf buffer) {
        UUID craftId = buffer.readUUID();
        int originX = buffer.readVarInt();
        int originZ = buffer.readVarInt();
        int minY = buffer.readVarInt();
        int maxY = buffer.readVarInt();
        int minHeight = buffer.readVarInt();
        int maxHeight = buffer.readVarInt();
        int count = buffer.readVarInt();
        if (count < 0 || count > MAX_CHUNKS || minY > maxY) {
            throw new IllegalArgumentException("Invalid terrain survey payload");
        }
        List<ChunkData> chunks = new ArrayList<>(count);
        int total = 0;
        for (int i = 0; i < count; i++) {
            int x = buffer.readVarInt();
            int z = buffer.readVarInt();
            byte[] compressed = buffer.readByteArray(MAX_COMPRESSED_CHUNK_BYTES);
            total += compressed.length;
            if (total > MAX_TOTAL_COMPRESSED_BYTES) {
                throw new IllegalArgumentException("Terrain survey payload exceeds transfer limit");
            }
            chunks.add(new ChunkData(x, z, compressed));
        }
        return new TerrainScanPayload(craftId, originX, originZ, minY, maxY,
                minHeight, maxHeight, chunks);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public record ChunkData(int offsetX, int offsetZ, byte[] compressedColors) {
        public ChunkData {
            if (compressedColors == null || compressedColors.length > MAX_COMPRESSED_CHUNK_BYTES) {
                throw new IllegalArgumentException("Invalid compressed terrain chunk");
            }
            compressedColors = compressedColors.clone();
        }

        @Override
        public byte[] compressedColors() {
            return compressedColors.clone();
        }
    }
}
