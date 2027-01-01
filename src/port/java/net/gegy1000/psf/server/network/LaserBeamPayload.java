package net.gegy1000.psf.server.network;

import net.gegy1000.psf.PracticalSpaceFireworks;
import net.gegy1000.psf.server.spacecraft.SpaceLaserRuntime;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.UUID;

/** Server-authoritative laser beam state transition sent to clients in the spacecraft's dimension. */
public record LaserBeamPayload(UUID craftId, BlockPos laserPosition, Vec3 emitterPosition,
                               BlockPos target, SpaceLaserRuntime.Strength strength, SpaceLaserRuntime.BeamState state) implements CustomPacketPayload {
    public static final Type<LaserBeamPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(PracticalSpaceFireworks.MOD_ID, "laser_beam"));

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, STREAM_CODEC);
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, LaserBeamPayload> STREAM_CODEC =
            StreamCodec.of(
                    (buffer, payload) -> {
                        buffer.writeUUID(payload.craftId);
                        BlockPos.STREAM_CODEC.encode(buffer, payload.laserPosition);
                        buffer.writeDouble(payload.emitterPosition.x);
                        buffer.writeDouble(payload.emitterPosition.y);
                        buffer.writeDouble(payload.emitterPosition.z);
                        BlockPos.STREAM_CODEC.encode(buffer, payload.target);
                        buffer.writeVarInt(payload.strength.ordinal());
                        buffer.writeVarInt(payload.state.ordinal());
                    },
                    buffer -> {
                        UUID craftId = buffer.readUUID();
                        BlockPos laserPosition = BlockPos.STREAM_CODEC.decode(buffer);
                        Vec3 emitterPosition = new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble());
                        BlockPos target = BlockPos.STREAM_CODEC.decode(buffer);
                        int strengthId = buffer.readVarInt();
                        SpaceLaserRuntime.Strength[] strengths = SpaceLaserRuntime.Strength.values();
                        if (strengthId < 0 || strengthId >= strengths.length) {
                            throw new IllegalArgumentException("Unknown laser strength: " + strengthId);
                        }
                        int stateId = buffer.readVarInt();
                        SpaceLaserRuntime.BeamState[] states = SpaceLaserRuntime.BeamState.values();
                        if (stateId < 0 || stateId >= states.length) {
                            throw new IllegalArgumentException("Unknown laser beam state: " + stateId);
                        }
                        return new LaserBeamPayload(craftId, laserPosition, emitterPosition, target, strengths[strengthId], states[stateId]);
                    });

    public LaserBeamPayload {
        if (craftId == null || laserPosition == null || emitterPosition == null || target == null || strength == null || state == null) {
            throw new NullPointerException("Laser beam payload fields cannot be null");
        }
        laserPosition = laserPosition.immutable();
        target = target.immutable();
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
