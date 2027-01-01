package net.gegy1000.psf.client;

import net.gegy1000.psf.server.network.TerrainScanPayload;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Client cache of surveys explicitly requested by selecting a spacecraft. */
public final class TerrainScanClientState {
    private static final Map<UUID, TerrainScanPayload> SCANS = new HashMap<>();

    private TerrainScanClientState() {}

    public static void accept(TerrainScanPayload payload) {
        SCANS.put(payload.craftId(), payload);
    }

    public static TerrainScanPayload get(UUID craftId) {
        return SCANS.get(craftId);
    }

    public static void clear() {
        SCANS.clear();
    }
}
