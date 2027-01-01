package net.gegy1000.psf.server.block.module;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;

import java.util.EnumMap;
import java.util.Map;

/**
 * Non-directional structural fuel tank. The part and border properties retain
 * the original tank's multipart blockstate contract.
 */
public final class BlockFuelTank extends BlockModule {
    public enum Part {
        BOTTOM, TOP, NONE, BOTH;

        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);
    private static final Map<String, BooleanProperty> BORDERS;

    static {
        Map<String, BooleanProperty> properties = new java.util.LinkedHashMap<>();
        for (String name : new String[]{"south", "south_west", "west", "north_west",
                "north", "north_east", "east", "south_east"}) {
            properties.put(name, BooleanProperty.create(name));
        }
        BORDERS = Map.copyOf(properties);
    }

    public BlockFuelTank(BlockBehaviour.Properties properties) {
        super(properties, true);
        BlockState state = defaultBlockState().setValue(PART, Part.BOTH);
        for (BooleanProperty property : BORDERS.values()) {
            state = state.setValue(property, true);
        }
        registerDefaultState(state);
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
        return defaultBlockState();
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(PART);
        for (BooleanProperty property : BORDERS.values()) {
            builder.add(property);
        }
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
        if (direction.getAxis() == Direction.Axis.Y) {
            boolean matchingAbove = level.getBlockState(position.above()).is(this);
            boolean matchingBelow = level.getBlockState(position.below()).is(this);
            Part part = matchingAbove
                    ? (matchingBelow ? Part.NONE : Part.BOTTOM)
                    : (matchingBelow ? Part.TOP : Part.BOTH);
            state = state.setValue(PART, part);
        }

        if (direction.getAxis().isHorizontal()) {
            String name = direction.getName();
            BooleanProperty property = BORDERS.get(name);
            if (property != null) {
                state = state.setValue(property, !neighbourState.is(this));
            }
        }
        return state;
    }
}
