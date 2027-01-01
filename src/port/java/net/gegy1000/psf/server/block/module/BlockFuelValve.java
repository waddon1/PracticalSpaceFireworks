package net.gegy1000.psf.server.block.module;

import net.minecraft.world.level.block.state.BlockBehaviour;

/**
 * Fuel manifold using the original tank's multipart casing. The controller
 * aggregates connected tank contents for this module's propulsion consumers.
 */
public final class BlockFuelValve extends BlockFuelTank {
    public BlockFuelValve(BlockBehaviour.Properties properties) {
        super(properties);
    }
}
