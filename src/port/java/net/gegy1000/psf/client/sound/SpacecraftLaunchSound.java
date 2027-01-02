package net.gegy1000.psf.client.sound;

import net.gegy1000.psf.server.entity.spacecraft.SpacecraftFlightEntity;
import net.gegy1000.psf.server.init.PSFSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;

/**
 * Continuous launch audio that follows a spacecraft and reproduces the
 * original distance curve and shutdown fade.
 */
public final class SpacecraftLaunchSound extends AbstractTickableSoundInstance {
    private static final float FULL_VOLUME_DISTANCE = 128.0F;
    private static final float FADE_DISTANCE = 64.0F;
    private static final int FADE_OUT_TICKS = 20;

    private final SpacecraftFlightEntity spacecraft;
    private boolean fadingOut;
    private int fadeOutTicks = FADE_OUT_TICKS;
    private float fadeStartVolume = 1.0F;

    public SpacecraftLaunchSound(SpacecraftFlightEntity spacecraft) {
        super(PSFSounds.SPACECRAFT_LAUNCH.get(), SoundSource.BLOCKS,
                SoundInstance.createUnseededRandom());
        this.spacecraft = spacecraft;
        this.looping = true;
        this.volume = 1.0F;
        this.pitch = 1.0F;
        this.attenuation = SoundInstance.Attenuation.NONE;
        updatePosition();
    }

    @Override
    public void tick() {
        if (!fadingOut && (spacecraft.isRemoved() || !spacecraft.isLaunchSoundActive())) {
            fadingOut = true;
            fadeStartVolume = volume;
        }

        if (fadingOut) {
            fadeOutTicks--;
            volume = fadeStartVolume * Math.max(0.0F, fadeOutTicks / (float) FADE_OUT_TICKS);
            if (fadeOutTicks <= 0) {
                stop();
            }
            return;
        }

        updatePosition();
        Entity cameraEntity = Minecraft.getInstance().getCameraEntity();
        if (cameraEntity == null) {
            return;
        }

        // Preserve the legacy vertical-distance scaling: the original sound
        // measured listener distance against one eighth of the craft altitude.
        double dx = cameraEntity.getX() - spacecraft.getX();
        double dy = cameraEntity.getY() - spacecraft.getY() / 8.0D;
        double dz = cameraEntity.getZ() - spacecraft.getZ();
        float distance = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        float fade = 1.0F - Math.max(0.0F, distance - FULL_VOLUME_DISTANCE) / FADE_DISTANCE;
        volume = Math.max(0.0F, Math.min(1.0F, fade));
    }

    private void updatePosition() {
        this.x = spacecraft.getX();
        this.y = spacecraft.getY();
        this.z = spacecraft.getZ();
    }
}
