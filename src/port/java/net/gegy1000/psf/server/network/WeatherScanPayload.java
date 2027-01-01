package net.gegy1000.psf.server.network;

import net.gegy1000.psf.PracticalSpaceFireworks;
import net.gegy1000.psf.server.spacecraft.OrbitingSpacecraftData;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Bounded weather readings transferred when a spacecraft is selected. */
public record WeatherScanPayload(UUID craftId, List<ScannerReading> scanners) implements CustomPacketPayload {
    public static final Type<WeatherScanPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(PracticalSpaceFireworks.MOD_ID, "weather_scan"));
    private static final int MAX_SCANNERS = 256;
    public static final StreamCodec<RegistryFriendlyByteBuf, WeatherScanPayload> STREAM_CODEC =
            StreamCodec.of(WeatherScanPayload::encode, WeatherScanPayload::decode);

    public WeatherScanPayload {
        if (craftId == null || scanners == null) throw new NullPointerException("Weather payload fields cannot be null");
        if (scanners.size() > MAX_SCANNERS) throw new IllegalArgumentException("Too many weather scanners");
        scanners = List.copyOf(scanners);
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, STREAM_CODEC);
    }

    public static WeatherScanPayload empty(UUID craftId) {
        return new WeatherScanPayload(craftId, List.of());
    }

    public static WeatherScanPayload from(UUID craftId, List<OrbitingSpacecraftData.WeatherScanInfo> scans) {
        List<ScannerReading> readings = scans.stream().limit(MAX_SCANNERS)
                .map(scan -> new ScannerReading(scan.relativePosition().getX(),
                        scan.relativePosition().getY(), scan.relativePosition().getZ(),
                        Math.max(0, scan.clearWeatherTime()), Math.max(0, scan.rainTime()),
                        Math.max(0, scan.thunderTime())))
                .toList();
        return new WeatherScanPayload(craftId, readings);
    }

    private static void encode(RegistryFriendlyByteBuf buffer, WeatherScanPayload payload) {
        buffer.writeUUID(payload.craftId);
        buffer.writeVarInt(payload.scanners.size());
        for (ScannerReading scan : payload.scanners) {
            buffer.writeVarInt(scan.x());
            buffer.writeVarInt(scan.y());
            buffer.writeVarInt(scan.z());
            buffer.writeVarInt(scan.clearWeatherTicks());
            buffer.writeVarInt(scan.rainTicks());
            buffer.writeVarInt(scan.thunderTicks());
        }
    }

    private static WeatherScanPayload decode(RegistryFriendlyByteBuf buffer) {
        UUID craftId = buffer.readUUID();
        int count = buffer.readVarInt();
        if (count < 0 || count > MAX_SCANNERS) {
            throw new IllegalArgumentException("Invalid weather scanner count");
        }
        List<ScannerReading> readings = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            int x = buffer.readVarInt();
            int y = buffer.readVarInt();
            int z = buffer.readVarInt();
            int clear = buffer.readVarInt();
            int rain = buffer.readVarInt();
            int thunder = buffer.readVarInt();
            if (clear < 0 || rain < 0 || thunder < 0) {
                throw new IllegalArgumentException("Invalid negative weather timer");
            }
            readings.add(new ScannerReading(x, y, z, clear, rain, thunder));
        }
        return new WeatherScanPayload(craftId, readings);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public record ScannerReading(int x, int y, int z, int clearWeatherTicks,
                                 int rainTicks, int thunderTicks) {}
}
