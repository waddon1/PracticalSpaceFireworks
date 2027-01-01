package net.gegy1000.psf.server.block.module;

import net.minecraft.world.level.block.state.BlockBehaviour;

/**
 * Structural spacecraft fuel manifold. It aggregates propellant stored in
 * connected fuel tanks through its owning controller.
 */
public final class BlockFuelValve extends BlockModule {
    public BlockFuelValve(BlockBehaviour.Properties properties) {
        super(properties, true);
    }

    @Override
    public boolean isDirectional() {
        return false;
    }

    @Override
    public boolean isStructuralModule() {
        return true;
    }
}
