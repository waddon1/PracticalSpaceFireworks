package net.gegy1000.psf.server.block.module;

import net.gegy1000.psf.server.init.PSFSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/**
 * Structural payload release interface. It secures when a structural
 * spacecraft component is directly mounted above it.
 */
public final class BlockPayloadSeparator extends BlockModule {
    public static final BooleanProperty SECURE = BooleanProperty.create("secure");

    public BlockPayloadSeparator(BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(SECURE, false));
    }

    @Override
    public boolean isDirectional() {
        return false;
    }

    @Override
    public boolean isStructuralModule() {
        return true;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        if (context.getClickedFace() != Direction.UP) {
            return null;
        }
        BlockPos position = context.getClickedPos();
        BlockState above = context.getLevel().getBlockState(position.above());
        return defaultBlockState().setValue(SECURE, BlockModule.isStructuralSupport(above));
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos position) {
        BlockPos supportPosition = position.below();
        BlockState support = level.getBlockState(supportPosition);
        return BlockModule.isStructuralSupport(support)
                || support.isFaceSturdy(level, supportPosition, Direction.UP);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(SECURE);
    }

    @Override
    protected BlockState updateShape(
            BlockState state,
            LevelReader level,
            ScheduledTickAccess ticks,
            BlockPos position,
            Direction direction,
            BlockPos neighbourPosition,
            BlockState neighbourState,
            RandomSource random
    ) {
        if (direction != Direction.UP) {
            return state;
        }

        boolean secure = BlockModule.isStructuralSupport(neighbourState);
        if (secure == state.getValue(SECURE)) {
            return state;
        }

        if (level instanceof Level actualLevel && !actualLevel.isClientSide()) {
            var sound = secure
                    ? PSFSounds.PAYLOAD_SEPARATOR_CONNECT.get()
                    : PSFSounds.PAYLOAD_SEPARATOR_DISCONNECT.get();
            actualLevel.playSound(null, position, sound, SoundSource.BLOCKS, 0.5F,
                    random.nextFloat() * 0.25F + 0.6F);
        }
        return state.setValue(SECURE, secure);
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos position,
                        BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, position, oldState, movedByPiston);
        if (!level.isClientSide() && !oldState.is(this) && state.getValue(SECURE)) {
            level.playSound(null, position, PSFSounds.PAYLOAD_SEPARATOR_CONNECT.get(),
                    SoundSource.BLOCKS, 0.5F, RandomSource.create().nextFloat() * 0.25F + 0.6F);
        }
    }
}
