package net.gegy1000.psf.client;

import net.gegy1000.psf.server.network.CraftPreviewPayload;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Small LRU cache of the selected craft's block-state preview. */
public final class CraftPreviewClientState {
    private static final int MAX_CACHED_CRAFTS = 4;
    private static final Map<UUID, List<CraftPreviewPayload.Part>> CRAFTS =
            new LinkedHashMap<>(8, 0.75F, true);

    private CraftPreviewClientState() {}

    public static void accept(CraftPreviewPayload payload) {
        CRAFTS.put(payload.craftId(), payload.parts());
        while (CRAFTS.size() > MAX_CACHED_CRAFTS) {
            UUID eldest = CRAFTS.keySet().iterator().next();
            CRAFTS.remove(eldest);
        }
    }

    public static List<CraftPreviewPayload.Part> get(UUID craftId) {
        return CRAFTS.get(craftId);
    }

    public static void clear() {
        CRAFTS.clear();
    }
}
