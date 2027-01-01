package net.gegy1000.psf.server.block.module;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/**
 * Two-block orbital laser module. The upper block is a structural dummy;
 * only the lower/master position represents the laser module.
 */
public final class BlockLaser extends BlockModule {
    public static final BooleanProperty DUMMY = BooleanProperty.create("dummy");

    public BlockLaser(BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState()
                .setValue(FACING, Direction.UP)
                .setValue(DUMMY, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(DUMMY);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction facing = context.getClickedFace();
        BlockPos master = context.getClickedPos();
        BlockPos supportPos = master.relative(facing.getOpposite());
        BlockState support = context.getLevel().getBlockState(supportPos);
        if (!isStructuralSupport(support)) {
            for (Direction candidate : Direction.values()) {
                BlockPos candidateSupport = master.relative(candidate.getOpposite());
                if (isStructuralSupport(context.getLevel().getBlockState(candidateSupport))) {
                    facing = candidate;
                    supportPos = candidateSupport;
                    break;
                }
            }
            if (!isStructuralSupport(context.getLevel().getBlockState(supportPos))) {
                return null;
            }
        }

        BlockPos dummyPos = master.relative(facing);
        if (!context.getLevel().getBlockState(dummyPos).canBeReplaced()) {
            return null;
        }
        return defaultBlockState().setValue(FACING, facing).setValue(DUMMY, false);
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos position) {
        if (state.getValue(DUMMY)) {
            BlockPos master = position.relative(state.getValue(FACING).getOpposite());
            BlockState masterState = level.getBlockState(master);
            return masterState.is(this) && !masterState.getValue(DUMMY)
                    && masterState.getValue(FACING) == state.getValue(FACING);
        }
        Direction facing = state.getValue(FACING);
        return isStructuralSupport(level.getBlockState(position.relative(facing.getOpposite())))
                && level.getBlockState(position.relative(facing)).canBeReplaced();
    }

    @Override
    public void setPlacedBy(Level level, BlockPos position, BlockState state,
                            net.minecraft.world.entity.LivingEntity placer,
                            net.minecraft.world.item.ItemStack stack) {
        super.setPlacedBy(level, position, state, placer, stack);
        if (!level.isClientSide() && !state.getValue(DUMMY)) {
            BlockPos dummyPos = position.relative(state.getValue(FACING));
            level.setBlock(dummyPos, state.setValue(DUMMY, true), 3);
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos position,
                            BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && !level.isClientSide()) {
            BlockPos master = state.getValue(DUMMY)
                    ? position.relative(state.getValue(FACING).getOpposite())
                    : position;
            BlockPos dummy = master.relative(state.getValue(FACING));
            if (!dummy.equals(position) && level.getBlockState(dummy).is(this)
                    && level.getBlockState(dummy).getValue(DUMMY)) {
                level.removeBlock(dummy, false);
            }
            if (state.getValue(DUMMY)) {
                BlockState masterState = level.getBlockState(master);
                if (masterState.is(this) && !masterState.getValue(DUMMY)) {
                    level.removeBlock(master, false);
                }
            }
        }
        super.onRemove(state, level, position, newState, movedByPiston);
    }
}
