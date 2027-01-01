package net.gegy1000.psf.server.block.module;

import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.item.ItemStack;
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
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        return List.of(new ItemStack(PSFItems.FUEL_TANK.get()),
                new ItemStack(PSFItems.FUEL_VALVE.get()));
    }
}
