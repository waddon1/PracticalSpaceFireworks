package net.gegy1000.psf.client.render.laser;

import net.gegy1000.psf.server.network.LaserBeamPayload;
import net.gegy1000.psf.server.spacecraft.SpaceLaserRuntime;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.gegy1000.psf.server.init.PSFSounds;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Client-only cache of server-authoritative beam transitions for rendering and audio. */
public final class LaserBeamClientState {
    private static final Map<Key, BeamVisual> BEAMS = new HashMap<>();
    private static ClientLevel trackedLevel;

    private LaserBeamClientState() {}

    public static void accept(LaserBeamPayload payload) {
        Key key = new Key(payload.craftId(), payload.laserPosition());
        if (payload.state() == SpaceLaserRuntime.BeamState.COMPLETE) {
            BeamVisual previous = BEAMS.get(key);
            if (previous != null) {
                BEAMS.put(key, new BeamVisual(previous.emitterPosition(), previous.target(), previous.strength(), payload.state(), 0));
            }
            return;
        }
        BEAMS.put(key, new BeamVisual(payload.emitterPosition(), payload.target(), payload.strength(), payload.state(), 0));
        if (payload.state() == SpaceLaserRuntime.BeamState.FIRING) {
            var level = Minecraft.getInstance().level;
            if (level != null) {
                Vec3 emitter = payload.emitterPosition();
                level.playLocalSound(emitter.x, emitter.y, emitter.z, PSFSounds.LASER_FIRE.get(),
                        SoundSource.BLOCKS, 4.0F, 1.0F, false);
            }
        }
    }

    public static void tick() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != trackedLevel) {
            BEAMS.clear();
            trackedLevel = level;
        }
        if (level != null) {
            for (BeamVisual visual : BEAMS.values()) {
                if (visual.state() != SpaceLaserRuntime.BeamState.FIRING || visual.age() % 3 != 0) continue;
                Vec3 emitter = visual.emitterPosition();
                double spread = 0.65D;
                level.addParticle(ParticleTypes.SMOKE,
                        emitter.x + (ThreadLocalRandom.current().nextDouble() - 0.5D) * spread,
                        emitter.y + 0.9D,
                        emitter.z + (ThreadLocalRandom.current().nextDouble() - 0.5D) * spread,
                        0.0D, 0.015D, 0.0D);
                level.addParticle(ParticleTypes.END_ROD,
                        emitter.x + (ThreadLocalRandom.current().nextDouble() - 0.5D) * 0.35D,
                        emitter.y + 0.8D,
                        emitter.z + (ThreadLocalRandom.current().nextDouble() - 0.5D) * 0.35D,
                        0.0D, 0.025D, 0.0D);
            }
        }
        BEAMS.replaceAll((key, visual) -> new BeamVisual(
                visual.emitterPosition(), visual.target(), visual.strength(), visual.state(), visual.age() + 1));
        BEAMS.entrySet().removeIf(entry ->
                entry.getValue().state() == SpaceLaserRuntime.BeamState.COMPLETE
                        && entry.getValue().age() > 20);
    }

    public static Map<Key, BeamVisual> snapshot() {
        return Map.copyOf(BEAMS);
    }

    public static void clear() {
        BEAMS.clear();
        trackedLevel = Minecraft.getInstance().level;
    }

    public record Key(UUID craftId, BlockPos laserPosition) {
        public Key {
            laserPosition = laserPosition.immutable();
        }
    }

    public record BeamVisual(Vec3 emitterPosition, BlockPos target, SpaceLaserRuntime.Strength strength, SpaceLaserRuntime.BeamState state, int age) {
        public BeamVisual {
            target = target.immutable();
        }
    }
}
