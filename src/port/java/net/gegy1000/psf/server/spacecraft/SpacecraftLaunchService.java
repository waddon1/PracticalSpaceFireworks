package net.gegy1000.psf.server.spacecraft;

import net.gegy1000.psf.PracticalSpaceFireworks;
import net.gegy1000.psf.server.entity.spacecraft.SpacecraftFlightEntity;
import net.gegy1000.psf.server.init.PSFEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.ArrayList;
import java.util.List;

/**
 * Performs the launch hand-off from a placed controller assembly to a
 * server-authoritative spacecraft entity.
 *
 * <p>All validation and snapshot capture happen before any mutation. The
 * flight entity is added successfully before source blocks are removed. If a
 * block removal unexpectedly fails, the removed part of the assembly is
 * restored from the captured block and block-entity data and the entity is
 * discarded.</p>
 */
public final class SpacecraftLaunchService {
    private SpacecraftLaunchService() {}

    public static LaunchResult launch(ServerLevel level, BlockPos controllerPosition) {
        if (level == null || controllerPosition == null) {
            return LaunchResult.failure("Launch requires a server level and controller position.");
        }

        SpacecraftFlightEntity entity = null;
        SpacecraftSnapshot snapshot = null;
        List<SpacecraftSnapshot.Part> removedParts = new ArrayList<>();
        try {
            SpacecraftStructureScanner.Result scan =
                    SpacecraftStructureScanner.scan(level, controllerPosition);
            SpacecraftAssemblyValidator.PropulsionValidation validation =
                    SpacecraftAssemblyValidator.validatePropulsion(level, controllerPosition, scan);
            if (!validation.isValid()) {
                return LaunchResult.failure(String.join(" ", validation.errors()));
            }

            snapshot = SpacecraftSnapshot.capture(level, controllerPosition, scan);
            if (!snapshot.isUnchanged(level)) {
                return LaunchResult.failure("The spacecraft structure changed during launch validation. Try again.");
            }

            SpacecraftMass.Result mass = SpacecraftMass.calculate(level, snapshot);
            if (!mass.complete() || mass.dryMass() <= 0.0D) {
                return LaunchResult.failure("Could not calculate a complete spacecraft mass.");
            }

            SpacecraftFuelMass.Result fuel = SpacecraftFuelMass.calculate(snapshot, level.registryAccess());
            if (!fuel.complete() || fuel.keroseneAmount() <= 0 || fuel.liquidOxygenAmount() <= 0) {
                return LaunchResult.failure("The spacecraft needs kerosene and liquid oxygen in its fuel tanks.");
            }

            SpacecraftPropulsion.Result propulsion =
                    SpacecraftPropulsion.inspect(snapshot, level.registryAccess());
            if (!propulsion.hasPropulsion()) {
                return LaunchResult.failure("No connected, operational thrusters were found.");
            }

            entity = PSFEntities.SPACECRAFT_FLIGHT.get().create(level, EntitySpawnReason.TRIGGERED);
            if (entity == null) {
                return LaunchResult.failure("Minecraft could not create the spacecraft flight entity.");
            }
            entity.configureForLaunch("Unnamed Craft", controllerPosition, snapshot, mass.dryMass());

            // Final optimistic-concurrency guard immediately before adding the
            // entity and beginning the world mutation.
            if (!snapshot.isUnchanged(level)) {
                entity.discard();
                return LaunchResult.failure("The spacecraft changed before launch could begin.");
            }
            if (!level.addFreshEntity(entity)) {
                entity.discard();
                return LaunchResult.failure("Minecraft refused to add the spacecraft flight entity.");
            }

            for (SpacecraftSnapshot.Part part : snapshot.parts()) {
                BlockPos worldPosition = snapshot.minimum().offset(part.relativePosition());
                boolean changed = level.setBlock(worldPosition, Blocks.AIR.defaultBlockState(), 3);
                boolean removed = level.getBlockState(worldPosition).isAir();

                // Record every component that no longer matches its captured
                // state, even if a block callback caused setBlock to report
                // failure after partially applying the change.
                if (removed || !part.state().equals(level.getBlockState(worldPosition))) {
                    removedParts.add(part);
                }

                if (!changed || !removed) {
                    boolean restored = restore(level, snapshot, removedParts);
                    entity.discard();
                    return LaunchResult.failure(restored
                            ? "Launch was cancelled because a spacecraft block could not be removed."
                            : "Launch was cancelled, but the spacecraft structure could not be fully restored. Check the launch area.");
                }
            }

            PracticalSpaceFireworks.LOGGER.info(
                    "Launched spacecraft {} at {} with {} blocks and {} dry mass",
                    entity.getUUID(), controllerPosition, snapshot.size(), mass.dryMass());
            return LaunchResult.success(entity.getUUID().toString());
        } catch (RuntimeException exception) {
            boolean restored = snapshot == null || restore(level, snapshot, removedParts);
            if (entity != null && !entity.isRemoved()) {
                entity.discard();
            }
            PracticalSpaceFireworks.LOGGER.error(
                    "Spacecraft launch failed at {}", controllerPosition, exception);
            return LaunchResult.failure(restored
                    ? "Spacecraft launch failed safely. Check the server log for details."
                    : "Spacecraft launch failed and automatic restoration was incomplete. Check the server log and launch area.");
        }
    }

    private static boolean restore(ServerLevel level, SpacecraftSnapshot snapshot,
                                   List<SpacecraftSnapshot.Part> removedParts) {
        boolean restored = true;
        for (SpacecraftSnapshot.Part part : removedParts) {
            BlockPos worldPosition = snapshot.minimum().offset(part.relativePosition());
            try {
                boolean blockRestored = level.setBlock(worldPosition, part.state(), 3);
                if (!blockRestored && !level.getBlockState(worldPosition).equals(part.state())) {
                    restored = false;
                    continue;
                }

                CompoundTag blockEntityData = part.blockEntityData();
                if (blockEntityData != null) {
                    blockEntityData.putInt("x", worldPosition.getX());
                    blockEntityData.putInt("y", worldPosition.getY());
                    blockEntityData.putInt("z", worldPosition.getZ());
                    BlockEntity blockEntity = BlockEntity.loadStatic(
                            worldPosition, part.state(), blockEntityData, level.registryAccess());
                    if (blockEntity == null) {
                        restored = false;
                    } else {
                        level.setBlockEntity(worldPosition, blockEntity);
                    }
                }
            } catch (RuntimeException exception) {
                restored = false;
                PracticalSpaceFireworks.LOGGER.error(
                        "Could not restore spacecraft component at {}", worldPosition, exception);
            }
        }
        return restored;
    }

    public record LaunchResult(boolean launched, String message, String entityId) {
        public static LaunchResult success(String entityId) {
            return new LaunchResult(true, "Spacecraft launch initiated.", entityId);
        }

        public static LaunchResult failure(String message) {
            return new LaunchResult(false, message, "");
        }
    }
}
