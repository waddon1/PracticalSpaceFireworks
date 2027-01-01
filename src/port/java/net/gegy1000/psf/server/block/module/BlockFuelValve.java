package net.gegy1000.psf.server.block.module;

import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.transfer.fluid.FluidUtil;
import net.gegy1000.psf.server.block.controller.ControllerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.gegy1000.psf.server.init.PSFFluids;
import net.gegy1000.psf.server.init.PSFItems;

import java.util.List;

/**
 * Fuel manifold using the original tank's multipart casing. The controller
 * aggregates connected tank contents for this module's propulsion consumers.
 */
public final class BlockFuelValve extends BlockFuelTank {
    public BlockFuelValve(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level,
                                          net.minecraft.core.BlockPos position, Player player,
                                          InteractionHand hand, BlockHitResult hit) {
        if (FluidUtil.interactWithFluidHandler(player, hand, level, position,
                hit.getDirection(), null)) {
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.TRY_WITH_EMPTY_HAND;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level,
                                               net.minecraft.core.BlockPos position,
                                               Player player, BlockHitResult hit) {
        if (!level.isClientSide()) {
            BlockEntity blockEntity = level.getBlockEntity(position);
            if (!(blockEntity instanceof ModuleBlockEntity valve)
                    || valve.ownerController() == null
                    || !level.hasChunkAt(valve.ownerController())
                    || !(level.getBlockEntity(valve.ownerController()) instanceof ControllerBlockEntity controller)) {
                player.sendOverlayMessage(Component.translatable("message.psf.fuel_valve.no_controller"));
                return InteractionResult.SUCCESS;
            }

            int kerosene = 0;
            int oxygen = 0;
            int keroseneCapacity = 0;
            int oxygenCapacity = 0;
            int tankCount = 0;
            for (net.minecraft.core.BlockPos componentPosition : controller.connectedComponents()) {
                if (!level.hasChunkAt(componentPosition)) {
                    continue;
                }
                BlockEntity component = level.getBlockEntity(componentPosition);
                if (component instanceof ModuleBlockEntity tank
                        && ModuleBlockEntity.FUEL_TANK_MODULE_ID.equals(tank.moduleId())) {
                    tankCount++;
                    kerosene += tank.fuelAmount(0);
                    oxygen += tank.fuelAmount(1);
                    keroseneCapacity += 500;
                    oxygenCapacity += 500;
                }
            }

            player.sendOverlayMessage(Component.translatable("message.psf.fuel_valve.status",
                    kerosene, keroseneCapacity, oxygen, oxygenCapacity, tankCount));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        return List.of(new ItemStack(PSFItems.FUEL_TANK.get()),
                new ItemStack(PSFItems.FUEL_VALVE.get()));
    }
}
