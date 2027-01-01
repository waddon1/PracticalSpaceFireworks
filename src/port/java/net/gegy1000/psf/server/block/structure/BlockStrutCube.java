package net.gegy1000.psf.server.block.structure;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.gegy1000.psf.server.init.PSFBlockEntities;
import net.gegy1000.psf.server.block.module.ModuleBlockEntity;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * Fixed structural strut. Each face property controls whether the connected
 * side overlay is rendered, matching the original PSF multipart blockstate.
 */
public final class BlockStrutCube extends BaseEntityBlock {
    private static final Map<Direction, BooleanProperty> SIDE_PROPERTIES;

    static {
        EnumMap<Direction, BooleanProperty> properties = new EnumMap<>(Direction.class);
        for (Direction direction : Direction.values()) {
            properties.put(direction, BooleanProperty.create(direction.getName()));
        }
        SIDE_PROPERTIES = Collections.unmodifiableMap(properties);
    }

    public BlockStrutCube(BlockBehaviour.Properties properties) {
        super(properties);

        BlockState defaultState = stateDefinition.any();
        for (BooleanProperty property : SIDE_PROPERTIES.values()) {
            defaultState = defaultState.setValue(property, true);
        }
        registerDefaultState(defaultState);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos position, BlockState state) {
        return new ModuleBlockEntity(position, state);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> builder) {
        for (BooleanProperty property : SIDE_PROPERTIES.values()) {
            builder.add(property);
        }
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = defaultBlockState();
        BlockPos position = context.getClickedPos();
        for (Direction direction : Direction.values()) {
            boolean exposed = !context.getLevel()
                    .getBlockState(position.relative(direction))
                    .is(this);
            state = state.setValue(SIDE_PROPERTIES.get(direction), exposed);
        }
        return state;
    }

    @Override
    protected BlockState updateShape(
            BlockState state,
            LevelReader level,
            ScheduledTickAccess ticks,
            BlockPos position,
            Direction directionToNeighbour,
            BlockPos neighbourPosition,
            BlockState neighbourState,
            RandomSource random
    ) {
        return state.setValue(SIDE_PROPERTIES.get(directionToNeighbour), !neighbourState.is(this));
    }
}
