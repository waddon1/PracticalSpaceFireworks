package net.gegy1000.psf.server.network;

import net.gegy1000.psf.PracticalSpaceFireworks;
import net.gegy1000.psf.server.spacecraft.SpacecraftSnapshot;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Compact block-state-only visual snapshot for the selected spacecraft. */
public record CraftPreviewPayload(UUID craftId, List<Part> parts) implements CustomPacketPayload {
    public static final Type<CraftPreviewPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(PracticalSpaceFireworks.MOD_ID, "craft_preview"));
    private static final int MAX_PARTS = 8192;

    public static final StreamCodec<RegistryFriendlyByteBuf, CraftPreviewPayload> STREAM_CODEC =
            StreamCodec.of(CraftPreviewPayload::encode, CraftPreviewPayload::decode);

    public CraftPreviewPayload {
        if (craftId == null || parts == null) throw new NullPointerException("Craft preview fields cannot be null");
        if (parts.size() > MAX_PARTS) throw new IllegalArgumentException("Craft preview exceeds part limit");
        parts = List.copyOf(parts);
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, STREAM_CODEC);
    }

    public static CraftPreviewPayload empty(UUID craftId) {
        return new CraftPreviewPayload(craftId, List.of());
    }

    public static CraftPreviewPayload from(UUID craftId, List<SpacecraftSnapshot.Part> source) {
        if (source.size() > MAX_PARTS) {
            throw new IllegalStateException("Spacecraft is too large for the remote preview");
        }
        List<Part> parts = source.stream()
                .map(part -> new Part(part.relativePosition(), part.state()))
                .toList();
        return new CraftPreviewPayload(craftId, parts);
    }

    private static void encode(RegistryFriendlyByteBuf buffer, CraftPreviewPayload payload) {
        buffer.writeUUID(payload.craftId);
        buffer.writeVarInt(payload.parts.size());
        for (Part part : payload.parts) {
            buffer.writeVarInt(part.relativePosition.getX());
            buffer.writeVarInt(part.relativePosition.getY());
            buffer.writeVarInt(part.relativePosition.getZ());
            buffer.writeVarInt(Block.getId(part.state));
        }
    }

    private static CraftPreviewPayload decode(RegistryFriendlyByteBuf buffer) {
        UUID craftId = buffer.readUUID();
        int count = buffer.readVarInt();
        if (count < 0 || count > MAX_PARTS) {
            throw new IllegalArgumentException("Invalid craft preview part count");
        }
        List<Part> parts = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            BlockPos position = new BlockPos(buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt());
            BlockState state = Block.stateById(buffer.readVarInt());
            parts.add(new Part(position, state));
        }
        return new CraftPreviewPayload(craftId, parts);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public record Part(BlockPos relativePosition, BlockState state) {
        public Part {
            relativePosition = relativePosition.immutable();
            if (state == null) throw new NullPointerException("Block state cannot be null");
        }
    }
}
