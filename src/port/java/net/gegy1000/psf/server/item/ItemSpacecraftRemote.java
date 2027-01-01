package net.gegy1000.psf.server.item;

import net.gegy1000.psf.server.block.control.SpacecraftComputerMenuProvider;
import net.gegy1000.psf.server.spacecraft.OrbitingSpacecraftData;
import net.gegy1000.psf.server.spacecraft.SpaceLaserRuntime;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.Optional;
import java.util.UUID;

/**
 * Portable remote bound to one persistent spacecraft. Right-click in the air
 * opens its dashboard; shift-right-clicking a block previews a laser target,
 * and an ordinary right-click confirms the shot.
 */
public final class ItemSpacecraftRemote extends Item {
    private static final String CRAFT_ID = "psf_craft_id";
    private static final String DIMENSION = "psf_dimension";
    private static final String LASER_X = "psf_laser_x";
    private static final String LASER_Y = "psf_laser_y";
    private static final String LASER_Z = "psf_laser_z";

    public ItemSpacecraftRemote(Properties properties) {
        super(properties.stacksTo(1));
    }

    public static boolean bind(ItemStack stack, UUID craftId, String dimension, BlockPos laserPosition) {
        if (stack.isEmpty() || !(stack.getItem() instanceof ItemSpacecraftRemote)) return false;
        CompoundTag tag = new CompoundTag();
        tag.putString(CRAFT_ID, craftId.toString());
        tag.putString(DIMENSION, dimension);
        if (laserPosition != null) {
            tag.putInt(LASER_X, laserPosition.getX());
            tag.putInt(LASER_Y, laserPosition.getY());
            tag.putInt(LASER_Z, laserPosition.getZ());
        }
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return true;
    }

    private static Optional<Binding> binding(ItemStack stack) {
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        if (customData == null) return Optional.empty();
        CompoundTag tag = customData.copyTag();
        String id = tag.getStringOr(CRAFT_ID, "");
        String dimension = tag.getStringOr(DIMENSION, "");
        if (id.isBlank() || dimension.isBlank()) return Optional.empty();
        try {
            BlockPos laser = tag.contains(LASER_X) && tag.contains(LASER_Y) && tag.contains(LASER_Z)
                    ? new BlockPos(tag.getIntOr(LASER_X, 0), tag.getIntOr(LASER_Y, 0), tag.getIntOr(LASER_Z, 0))
                    : null;
            return Optional.of(new Binding(UUID.fromString(id), dimension, laser));
        } catch (IllegalArgumentException exception) {
            return Optional.empty();
        }
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer serverPlayer) || !(level instanceof ServerLevel currentLevel)) {
            return InteractionResult.PASS;
        }

        Optional<Binding> binding = binding(stack);
        if (binding.isEmpty()) {
            serverPlayer.sendSystemMessage(Component.translatable("message.practicalspacefireworks.remote_unbound"));
            return InteractionResult.FAIL;
        }

        Binding target = binding.get();
        ServerLevel targetLevel = findLevel(currentLevel, target.dimension());
        if (targetLevel == null) {
            serverPlayer.sendSystemMessage(Component.translatable("message.practicalspacefireworks.remote_unavailable"));
            return InteractionResult.FAIL;
        }

        OrbitingSpacecraftData data = targetLevel.getDataStorage().get(OrbitingSpacecraftData.TYPE);
        if (data == null || data.find(target.craftId()).isEmpty()) {
            serverPlayer.sendSystemMessage(Component.translatable("message.practicalspacefireworks.remote_unavailable"));
            return InteractionResult.FAIL;
        }

        serverPlayer.openMenu(new SpacecraftComputerMenuProvider(targetLevel, target.craftId()));
        return InteractionResult.CONSUME;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (!(level instanceof ServerLevel serverLevel) || !(context.getPlayer() instanceof ServerPlayer player)) {
            return InteractionResult.PASS;
        }

        Optional<Binding> binding = binding(context.getItemInHand());
        if (binding.isEmpty()) {
            player.sendSystemMessage(Component.translatable("message.practicalspacefireworks.remote_unbound"));
            return InteractionResult.FAIL;
        }
        Binding target = binding.get();
        if (!serverLevel.dimension().toString().equals(target.dimension())) {
            player.sendSystemMessage(Component.translatable("message.practicalspacefireworks.remote_wrong_dimension"));
            return InteractionResult.FAIL;
        }

        OrbitingSpacecraftData data = serverLevel.getDataStorage().get(OrbitingSpacecraftData.TYPE);
        if (data == null || data.find(target.craftId()).isEmpty()) {
            player.sendSystemMessage(Component.translatable("message.practicalspacefireworks.remote_unavailable"));
            return InteractionResult.FAIL;
        }

        BlockPos laserPosition = target.laserPosition();
        if (laserPosition == null) {
            var lasers = data.lasers(serverLevel, target.craftId());
            if (lasers.isEmpty()) {
                player.sendSystemMessage(Component.translatable("message.practicalspacefireworks.no_laser"));
                return InteractionResult.FAIL;
            }
            laserPosition = lasers.get(0).relativePosition();
        }

        BlockPos targetPosition = context.getClickedPos();
        OrbitingSpacecraftData.CraftInfo craft = data.find(target.craftId()).orElseThrow();
        BlockPos craftPosition = BlockPos.containing(
                craft.orbitPosition().x, craft.orbitPosition().y, craft.orbitPosition().z);
        BlockPos surface = serverLevel.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, craftPosition);
        if (surface.distSqr(targetPosition) > SpaceLaserRuntime.MAX_TARGET_DISTANCE_SQUARED) {
            player.sendSystemMessage(Component.translatable("message.practicalspacefireworks.laser_out_of_range"));
            return InteractionResult.FAIL;
        }

        if (player.isShiftKeyDown()) {
            player.sendSystemMessage(Component.translatable("message.practicalspacefireworks.laser_target_preview",
                    targetPosition.getX(), targetPosition.getY(), targetPosition.getZ()));
            return InteractionResult.SUCCESS;
        }

        if (!data.activateLaser(serverLevel, target.craftId(), laserPosition, targetPosition)) {
            player.sendSystemMessage(Component.translatable("message.practicalspacefireworks.laser_activation_failed"));
            return InteractionResult.FAIL;
        }
        player.sendSystemMessage(Component.translatable("message.practicalspacefireworks.laser_activation_confirmed",
                targetPosition.getX(), targetPosition.getY(), targetPosition.getZ()));
        return InteractionResult.CONSUME;
    }

    private static ServerLevel findLevel(ServerLevel current, String dimension) {
        for (ServerLevel candidate : current.getServer().getAllLevels()) {
            if (candidate.dimension().toString().equals(dimension)) return candidate;
        }
        return null;
    }

    private record Binding(UUID craftId, String dimension, BlockPos laserPosition) {}
}
