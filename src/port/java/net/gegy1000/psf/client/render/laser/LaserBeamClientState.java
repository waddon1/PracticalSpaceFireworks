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
        if (payload.state() == SpaceLaserRuntime.BeamState.IMPACT) {
            spawnImpact(payload);
            return;
        }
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

    private static void spawnImpact(LaserBeamPayload payload) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        Vec3 impact = Vec3.atCenterOf(payload.target());
        ThreadLocalRandom random = ThreadLocalRandom.current();
        double scale = payload.strength().multiplier();
        level.addParticle(ParticleTypes.EXPLOSION_EMITTER, impact.x, impact.y, impact.z, 0.0D, 0.0D, 0.0D);
        int sparks = 18 + (int) (18 * scale);
        for (int i = 0; i < sparks; i++) {
            double angle = random.nextDouble(0.0D, Math.PI * 2.0D);
            double speed = random.nextDouble(0.12D, 0.48D) * scale;
            double vertical = random.nextDouble(0.04D, 0.32D) * scale;
            level.addParticle(ParticleTypes.END_ROD, impact.x, impact.y, impact.z,
                    Math.cos(angle) * speed, vertical, Math.sin(angle) * speed);
        }
        for (int i = 0; i < 12; i++) {
            double angle = random.nextDouble(0.0D, Math.PI * 2.0D);
            double radius = random.nextDouble(0.3D, 1.5D) * scale;
            level.addParticle(ParticleTypes.CLOUD,
                    impact.x + Math.cos(angle) * radius, impact.y + random.nextDouble(-0.2D, 0.5D) * scale,
                    impact.z + Math.sin(angle) * radius,
                    Math.cos(angle) * 0.08D * scale, 0.035D * scale, Math.sin(angle) * 0.08D * scale);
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
                boolean charging = visual.state() == SpaceLaserRuntime.BeamState.CHARGING;
                boolean firing = visual.state() == SpaceLaserRuntime.BeamState.FIRING;
                if ((!charging && !firing) || visual.age() % (charging ? 4 : 2) != 0) continue;

                Vec3 emitter = visual.emitterPosition();
                Vec3 target = Vec3.atCenterOf(visual.target());
                Vec3 direction = target.subtract(emitter);
                double length = direction.length();
                if (length < 1.0D) continue;
                Vec3 unit = direction.scale(1.0D / length);

                // Vanilla particles provide a reliable visible fallback even
                // if the custom geometry render pass is unavailable.
                int samples = charging ? 6 : 20;
                for (int i = 0; i < samples; i++) {
                    double progress = (i + ThreadLocalRandom.current().nextDouble()) / samples;
                    Vec3 point = emitter.add(direction.scale(progress));
                    double spread = charging ? 0.10D : 0.22D;
                    double offsetX = (ThreadLocalRandom.current().nextDouble() - 0.5D) * spread;
                    double offsetY = (ThreadLocalRandom.current().nextDouble() - 0.5D) * spread;
                    double offsetZ = (ThreadLocalRandom.current().nextDouble() - 0.5D) * spread;
                    level.addParticle(charging ? ParticleTypes.END_ROD : ParticleTypes.END_ROD,
                            point.x + offsetX, point.y + offsetY, point.z + offsetZ,
                            unit.x * (charging ? 0.01D : 0.025D),
                            unit.y * (charging ? 0.01D : 0.025D),
                            unit.z * (charging ? 0.01D : 0.025D));
                    if (!charging) {
                        level.addParticle(ParticleTypes.ELECTRIC_SPARK,
                                point.x + offsetX, point.y + offsetY, point.z + offsetZ,
                                unit.x * 0.10D, unit.y * 0.10D, unit.z * 0.10D);
                    }
                }

                // Keep a visible energy build-up at the emitter while charging.
                if (charging) {
                    level.addParticle(ParticleTypes.END_ROD,
                            emitter.x, emitter.y + 0.85D, emitter.z,
                            0.0D, 0.025D, 0.0D);
                } else {
                    level.addParticle(ParticleTypes.SMOKE,
                            emitter.x + (ThreadLocalRandom.current().nextDouble() - 0.5D) * 0.35D,
                            emitter.y + 0.9D,
                            emitter.z + (ThreadLocalRandom.current().nextDouble() - 0.5D) * 0.35D,
                            0.0D, 0.015D, 0.0D);
                }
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
