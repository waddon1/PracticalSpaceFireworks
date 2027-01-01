package net.gegy1000.psf.server.item;

import net.gegy1000.psf.server.block.control.SpacecraftComputerMenuProvider;
import net.gegy1000.psf.server.spacecraft.OrbitingSpacecraftData;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;

import java.util.Optional;
import java.util.UUID;

/** Portable remote bound to one persistent spacecraft UUID and dimension. */
public final class ItemSpacecraftRemote extends Item {
    private static final String CRAFT_ID = "psf_craft_id";
    private static final String DIMENSION = "psf_dimension";

    public ItemSpacecraftRemote(Properties properties) {
        super(properties.stacksTo(1));
    }

    public static boolean bind(ItemStack stack, UUID craftId, String dimension) {
        if (stack.isEmpty() || !(stack.getItem() instanceof ItemSpacecraftRemote)) return false;
        CompoundTag tag = new CompoundTag();
        tag.putString(CRAFT_ID, craftId.toString());
        tag.putString(DIMENSION, dimension);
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
            return Optional.of(new Binding(UUID.fromString(id), dimension));
        } catch (IllegalArgumentException exception) {
            return Optional.empty();
        }
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide()) return InteractionResultHolder.success(stack);
        if (!(player instanceof ServerPlayer serverPlayer) || !(level instanceof ServerLevel currentLevel)) {
            return InteractionResultHolder.pass(stack);
        }

        Optional<Binding> binding = binding(stack);
        if (binding.isEmpty()) {
            serverPlayer.sendSystemMessage(net.minecraft.network.chat.Component.translatable(
                    "message.practicalspacefireworks.remote_unbound"));
            return InteractionResultHolder.fail(stack);
        }

        Binding target = binding.get();
        ServerLevel targetLevel = currentLevel.getServer().getAllLevels().stream()
                .filter(candidate -> candidate.dimension().toString().equals(target.dimension()))
                .findFirst().orElse(null);
        if (targetLevel == null) {
            serverPlayer.sendSystemMessage(net.minecraft.network.chat.Component.translatable(
                    "message.practicalspacefireworks.remote_unavailable"));
            return InteractionResultHolder.fail(stack);
        }

        OrbitingSpacecraftData data = targetLevel.getDataStorage().get(OrbitingSpacecraftData.TYPE);
        if (data == null || data.find(target.craftId()).isEmpty()) {
            serverPlayer.sendSystemMessage(net.minecraft.network.chat.Component.translatable(
                    "message.practicalspacefireworks.remote_unavailable"));
            return InteractionResultHolder.fail(stack);
        }

        serverPlayer.openMenu(new SpacecraftComputerMenuProvider(targetLevel, target.craftId()));
        return InteractionResultHolder.consume(stack);
    }

    private record Binding(UUID craftId, String dimension) {}
}
