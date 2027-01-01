package net.gegy1000.psf.server.block.module;

import net.gegy1000.psf.server.block.controller.ControllerBlockEntity;
import net.gegy1000.psf.server.block.valve.FuelValveMenuProvider;
import net.gegy1000.psf.server.init.PSFItems;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.transfer.fluid.FluidUtil;

import java.util.List;

/**
 * Fuel manifold using the original tank's multipart casing. The controller
 * aggregates connected tank contents for the valve menu and propulsion system.
 */
public final class BlockFuelValve extends BlockFuelTank {
    public BlockFuelValve(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level,
                                          BlockPos position, Player player,
                                          InteractionHand hand, BlockHitResult hit) {
        if (FluidUtil.interactWithFluidHandler(player, hand, level, position,
                hit.getDirection(), null)) {
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.TRY_WITH_EMPTY_HAND;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level,
                                               BlockPos position, Player player, BlockHitResult hit) {
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }

        BlockEntity blockEntity = level.getBlockEntity(position);
        if (!(blockEntity instanceof ModuleBlockEntity valve)
                || !ModuleBlockEntity.FUEL_VALVE_MODULE_ID.equals(valve.moduleId())
                || valve.ownerController() == null
                || !level.hasChunkAt(valve.ownerController())
                || !(level.getBlockEntity(valve.ownerController()) instanceof ControllerBlockEntity controller)
                || !controller.connectedComponents().contains(position)) {
            player.sendOverlayMessage(Component.translatable("message.psf.fuel_valve.no_controller"));
            return InteractionResult.SUCCESS;
        }

        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.openMenu(new FuelValveMenuProvider(level, position));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        return List.of(new ItemStack(PSFItems.FUEL_TANK.get()),
                new ItemStack(PSFItems.FUEL_VALVE.get()));
    }
}
