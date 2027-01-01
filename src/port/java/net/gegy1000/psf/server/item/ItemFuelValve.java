package net.gegy1000.psf.server.item;

import net.gegy1000.psf.server.init.PSFBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Installs a fuel valve by converting an existing fuel tank in place.
 * The valve occupies the tank's position and exposes the other connected
 * tanks as one combined fluid handler.
 */
public final class ItemFuelValve extends Item {
    public ItemFuelValve(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        var level = context.getLevel();
        BlockPos position = context.getClickedPos();
        BlockState state = level.getBlockState(position);

        if (!state.is(PSFBlocks.FUEL_TANK.get())) {
            return InteractionResult.PASS;
        }

        var player = context.getPlayer();
        if (player != null && !player.mayUseItemAt(position, context.getClickedFace(), context.getItemInHand())) {
            return InteractionResult.FAIL;
        }

        if (!level.isClientSide()) {
            level.setBlock(position, PSFBlocks.FUEL_VALVE.get().defaultBlockState(), 3);
            if (player == null || !player.getAbilities().instabuild) {
                context.getItemInHand().shrink(1);
            }
            level.playSound(null, position, state.getSoundType().getPlaceSound(),
                    SoundSource.BLOCKS, 1.0F, 0.8F);
        }

        return InteractionResult.SUCCESS;
    }
}
