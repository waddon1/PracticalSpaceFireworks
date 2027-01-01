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
 * Original three-block orbital laser module. The master occupies the
 * attachment position and two dummy blocks extend outward along FACING.
 */
public final class BlockLaser extends BlockModule {
    public static final BooleanProperty DUMMY = BooleanProperty.create("dummy");
    public static final int HEIGHT = 3;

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
        if (!isStructuralSupport(context.getLevel().getBlockState(supportPos))) {
            boolean found = false;
            for (Direction candidate : Direction.values()) {
                BlockPos candidateSupport = master.relative(candidate.getOpposite());
                if (isStructuralSupport(context.getLevel().getBlockState(candidateSupport))) {
                    facing = candidate;
                    supportPos = candidateSupport;
                    found = true;
                    break;
                }
            }
            if (!found) return null;
        }

        for (int distance = 1; distance < HEIGHT; distance++) {
            if (!context.getLevel().getBlockState(master.relative(facing, distance)).canBeReplaced()) {
                return null;
            }
        }
        return defaultBlockState().setValue(FACING, facing).setValue(DUMMY, false);
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos position) {
        Direction facing = state.getValue(FACING);
        if (!state.getValue(DUMMY)) {
            if (!isStructuralSupport(level.getBlockState(position.relative(facing.getOpposite())))) {
                return false;
            }
            for (int distance = 1; distance < HEIGHT; distance++) {
                if (!level.getBlockState(position.relative(facing, distance)).canBeReplaced()) {
                    BlockState dummy = level.getBlockState(position.relative(facing, distance));
                    if (!dummy.is(this) || !dummy.getValue(DUMMY)
                            || dummy.getValue(FACING) != facing) return false;
                }
            }
            return true;
        }

        for (int distance = 1; distance < HEIGHT; distance++) {
            BlockPos masterPos = position.relative(facing.getOpposite(), distance);
            BlockState master = level.getBlockState(masterPos);
            if (master.is(this) && !master.getValue(DUMMY)
                    && master.getValue(FACING) == facing
                    && position.equals(masterPos.relative(facing, distance))) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos position, BlockState state,
                            net.minecraft.world.entity.LivingEntity placer,
                            net.minecraft.world.item.ItemStack stack) {
        super.setPlacedBy(level, position, state, placer, stack);
        if (!level.isClientSide() && !state.getValue(DUMMY)) {
            for (int distance = 1; distance < HEIGHT; distance++) {
                level.setBlock(position.relative(state.getValue(FACING), distance),
                        state.setValue(DUMMY, true), 3);
            }
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos position,
                            BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && !level.isClientSide()) {
            Direction facing = state.getValue(FACING);
            BlockPos master = position;
            if (state.getValue(DUMMY)) {
                master = null;
                for (int distance = 1; distance < HEIGHT; distance++) {
                    BlockPos candidate = position.relative(facing.getOpposite(), distance);
                    BlockState candidateState = level.getBlockState(candidate);
                    if (candidateState.is(this) && !candidateState.getValue(DUMMY)
                            && candidateState.getValue(FACING) == facing
                            && position.equals(candidate.relative(facing, distance))) {
                        master = candidate;
                        break;
                    }
                }
            }
            if (master != null) {
                for (int distance = 1; distance < HEIGHT; distance++) {
                    BlockPos dummy = master.relative(facing, distance);
                    if (!dummy.equals(position)) {
                        BlockState dummyState = level.getBlockState(dummy);
                        if (dummyState.is(this) && dummyState.getValue(DUMMY)
                                && dummyState.getValue(FACING) == facing) {
                            level.removeBlock(dummy, false);
                        }
                    }
                }
                if (!master.equals(position)) {
                    BlockState masterState = level.getBlockState(master);
                    if (masterState.is(this) && !masterState.getValue(DUMMY)) {
                        level.removeBlock(master, false);
                    }
                }
            }
        }
        super.onRemove(state, level, position, newState, movedByPiston);
    }
}
