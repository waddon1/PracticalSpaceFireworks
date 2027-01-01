package net.gegy1000.psf.server.block.controller;

import net.gegy1000.psf.server.block.module.BlockModule;
import net.gegy1000.psf.server.block.module.BlockLaser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Immutable face-connected graph for one controller-owned spacecraft assembly.
 *
 * <p>The structure scanner decides which components belong to an assembly.
 * This graph records the actual face-to-face links between those components,
 * respecting directional module attachment faces on both ends of every edge.
 * It is intentionally rebuilt from the world rather than persisted.</p>
 */
public final class CraftGraph {
    private static final CraftGraph EMPTY = new CraftGraph(Map.of());

    private final Map<BlockPos, List<BlockPos>> adjacency;
    private final List<BlockPos> positions;
    private final int connectionCount;

    private CraftGraph(Map<BlockPos, List<BlockPos>> adjacency) {
        Map<BlockPos, List<BlockPos>> immutable = new LinkedHashMap<>();
        int edges = 0;
        for (Map.Entry<BlockPos, List<BlockPos>> entry : adjacency.entrySet()) {
            BlockPos position = entry.getKey().immutable();
            List<BlockPos> neighbors = entry.getValue().stream()
                    .map(BlockPos::immutable)
                    .toList();
            immutable.put(position, neighbors);
            edges += neighbors.size();
        }
        this.adjacency = Collections.unmodifiableMap(immutable);
        this.positions = List.copyOf(immutable.keySet());
        this.connectionCount = edges / 2;
    }

    public static CraftGraph empty() {
        return EMPTY;
    }

    /**
     * Builds an undirected graph from the already validated and controller-
     * claimed positions. A connection exists only when both blocks expose
     * compatible faces toward one another.
     */
    public static CraftGraph build(Level level, List<BlockPos> componentPositions) {
        if (level.isClientSide()) {
            throw new IllegalArgumentException("Craft graphs must be built on the logical server");
        }
        if (componentPositions.isEmpty()) {
            return EMPTY;
        }

        Set<BlockPos> members = new LinkedHashSet<>();
        for (BlockPos position : componentPositions) {
            members.add(position.immutable());
        }

        Map<BlockPos, List<BlockPos>> adjacency = new LinkedHashMap<>();
        for (BlockPos position : members) {
            adjacency.put(position, new ArrayList<>());
        }

        for (BlockPos position : members) {
            if (!level.hasChunkAt(position)) {
                throw new IllegalStateException("Craft graph component is in an unloaded chunk: " + position);
            }
            BlockState state = level.getBlockState(position);
            for (Direction direction : Direction.values()) {
                BlockPos neighborPosition = position.relative(direction);
                if (!members.contains(neighborPosition) || position.compareTo(neighborPosition) >= 0) {
                    continue;
                }
                if (!level.hasChunkAt(neighborPosition)) {
                    throw new IllegalStateException("Craft graph neighbor is in an unloaded chunk: " + neighborPosition);
                }

                BlockState neighborState = level.getBlockState(neighborPosition);
                if (!canConnect(state, neighborState, direction)) {
                    continue;
                }

                adjacency.get(position).add(neighborPosition.immutable());
                adjacency.get(neighborPosition).add(position.immutable());
            }
        }

        return new CraftGraph(adjacency);
    }

    private static boolean canConnect(BlockState state, BlockState adjacent, Direction direction) {
        if (state.getBlock() instanceof BlockLaser) {
            Direction facing = state.getValue(BlockModule.FACING);
            boolean dummy = state.getValue(BlockLaser.DUMMY);
            if (dummy) {
                return direction == facing.getOpposite()
                        && adjacent.getBlock() instanceof BlockLaser
                        && !adjacent.getValue(BlockLaser.DUMMY)
                        && adjacent.getValue(BlockModule.FACING) == facing;
            }
            if (direction == facing) {
                return adjacent.getBlock() instanceof BlockLaser
                        && adjacent.getValue(BlockLaser.DUMMY)
                        && adjacent.getValue(BlockModule.FACING) == facing;
            }
            return direction == facing.getOpposite()
                    && exposesGenericConnection(adjacent, direction.getOpposite());
        }

        if (adjacent.getBlock() instanceof BlockLaser) {
            if (adjacent.getValue(BlockLaser.DUMMY)) return false;
            return direction == adjacent.getValue(BlockModule.FACING)
                    && exposesGenericConnection(state, direction);
        }

        return exposesGenericConnection(state, direction)
                && exposesGenericConnection(adjacent, direction.getOpposite());
    }

    private static boolean exposesGenericConnection(BlockState state, Direction direction) {
        return !(state.getBlock() instanceof BlockModule module)
                || !module.isDirectional()
                || state.getValue(BlockModule.FACING) == direction.getOpposite();
    }

    public List<BlockPos> positions() {
        return positions;
    }

    public List<BlockPos> neighbors(BlockPos position) {
        return adjacency.getOrDefault(position, List.of());
    }

    public boolean contains(BlockPos position) {
        return adjacency.containsKey(position);
    }

    public int connectionCount() {
        return connectionCount;
    }

    public boolean isEmpty() {
        return adjacency.isEmpty();
    }

    public int size() {
        return positions.size();
    }

    public Map<BlockPos, List<BlockPos>> adjacency() {
        return adjacency;
    }
}
