package net.gegy1000.psf.server.block.module;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Non-directional structural fuel tank. Its multipart state mirrors the
 * original mod: vertical part selection plus cardinal and diagonal top rims.
 */
public class BlockFuelTank extends BlockModule {
    public enum Part implements StringRepresentable {
        BOTTOM, TOP, NONE, BOTH;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);
    private static final Map<String, BooleanProperty> BORDERS = new LinkedHashMap<>();

    static {
        for (String name : new String[]{"south", "south_west", "west", "north_west",
                "north", "north_east", "east", "south_east"}) {
            BORDERS.put(name, BooleanProperty.create(name));
        }
    }

    public BlockFuelTank(BlockBehaviour.Properties properties) {
        super(properties, true);
        BlockState state = defaultBlockState().setValue(PART, Part.BOTH);
        for (BooleanProperty property : BORDERS.values()) {
            state = state.setValue(property, true);
        }
        registerDefaultState(state);
    }

    public static boolean isFuelTank(BlockState state) {
        return state.getBlock() instanceof BlockFuelTank;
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
        return updateTankState(defaultBlockState(), context.getLevel(), context.getClickedPos());
    }

    @Override
    public void setPlacedBy(Level level, BlockPos position, BlockState state,
                            LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, position, state, placer, stack);
        if (!level.isClientSide() && placer instanceof Player player && player.isCreative()) {
            BlockEntity blockEntity = level.getBlockEntity(position);
            if (blockEntity instanceof ModuleBlockEntity module) {
                module.fillFuelTank();
            }
        }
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
        return updateTankState(state, level, position);
    }

    private BlockState updateTankState(BlockState state, LevelReader level, BlockPos position) {
        boolean above = isFuelTank(level.getBlockState(position.above()));
        boolean below = isFuelTank(level.getBlockState(position.below()));
        Part part = above ? (below ? Part.NONE : Part.BOTTOM) : (below ? Part.TOP : Part.BOTH);
        state = state.setValue(PART, part);

        // The original tank only displays the eight rim segments on its top
        // face. Diagonal segments are suppressed when either adjacent
        // cardinal segment is already exposed.
        if (part == Part.TOP || part == Part.BOTH) {
            boolean south = !isFuelTank(level.getBlockState(position.south()));
            boolean west = !isFuelTank(level.getBlockState(position.west()));
            boolean north = !isFuelTank(level.getBlockState(position.north()));
            boolean east = !isFuelTank(level.getBlockState(position.east()));
            state = state.setValue(BORDERS.get("south"), south)
                    .setValue(BORDERS.get("west"), west)
                    .setValue(BORDERS.get("north"), north)
                    .setValue(BORDERS.get("east"), east)
                    .setValue(BORDERS.get("south_west"),
                            south || west || !isFuelTank(level.getBlockState(position.south().west())))
                    .setValue(BORDERS.get("north_west"),
                            north || west || !isFuelTank(level.getBlockState(position.north().west())))
                    .setValue(BORDERS.get("north_east"),
                            north || east || !isFuelTank(level.getBlockState(position.north().east())))
                    .setValue(BORDERS.get("south_east"),
                            south || east || !isFuelTank(level.getBlockState(position.south().east())));
        }
        return state;
    }
}
