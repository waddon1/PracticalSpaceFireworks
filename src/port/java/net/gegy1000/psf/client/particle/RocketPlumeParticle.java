package net.gegy1000.psf.client.particle;

import net.gegy1000.psf.server.init.PSFParticleTypes;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.RandomSource;

/**
 * Long-lived, animated and emissive exhaust plume restored from the original
 * seven-second rocket plume effect.
 */
public final class RocketPlumeParticle extends SingleQuadParticle {
    private static final int BASE_LIFETIME = 7 * 20;
    private final SpriteSet sprites;
    private final float baseYellow;
    private final float baseBrightness;
    private final float rotationSpeed;
    private final float initialSize;

    private RocketPlumeParticle(ClientLevel level, double x, double y, double z,
                                double xd, double yd, double zd,
                                SpriteSet sprites, RandomSource random) {
        super(level, x, y, z, xd, yd, zd, sprites.first());
        this.sprites = sprites;
        this.lifetime = BASE_LIFETIME + random.nextInt(10);
        this.baseYellow = 0.7F + random.nextFloat() * 0.3F;
        this.baseBrightness = 0.8F + random.nextFloat() * 0.2F;
        this.rotationSpeed = (random.nextFloat() - 0.5F) * 0.01F
                * (float) (2.0D * Math.PI);
        this.initialSize = 1.25F + random.nextFloat() * 0.35F;
        this.quadSize = initialSize;
        this.gravity = 0.0F;
        this.friction = 0.99F;
        this.hasPhysics = true;
        this.roll = random.nextFloat() * (float) (2.0D * Math.PI);
        this.setSpriteFromAge(sprites);
        updateAppearance(0.0F);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.removed) return;

        this.roll += rotationSpeed;
        this.setSpriteFromAge(sprites);

        float progress = Math.min((float) this.age / this.lifetime, 1.0F);
        updateAppearance(progress);

        // The legacy plume spread and rose gently after touching the ground.
        if (this.onGround) {
            this.hasPhysics = false;
            this.yd = 0.025D + this.random.nextDouble() * 0.05D;
            this.xd += (this.random.nextDouble() - 0.5D) * 0.15D;
            this.zd += (this.random.nextDouble() - 0.5D) * 0.15D;
        }
    }

    private void updateAppearance(float ageFraction) {
        float transition = Math.min(ageFraction * 1.5F, 1.0F);
        float red = lerp(1.0F, 0.83F, transition) * baseBrightness;
        float green = lerp(baseYellow * 0.9F, 0.83F, transition) * baseBrightness;
        float blue = lerp(0.0F, 0.83F, transition) * baseBrightness;
        this.setColor(red, green, blue);
        this.setAlpha(ageFraction > 0.82F ? 1.0F - (ageFraction - 0.82F) / 0.18F : 1.0F);
        this.quadSize = initialSize * (1.0F + ageFraction * 0.28F);
    }

    @Override
    public float getQuadSize(float partialTick) {
        return this.quadSize;
    }

    @Override
    public int getLightCoords(float partialTick) {
        // The hot core remains emissive even in darkness.
        return 0x00F000F0;
    }

    @Override
    protected Layer getLayer() {
        return Layer.TRANSLUCENT;
    }

    private static float lerp(float from, float to, float amount) {
        return from + (to - from) * amount;
    }

    public static final class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;

        public Provider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level,
                                       double x, double y, double z,
                                       double xd, double yd, double zd,
                                       RandomSource random) {
            return new RocketPlumeParticle(level, x, y, z, xd, yd, zd, sprites, random);
        }
    }
}
