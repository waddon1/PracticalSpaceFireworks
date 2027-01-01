package net.gegy1000.psf.server.block.controller;

import net.gegy1000.psf.server.init.PSFBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Persistent server-side state holder for a spacecraft controller. */
public final class ControllerBlockEntity extends BlockEntity {
    public ControllerBlockEntity(BlockPos position, BlockState state) {
        super(PSFBlockEntities.CONTROLLER.get(), position, state);
    }
}