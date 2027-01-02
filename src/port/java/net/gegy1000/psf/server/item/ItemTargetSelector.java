package net.gegy1000.psf.server.item;

import net.gegy1000.psf.server.spacecraft.OrbitingSpacecraftData;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;

/**
 * Selects a surface block for the nearest orbiting spacecraft equipped with
 * one or more orbital lasers, matching the original target-selector workflow.
 */
public final class ItemTargetSelector extends Item {
    private static final double REACH = 500.0D;

    public ItemTargetSelector(Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.PASS;
        }

        Vec3 start = player.getEyePosition();
        Vec3 end = start.add(player.getLookAngle().scale(REACH));
        BlockHitResult hit = serverLevel.clip(new ClipContext(start, end,
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        if (hit.getType() != HitResult.Type.BLOCK) {
            serverPlayer.sendSystemMessage(Component.translatable(
                    "message.practicalspacefireworks.target_selector.no_target"));
            return InteractionResult.FAIL;
        }

        BlockPos target = hit.getBlockPos().immutable();
        OrbitingSpacecraftData data = OrbitingSpacecraftData.get(serverLevel);
        var candidate = data.crafts().stream()
                .filter(craft -> !data.lasers(serverLevel, craft.id()).isEmpty())
                .min(Comparator.comparingDouble(craft ->
                        craft.orbitPosition().distanceToSqr(Vec3.atCenterOf(target))));

        if (candidate.isEmpty()) {
            serverPlayer.sendSystemMessage(Component.translatable(
                    "message.practicalspacefireworks.target_selector.no_laser"));
            return InteractionResult.FAIL;
        }

        var craft = candidate.get();
        boolean activated = false;
        for (var laser : data.lasers(serverLevel, craft.id())) {
            activated |= data.activateLaser(serverLevel, craft.id(), laser.relativePosition(), target);
        }
        if (!activated) {
            serverPlayer.sendSystemMessage(Component.translatable(
                    "message.practicalspacefireworks.target_selector.out_of_range", craft.name()));
            return InteractionResult.FAIL;
        }

        serverPlayer.displayClientMessage(Component.translatable(
                "message.practicalspacefireworks.target_selector.activated",
                craft.name(), target.getX(), target.getY(), target.getZ()), true);
        return InteractionResult.CONSUME;
    }
}
