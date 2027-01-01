package net.gegy1000.psf.server.block.module;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Original PSF two-block space laser module.
 *
 * <p>The master stores the module block entity and owns a second, invisible
 * structural block in its facing direction. The OBJ model itself is two
 * blocks tall, so only the master renders. Both positions remain part of the
 * spacecraft snapshot and connectivity graph.</p>
 */
public final class BlockLaser extends BlockModule {
    public static final BooleanProperty DUMMY = BooleanProperty.create("dummy");
    private static final ThreadLocal<Boolean> REMOVING_PARTNER =
            ThreadLocal.withInitial(() -> false);

    public BlockLaser(BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(DUMMY, false));
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState master = super.getStateForPlacement(context);
        if (master == null) {
            return null;
        }
        BlockPos dummyPosition = context.getClickedPos().relative(master.getValue(FACING));
        if (!context.getLevel().getBlockState(dummyPosition).canBeReplaced()) {
            return null;
        }
        return master.setValue(DUMMY, false);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos position, BlockState state,
                            LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, position, state, placer, stack);
        if (level.isClientSide() || state.getValue(DUMMY)) {
            return;
        }

        Direction facing = state.getValue(FACING);
        BlockPos dummyPosition = position.relative(facing);
        BlockState existing = level.getBlockState(dummyPosition);
        if (!existing.canBeReplaced()) {
            level.setBlock(position, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            return;
        }

        BlockState dummy = defaultBlockState()
                .setValue(FACING, facing)
                .setValue(DUMMY, true);
        level.setBlock(dummyPosition, dummy, 3);
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos position) {
        Direction facing = state.getValue(FACING);
        if (state.getValue(DUMMY)) {
            BlockPos masterPosition = position.relative(facing.getOpposite());
            BlockState master = level.getBlockState(masterPosition);
            return master.is(this)
                    && !master.getValue(DUMMY)
                    && master.getValue(FACING) == facing;
        }

        BlockPos dummyPosition = position.relative(facing);
        return super.canSurvive(state, level, position)
                && level.getBlockState(dummyPosition).canBeReplaced();
    }

    @Override
    protected void createBlockStateDefinition(
            StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(DUMMY);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return state.getValue(DUMMY) ? RenderShape.INVISIBLE : RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level,
                                  BlockPos position, CollisionContext context) {
        return state.getValue(DUMMY) ? Shapes.empty()
                : super.getShape(state, level, position, context);
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level,
                                           BlockPos position, CollisionContext context) {
        return state.getValue(DUMMY) ? Shapes.empty()
                : super.getCollisionShape(state, level, position, context);
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level,
                                               BlockPos position, boolean movedByPiston) {
        super.affectNeighborsAfterRemoval(state, level, position, movedByPiston);
        if (REMOVING_PARTNER.get()) {
            return;
        }

        Direction facing = state.getValue(FACING);
        BlockPos partnerPosition = state.getValue(DUMMY)
                ? position.relative(facing.getOpposite())
                : position.relative(facing);
        if (!level.hasChunkAt(partnerPosition)) {
            return;
        }

        BlockState partner = level.getBlockState(partnerPosition);
        if (!partner.is(this)
                || partner.getValue(DUMMY) == state.getValue(DUMMY)
                || partner.getValue(FACING) != facing) {
            return;
        }

        REMOVING_PARTNER.set(true);
        try {
            level.setBlock(partnerPosition,
                    net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(),
                    Block.UPDATE_ALL);
        } finally {
            REMOVING_PARTNER.set(false);
        }
    }
}
