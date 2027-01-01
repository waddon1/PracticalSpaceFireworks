package net.gegy1000.psf.server.block.structure;

import net.gegy1000.psf.server.block.module.BlockModule;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.util.StringRepresentable;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

/**
 * Orientable structural strut. Its collision geometry follows the original
 * 1.12 diagonal brace for all twelve supported orientations.
 */
public final class BlockStrutSlope extends BlockModule {
    public static final EnumProperty<Orientation> ORIENTATION =
            EnumProperty.create("orientation", Orientation.class);

    private static final Map<Orientation, VoxelShape> OUTLINE_SHAPES = new EnumMap<>(Orientation.class);
    private static final Map<Orientation, VoxelShape> COLLISION_SHAPES = new EnumMap<>(Orientation.class);

    static {
        for (Orientation orientation : Orientation.values()) {
            VoxelShape full = Shapes.empty();
            VoxelShape inset = Shapes.empty();
            for (int i = 0; i < 64; i++) {
                double min = i / 64.0D;
                double max = (i + 1) / 64.0D;
                AABB fullBox = rotateBox(orientation,
                        new AABB(min, 0.0D, min, max, 1.0D, 1.0D));
                full = Shapes.or(full, Shapes.create(fullBox));

                if (i >= 4 && i <= 59) {
                    AABB box = rotateBox(orientation,
                            new AABB(min, 1.0D / 16.0D, min, max, 15.0D / 16.0D, 15.0D / 16.0D));
                    double minY = orientation.secondary != Direction.UP ? 0.0D : box.minY;
                    double maxY = orientation.secondary != Direction.DOWN ? 1.0D : box.maxY;
                    inset = Shapes.or(inset, Shapes.create(
                            new AABB(box.minX, minY, box.minZ, box.maxX, maxY, box.maxZ)));
                }
            }
            OUTLINE_SHAPES.put(orientation, full);
            COLLISION_SHAPES.put(orientation, inset);
        }
    }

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

        boolean chooseClockwise = side.getAxis() == Direction.Axis.Z
                ? (side.getAxisDirection() == Direction.AxisDirection.NEGATIVE
                    ? offset < 0.5D : offset >= 0.5D)
                : (side.getAxisDirection() == Direction.AxisDirection.NEGATIVE
                    ? offset >= 0.5D : offset < 0.5D);
        Direction secondary = chooseClockwise ? side.getClockWise() : side.getCounterClockWise();

        return defaultBlockState().setValue(
                ORIENTATION, Orientation.from(side.getOpposite(), secondary.getOpposite()));
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos position) {
        return super.canSurvive(state, level, position);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos position,
                               CollisionContext context) {
        return OUTLINE_SHAPES.get(state.getValue(ORIENTATION));
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos position,
                                        CollisionContext context) {
        return COLLISION_SHAPES.get(state.getValue(ORIENTATION));
    }

    /**
     * The original strut is climbable and cushions falls. Preserve its movement
     * behaviour for living entities while leaving creative flight unaffected.
     */
    @Override
    protected void entityInside(BlockState state, Level level, BlockPos position, Entity entity,
                                InsideBlockEffectApplier effectApplier, boolean isPrecise) {
        if (level.isClientSide() || !(entity instanceof LivingEntity living)) {
            return;
        }
        if (living instanceof Player player && player.getAbilities().flying) {
            return;
        }

        Vec3 motion = living.getDeltaMovement();
        double x = Math.max(-0.15D, Math.min(0.15D, motion.x));
        double y = Math.max(motion.y, -0.15D);
        double z = Math.max(-0.15D, Math.min(0.15D, motion.z));
        if (living.horizontalCollision) {
            y = 0.2D;
        }
        if (living.isShiftKeyDown()) {
            y = Math.max(y, 0.08D);
        }
        living.setDeltaMovement(x, y, z);
        living.resetFallDistance();
    }

    private static AABB rotateBox(Orientation orientation, AABB box) {
        if (orientation.secondary.getAxis().isVertical()) {
            box = rotateToDirection(box, orientation.secondary.getOpposite());
        }
        Direction facing = orientation.rotate(orientation.secondary == Direction.UP
                ? Direction.SOUTH : Direction.NORTH);
        return rotateToDirection(box, facing);
    }

    /**
     * Exact axis permutation used by the legacy AxisDirectionalBB helper.
     */
    private static AABB rotateToDirection(AABB box, Direction direction) {
        double minX = box.minX, minY = box.minY, minZ = box.minZ;
        double maxX = box.maxX, maxY = box.maxY, maxZ = box.maxZ;
        return switch (direction) {
            case DOWN -> new AABB(1.0D - maxX, minZ, 1.0D - maxY,
                    1.0D - minX, maxZ, 1.0D - minY);
            case UP -> new AABB(minX, 1.0D - maxZ, minY,
                    maxX, 1.0D - minZ, maxY);
            case SOUTH -> new AABB(1.0D - maxX, minY, 1.0D - maxZ,
                    1.0D - minX, maxY, 1.0D - minZ);
            case WEST -> new AABB(minZ, minY, 1.0D - maxX,
                    maxZ, maxY, 1.0D - minX);
            case EAST -> new AABB(1.0D - maxZ, minY, minX,
                    1.0D - minZ, maxY, maxX);
            default -> box;
        };
    }

    @Override
    protected void createBlockStateDefinition(
            StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> builder) {
        builder.add(FACING, ORIENTATION);
    }

    public enum Orientation implements StringRepresentable {
        NORTH_DOWN(Direction.NORTH, Direction.DOWN, 1),
        NORTH_UP(Direction.NORTH, Direction.UP, 1),
        NORTH_WEST(Direction.NORTH, Direction.WEST, 1),
        NORTH_EAST(Direction.NORTH, Direction.EAST, 2),
        SOUTH_DOWN(Direction.SOUTH, Direction.DOWN, 3),
        SOUTH_UP(Direction.SOUTH, Direction.UP, 3),
        SOUTH_WEST(Direction.SOUTH, Direction.WEST, 0),
        SOUTH_EAST(Direction.SOUTH, Direction.EAST, 3),
        WEST_DOWN(Direction.WEST, Direction.DOWN, 0),
        WEST_UP(Direction.WEST, Direction.UP, 0),
        EAST_DOWN(Direction.EAST, Direction.DOWN, 2),
        EAST_UP(Direction.EAST, Direction.UP, 2);

        private final Direction primary;
        private final Direction secondary;
        private final int clockwiseQuarterTurns;

        Orientation(Direction primary, Direction secondary, int clockwiseQuarterTurns) {
            this.primary = primary;
            this.secondary = secondary;
            this.clockwiseQuarterTurns = clockwiseQuarterTurns;
        }

        public Direction primary() {
            return primary;
        }

        public Direction secondary() {
            return secondary;
        }

        public Direction rotate(Direction direction) {
            Direction result = direction;
            for (int i = 0; i < clockwiseQuarterTurns; i++) {
                result = result.getClockWise();
            }
            return result;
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
