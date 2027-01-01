package net.gegy1000.psf.server.block.module;

import net.minecraft.world.level.block.state.BlockBehaviour;

/**
 * Structural fuel tank. A tank can attach to any controller or structural
 * module face and connects onward on all faces, as in the original PSF block.
 */
public final class BlockFuelTank extends BlockModule {
    public BlockFuelTank(BlockBehaviour.Properties properties) {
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
