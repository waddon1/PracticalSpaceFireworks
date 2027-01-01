package net.gegy1000.psf.client.render.laser;

import net.gegy1000.psf.server.network.LaserBeamPayload;
import net.gegy1000.psf.server.spacecraft.SpaceLaserRuntime;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Client-only cache of server-authoritative beam transitions for rendering and audio. */
public final class LaserBeamClientState {
    private static final Map<Key, BeamVisual> BEAMS = new HashMap<>();

    private LaserBeamClientState() {}

    public static void accept(LaserBeamPayload payload) {
        Key key = new Key(payload.craftId(), payload.laserPosition());
        if (payload.state() == SpaceLaserRuntime.BeamState.COMPLETE) {
            BeamVisual previous = BEAMS.get(key);
            if (previous != null) {
                BEAMS.put(key, new BeamVisual(previous.emitterPosition(), previous.target(), payload.state(), 0));
            }
            return;
        }
        BEAMS.put(key, new BeamVisual(payload.emitterPosition(), payload.target(), payload.state(), 0));
    }

    public static void tick() {
        BEAMS.replaceAll((key, visual) -> new BeamVisual(
                visual.emitterPosition(), visual.target(), visual.state(), visual.age() + 1));
        BEAMS.entrySet().removeIf(entry ->
                entry.getValue().state() == SpaceLaserRuntime.BeamState.COMPLETE
                        && entry.getValue().age() > 20);
    }

    public static Map<Key, BeamVisual> snapshot() {
        return Map.copyOf(BEAMS);
    }

    public static void clear() {
        BEAMS.clear();
    }

    public record Key(UUID craftId, BlockPos laserPosition) {
        public Key {
            laserPosition = laserPosition.immutable();
        }
    }

    public record BeamVisual(Vec3 emitterPosition, BlockPos target, SpaceLaserRuntime.BeamState state, int age) {
        public BeamVisual {
            target = target.immutable();
        }
    }
}
