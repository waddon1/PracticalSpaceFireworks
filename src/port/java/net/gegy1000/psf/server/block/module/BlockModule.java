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
    private final boolean allowUpwardMounting;

    public static final EnumProperty<Direction> FACING = BlockStateProperties.FACING;

    public BlockModule(BlockBehaviour.Properties properties, boolean allowUpwardMounting) {
        super(properties);
        this.allowUpwardMounting = allowUpwardMounting;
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
        return isDirectional()
                ? defaultBlockState().setValue(FACING, context.getClickedFace())
                : defaultBlockState();
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos position) {
        if (isStructuralModule()) {
            for (Direction direction : Direction.values()) {
                if (isStructuralSupport(level.getBlockState(position.relative(direction)))) {
                    return true;
                }
            }
            return false;
        }

        Direction facing = state.getValue(FACING);
        if (facing == Direction.UP && !allowUpwardMounting) {
            return false;
        }

        BlockPos supportPosition = position.relative(facing.getOpposite());
        return isStructuralSupport(level.getBlockState(supportPosition));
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
