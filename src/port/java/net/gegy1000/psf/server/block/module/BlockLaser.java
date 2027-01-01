package net.gegy1000.psf.server.block.module;

import net.gegy1000.psf.server.init.PSFBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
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
            return isStructuralSupport(level.getBlockState(position.relative(facing.getOpposite())));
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
    public <T extends net.minecraft.world.level.block.entity.BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() ? null
                : createTickerHelper(type, PSFBlockEntities.MODULE.get(), BlockLaser::serverTick);
    }

    /**
     * The modern block API no longer exposes the legacy onRemove hook.
     * Validate the whole multiblock from its block entities instead, removing
     * orphaned pieces after any part is broken or replaced.
     */
    private static void serverTick(Level level, BlockPos position, BlockState state,
                                   ModuleBlockEntity blockEntity) {
        Direction facing = state.getValue(FACING);
        if (!state.getValue(DUMMY)) {
            for (int distance = 1; distance < HEIGHT; distance++) {
                BlockState dummy = level.getBlockState(position.relative(facing, distance));
                if (!dummy.is(PSFBlockEntities.MODULE.get().getBlock())
                        || !dummy.is(state.getBlock())
                        || !dummy.getValue(DUMMY)
                        || dummy.getValue(FACING) != facing) {
                    level.removeBlock(position, false);
                    return;
                }
            }
            return;
        }

        boolean hasMaster = false;
        for (int distance = 1; distance < HEIGHT; distance++) {
            BlockPos masterPos = position.relative(facing.getOpposite(), distance);
            BlockState master = level.getBlockState(masterPos);
            if (master.is(state.getBlock()) && !master.getValue(DUMMY)
                    && master.getValue(FACING) == facing
                    && position.equals(masterPos.relative(facing, distance))) {
                boolean complete = true;
                for (int part = 1; part < HEIGHT; part++) {
                    BlockState sibling = level.getBlockState(masterPos.relative(facing, part));
                    if (!sibling.is(state.getBlock()) || !sibling.getValue(DUMMY)
                            || sibling.getValue(FACING) != facing) {
                        complete = false;
                        break;
                    }
                }
                hasMaster = complete;
                break;
            }
        }
        if (!hasMaster) {
            level.removeBlock(position, false);
        }
    }
}
