package net.gegy1000.psf.server.network;

import net.gegy1000.psf.PracticalSpaceFireworks;
import net.gegy1000.psf.server.spacecraft.OrbitingSpacecraftData;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.UUID;

public record RenameSpacecraftPayload(UUID craftId, String dimension, String name)
        implements CustomPacketPayload {
    public static final Type<RenameSpacecraftPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(PracticalSpaceFireworks.MOD_ID, "rename_spacecraft"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RenameSpacecraftPayload> STREAM_CODEC =
            StreamCodec.of((buffer, payload) -> {
                buffer.writeUUID(payload.craftId);
                buffer.writeUtf(payload.dimension, 256);
                buffer.writeUtf(payload.name, 128);
            }, buffer -> new RenameSpacecraftPayload(buffer.readUUID(),
                    buffer.readUtf(256), buffer.readUtf(128)));

    public RenameSpacecraftPayload {
        if (craftId == null || dimension == null || name == null) throw new NullPointerException();
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, STREAM_CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (!(context.player() instanceof ServerPlayer player)) return;
                    ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION,
                            Identifier.parse(payload.dimension()));
                    var level = player.level().getServer().getLevel(key);
                    if (level == null) return;
                    boolean renamed = OrbitingSpacecraftData.get(level).rename(payload.craftId(), payload.name());
                    player.sendSystemMessage(net.minecraft.network.chat.Component.translatable(
                            renamed ? "message.practicalspacefireworks.rename.success"
                                    : "message.practicalspacefireworks.rename.invalid",
                            payload.name()));
                    // The open directory is an immutable snapshot. Close it after
                    // a successful rename so reopening it displays the persisted name.
                    if (renamed) player.closeContainer();
                }));
    }

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
