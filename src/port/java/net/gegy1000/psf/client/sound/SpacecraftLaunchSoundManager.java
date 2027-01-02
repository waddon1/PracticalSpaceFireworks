package net.gegy1000.psf.client.sound;

import net.gegy1000.psf.server.entity.spacecraft.SpacecraftFlightEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Client-only owner for spacecraft launch sounds. Keeping sound instances
 * here prevents common entity classes from linking to client-only classes.
 */
public final class SpacecraftLaunchSoundManager {
    private static final Map<UUID, SpacecraftLaunchSound> ACTIVE_SOUNDS = new HashMap<>();

    private SpacecraftLaunchSoundManager() {}

    public static void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null) {
            ACTIVE_SOUNDS.clear();
            return;
        }

        Iterator<Map.Entry<UUID, SpacecraftLaunchSound>> iterator =
                ACTIVE_SOUNDS.entrySet().iterator();
        while (iterator.hasNext()) {
            if (iterator.next().getValue().isStopped()) {
                iterator.remove();
            }
        }

        for (var entity : level.entitiesForRendering()) {
            if (!(entity instanceof SpacecraftFlightEntity spacecraft)
                    || !spacecraft.isLaunchSoundActive()) {
                continue;
            }

            UUID id = spacecraft.getUUID();
            if (ACTIVE_SOUNDS.containsKey(id)) {
                continue;
            }

            SpacecraftLaunchSound sound = new SpacecraftLaunchSound(spacecraft);
            ACTIVE_SOUNDS.put(id, sound);
            minecraft.getSoundManager().play(sound);
        }
    }
}
