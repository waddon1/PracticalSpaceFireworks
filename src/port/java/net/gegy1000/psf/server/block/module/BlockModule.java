package net.gegy1000.psf.server.block.module;

import net.gegy1000.psf.server.init.PSFBlocks;
import net.gegy1000.psf.server.init.PSFBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/**
 * Directional module block. It must be mounted directly to the controller or
 * to a structural strut, matching the original PSF attachment rule.
 */
public final class BlockModule extends Block {
    public static final EnumProperty<Direction> FACING = BlockStateProperties.FACING;

    public BlockModule(BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.UP));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos position, BlockState state) {
        return new ModuleBlockEntity(PSFBlockEntities.MODULE.get(), position, state);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getClickedFace());
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos position) {
        BlockPos supportPosition = position.relative(state.getValue(FACING).getOpposite());
        BlockState support = level.getBlockState(supportPosition);
        return support.is(PSFBlocks.CONTROLLER_SIMPLE.get())
                || support.is(PSFBlocks.STRUT_CUBE.get());
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }
}
