package net.gegy1000.psf.server.block.structure;

import net.gegy1000.psf.server.block.module.BlockModule;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.util.StringRepresentable;

import java.util.Locale;

/**
 * Orientable structural strut. Its orientation is defined by the two faces
 * joined by the diagonal brace, matching the original twelve orientations.
 */
public final class BlockStrutSlope extends BlockModule {
    public static final EnumProperty<Orientation> ORIENTATION =
            EnumProperty.create("orientation", Orientation.class);

    public BlockStrutSlope(net.minecraft.world.level.block.state.BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(ORIENTATION, Orientation.SOUTH_WEST));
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
        Direction side = context.getClickedFace();
        if (side.getAxis().isVertical()) {
            return defaultBlockState().setValue(
                    ORIENTATION, Orientation.from(context.getHorizontalDirection(), side.getOpposite()));
        }

        double offset = side.getAxis() == Direction.Axis.X
                ? context.getClickLocation().z - context.getClickedPos().getZ()
                : context.getClickLocation().x - context.getClickedPos().getX();

        Direction secondary;
        boolean chooseClockwise = side.getAxis() == Direction.Axis.Z
                ? (side.getAxisDirection() == Direction.AxisDirection.NEGATIVE
                    ? offset < 0.5 : offset >= 0.5)
                : (side.getAxisDirection() == Direction.AxisDirection.NEGATIVE
                    ? offset >= 0.5 : offset < 0.5);
        secondary = chooseClockwise ? side.getClockWise() : side.getCounterClockWise();

        return defaultBlockState().setValue(
                ORIENTATION, Orientation.from(side.getOpposite(), secondary.getOpposite()));
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos position) {
        // A structural strut is allowed to be supported by any adjacent
        // structural component or sturdy block face.
        return super.canSurvive(state, level, position);
    }

    @Override
    protected void createBlockStateDefinition(
            StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> builder) {
        builder.add(FACING, ORIENTATION);
    }

    public enum Orientation implements StringRepresentable {
        NORTH_DOWN(Direction.NORTH, Direction.DOWN),
        NORTH_UP(Direction.NORTH, Direction.UP),
        NORTH_WEST(Direction.NORTH, Direction.WEST),
        NORTH_EAST(Direction.NORTH, Direction.EAST),
        SOUTH_DOWN(Direction.SOUTH, Direction.DOWN),
        SOUTH_UP(Direction.SOUTH, Direction.UP),
        SOUTH_WEST(Direction.SOUTH, Direction.WEST),
        SOUTH_EAST(Direction.SOUTH, Direction.EAST),
        WEST_DOWN(Direction.WEST, Direction.DOWN),
        WEST_UP(Direction.WEST, Direction.UP),
        EAST_DOWN(Direction.EAST, Direction.DOWN),
        EAST_UP(Direction.EAST, Direction.UP);

        private final Direction primary;
        private final Direction secondary;

        Orientation(Direction primary, Direction secondary) {
            this.primary = primary;
            this.secondary = secondary;
        }

        public Direction primary() {
            return primary;
        }

        public Direction secondary() {
            return secondary;
        }

        public static Orientation from(Direction first, Direction second) {
            for (Orientation orientation : values()) {
                if ((orientation.primary == first && orientation.secondary == second)
                        || (orientation.primary == second && orientation.secondary == first)) {
                    return orientation;
                }
            }
            throw new IllegalArgumentException("Unsupported strut orientation: " + first + ", " + second);
        }

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }
}
