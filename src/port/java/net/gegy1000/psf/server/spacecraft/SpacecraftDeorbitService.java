package net.gegy1000.psf.server.spacecraft;

import net.gegy1000.psf.PracticalSpaceFireworks;
import net.gegy1000.psf.server.entity.spacecraft.SpacecraftFlightEntity;
import net.gegy1000.psf.server.init.PSFEntities;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;

import java.util.Objects;
import java.util.UUID;

/** Transfers an orbiting craft back to a falling, powerless flight entity. */
public final class SpacecraftDeorbitService {
    private SpacecraftDeorbitService() {}

    public static Result deorbit(ServerLevel level, UUID craftId) {
        Objects.requireNonNull(level, "level");
        Objects.requireNonNull(craftId, "craftId");

        OrbitingSpacecraftData data = OrbitingSpacecraftData.get(level);
        var info = data.find(craftId);
        if (info.isEmpty()) return Result.UNAVAILABLE;

        final SpacecraftSnapshot snapshot;
        try {
            snapshot = SpacecraftSnapshot.load(info.get().snapshot(), level.registryAccess());
        } catch (RuntimeException exception) {
            PracticalSpaceFireworks.LOGGER.error(
                    "Cannot deorbit spacecraft {} because its snapshot is invalid", craftId, exception);
            return Result.INVALID_SNAPSHOT;
        }

        SpacecraftFlightEntity entity = PSFEntities.SPACECRAFT_FLIGHT.get()
                .create(level, EntitySpawnReason.TRIGGERED);
        if (entity == null) return Result.SPAWN_FAILED;

        try {
            var craft = info.get();
            entity.configureForDeorbit(craft.name(), craft.anchor(), snapshot, craft.dryMass(),
                    craft.orbitPosition(), craft.yaw(), craft.pitch());
            if (!level.addFreshEntity(entity)) return Result.SPAWN_FAILED;
            if (!data.remove(craftId)) {
                entity.discard();
                return Result.UNAVAILABLE;
            }
            return Result.SUCCESS;
        } catch (RuntimeException exception) {
            entity.discard();
            PracticalSpaceFireworks.LOGGER.error(
                    "Could not start deorbit for spacecraft {}", craftId, exception);
            return Result.SPAWN_FAILED;
        }
    }

    public enum Result {
        SUCCESS,
        UNAVAILABLE,
        INVALID_SNAPSHOT,
        SPAWN_FAILED
    }
}
