package net.gegy1000.psf.server.block.module;

import net.gegy1000.psf.server.init.PSFBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/**
 * Base block for PSF modules. Directional modules connect outward from their
 * facing side; structural modules (such as struts and fuel tanks) connect on
 * every face.
 */
public class BlockModule extends BaseEntityBlock {
    public static final EnumProperty<Direction> FACING = BlockStateProperties.FACING;

    public BlockModule(BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.UP));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos position, BlockState state) {
        return new ModuleBlockEntity(position, state);
    }

    public boolean isDirectional() {
        return true;
    }

    public boolean isStructuralModule() {
        return false;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        if (!isDirectional()) {
            return defaultBlockState();
        }

        Direction clickedFace = context.getClickedFace();
        if (canAttach(context.getLevel(), context.getClickedPos(), clickedFace)) {
            return defaultBlockState().setValue(FACING, clickedFace);
        }

        // Match the legacy ItemBlockModule behaviour: if the clicked face is
        // not a valid attachment, find another supported face automatically.
        for (Direction direction : Direction.values()) {
            if (canAttach(context.getLevel(), context.getClickedPos(), direction)) {
                return defaultBlockState().setValue(FACING, direction);
            }
        }
        return null;
    }

    private boolean canAttach(LevelReader level, BlockPos position, Direction facing) {
        BlockPos supportPosition = position.relative(facing.getOpposite());
        BlockState support = level.getBlockState(supportPosition);
        if (isStructuralModule()) {
            return isStructuralSupport(support)
                    || support.isFaceSturdy(level, supportPosition, facing);
        }
        return isStructuralSupport(support);
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos position) {
        if (isStructuralModule()) {
            for (Direction direction : Direction.values()) {
                BlockPos supportPosition = position.relative(direction);
                BlockState support = level.getBlockState(supportPosition);
                if (isStructuralSupport(support)
                        || support.isFaceSturdy(level, supportPosition, direction.getOpposite())) {
                    return true;
                }
            }
            return false;
        }

        Direction facing = state.getValue(FACING);
        return isStructuralSupport(level.getBlockState(position.relative(facing.getOpposite())));
    }

    public static boolean isStructuralSupport(BlockState state) {
        if (state.is(PSFBlocks.CONTROLLER_SIMPLE.get()) || state.is(PSFBlocks.STRUT_CUBE.get())) {
            return true;
        }
        return state.getBlock() instanceof BlockModule module && module.isStructuralModule();
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }
}
