package net.gegy1000.psf.client;

import net.gegy1000.psf.server.entity.spacecraft.SpacecraftFlightEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * Recreates the original spacecraft launch camera shake.
 *
 * <p>Each nearby active launch contributes force-scaled shake, with distance
 * attenuation and reduced intensity while the player is airborne.</p>
 */
public final class SpacecraftCameraShake {
    private static double shakeX;
    private static double shakeY;
    private static double shakeZ;
    private static double previousShakeX;
    private static double previousShakeY;
    private static double previousShakeZ;

    private SpacecraftCameraShake() {}

    public static void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        ClientLevel level = minecraft.level;
        if (player == null || level == null || minecraft.isPaused()) {
            clear();
            return;
        }

        previousShakeX = shakeX;
        previousShakeY = shakeY;
        previousShakeZ = shakeZ;

        double totalShake = 0.0D;
        for (SpacecraftFlightEntity spacecraft : level.getEntitiesOfClass(
                SpacecraftFlightEntity.class, player.getBoundingBox().inflate(400.0D))) {
            double contribution = spacecraft.launchCameraShake();
            if (contribution <= 0.0D) continue;

            double distance = Math.max(10.0D, Math.min(400.0D, player.distanceTo(spacecraft)));
            totalShake += contribution * (1.0D - distance / 400.0D);
        }

        if (!player.onGround()) {
            totalShake *= 0.5D;
        }

        if (totalShake <= 1.0E-3D) {
            shakeX = shakeY = shakeZ = 0.0D;
            return;
        }

        double intensity = Math.min(totalShake, 0.25D);
        shakeX = (player.getRandom().nextDouble() * 2.0D - 1.0D) * intensity;
        shakeY = (player.getRandom().nextDouble() * 2.0D - 1.0D) * intensity;
        shakeZ = (player.getRandom().nextDouble() * 2.0D - 1.0D) * intensity;
    }

    public static void computeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        Minecraft minecraft = Minecraft.getInstance();
        double partialTick = event.getPartialTick();
        double x = previousShakeX + (shakeX - previousShakeX) * partialTick;
        double y = previousShakeY + (shakeY - previousShakeY) * partialTick;
        double z = previousShakeZ + (shakeZ - previousShakeZ) * partialTick;

        // The legacy effect translated the camera in three axes. The modern
        // camera event exposes angles, so apply a restrained angular equivalent.
        double degreesPerBlock = 20.0D;
        event.setYaw((float) (event.getYaw() + x * degreesPerBlock));
        event.setPitch((float) (event.getPitch() + y * degreesPerBlock));
        event.setRoll((float) (event.getRoll() + z * degreesPerBlock));
    }

    private static void clear() {
        previousShakeX = previousShakeY = previousShakeZ = 0.0D;
        shakeX = shakeY = shakeZ = 0.0D;
    }
}
