package net.gegy1000.psf.client;

import net.gegy1000.psf.server.network.WeatherScanPayload;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Small client cache of the selected spacecraft's last weather scan readings. */
public final class WeatherScanClientState {
    private static final int MAX_CACHED_CRAFTS = 4;
    private static final Map<UUID, List<WeatherScanPayload.ScannerReading>> SCANS =
            new LinkedHashMap<>(8, 0.75F, true);

    private WeatherScanClientState() {}

    public static void accept(WeatherScanPayload payload) {
        SCANS.put(payload.craftId(), payload.scanners());
        while (SCANS.size() > MAX_CACHED_CRAFTS) {
            UUID eldest = SCANS.keySet().iterator().next();
            SCANS.remove(eldest);
        }
    }

    /** Null means the server has not replied; an empty list means no completed scan exists. */
    public static List<WeatherScanPayload.ScannerReading> get(UUID craftId) {
        return SCANS.get(craftId);
    }

    public static void clear() {
        SCANS.clear();
    }
}
