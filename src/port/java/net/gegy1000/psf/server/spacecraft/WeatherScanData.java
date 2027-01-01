package net.gegy1000.psf.server.spacecraft;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;

/** Persistent readings from the original orbital weather scanner. */
public final class WeatherScanData {
    private static final String ROOT_KEY = "psf_weather_scan";

    private WeatherScanData() {}

    public static CompoundTag capture(ServerLevel level) {
        var data = level.getWeatherData();
        CompoundTag result = new CompoundTag();
        result.putInt("clear_weather_time", data.getClearWeatherTime());
        result.putInt("rain_time", data.getRainTime());
        result.putInt("thunder_time", data.getThunderTime());
        return result;
    }

    public static boolean hasScan(CompoundTag blockEntityData) {
        return blockEntityData != null && blockEntityData.getCompound(ROOT_KEY).isPresent();
    }

    public static CompoundTag read(CompoundTag blockEntityData) {
        return blockEntityData.getCompound(ROOT_KEY)
                .map(CompoundTag::copy).orElseGet(CompoundTag::new);
    }

    public static void write(CompoundTag blockEntityData, CompoundTag scanData) {
        blockEntityData.put(ROOT_KEY, scanData.copy());
    }
}
