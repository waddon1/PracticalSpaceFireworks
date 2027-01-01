package net.gegy1000.psf.server.block.module;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Three-block directional solar panel, ported from the original
 * BlockMultiblockModule implementation. The master owns two invisible
 * dummy blocks extending in its facing direction.
 */
public final class BlockLargeSolarPanel extends BlockModule {
    public static final BooleanProperty DUMMY = BooleanProperty.create("dummy");
    private static final int HEIGHT = 3;

    public BlockLargeSolarPanel(BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(DUMMY, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(DUMMY);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState master = super.getStateForPlacement(context);
        if (master == null) {
            return null;
        }

        Direction facing = master.getValue(FACING);
        for (int i = 1; i < HEIGHT; i++) {
            BlockPos partPosition = context.getClickedPos().relative(facing, i);
            if (!context.getLevel().getBlockState(partPosition).canBeReplaced(context)) {
                return null;
            }
        }
        return master.setValue(DUMMY, false);
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos position) {
        return state.getValue(DUMMY) || super.canSurvive(state, level, position);
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos position,
                        BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, position, oldState, movedByPiston);
        if (level.isClientSide() || state.getValue(DUMMY) || oldState.is(this)) {
            return;
        }

        Direction facing = state.getValue(FACING);
        BlockState dummyState = state.setValue(DUMMY, true);
        for (int i = 1; i < HEIGHT; i++) {
            BlockPos dummyPosition = position.relative(facing, i);
            if (!level.setBlock(dummyPosition, dummyState, Block.UPDATE_ALL)) {
                removeParts(level, position, state);
                level.setBlock(position, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                return;
            }
            BlockEntity entity = level.getBlockEntity(dummyPosition);
            if (entity instanceof ModuleBlockEntity moduleEntity) {
                moduleEntity.setDummyMaster(position);
            }
        }
    }

    @Override
    public void playerWillDestroy(Level level, BlockPos position, BlockState state, Player player) {
        if (state.getValue(DUMMY) && !level.isClientSide()) {
            BlockEntity entity = level.getBlockEntity(position);
            if (entity instanceof ModuleBlockEntity moduleEntity) {
                BlockPos masterPosition = moduleEntity.dummyMasterPosition();
                if (masterPosition != null && level.getBlockState(masterPosition).is(this)) {
                    level.destroyBlock(masterPosition, true);
                }
            }
        }
        super.playerWillDestroy(level, position, state, player);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos position,
                         BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && !level.isClientSide() && !state.getValue(DUMMY)) {
            removeParts(level, position, state);
        }
        super.onRemove(state, level, position, newState, movedByPiston);
    }

    private void removeParts(Level level, BlockPos masterPosition, BlockState masterState) {
        Direction facing = masterState.getValue(FACING);
        for (int i = 1; i < HEIGHT; i++) {
            BlockPos partPosition = masterPosition.relative(facing, i);
            if (level.getBlockState(partPosition).is(this)
                    && level.getBlockState(partPosition).getValue(DUMMY)) {
                level.setBlock(partPosition, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
    }
}
