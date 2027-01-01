package net.gegy1000.psf.server.spacecraft;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.gegy1000.psf.server.init.PSFBlocks;
import net.gegy1000.psf.server.block.module.BlockModule;
import net.gegy1000.psf.server.block.module.BlockLaser;
import net.gegy1000.psf.server.block.module.ModuleBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Queue;
import java.util.Set;

/**
 * Finds a bounded, face-connected spacecraft structure.
 *
 * <p>Only blocks registered by this mod are considered spacecraft components.
 * This prevents nearby terrain and unrelated machinery from being absorbed.
 * The scan is deliberately server-side and returns positions only; block
 * entities and block states are copied by the later snapshot stage.</p>
 */
public final class SpacecraftStructureScanner {
    public static final int MAX_DISTANCE = 32;
    public static final int MAX_BLOCKS = 4096;

    private SpacecraftStructureScanner() {}

    public static Result scan(Level level, BlockPos controllerPosition) {
        if (level.isClientSide()) {
            throw new IllegalArgumentException("Spacecraft structures must be scanned on the logical server");
        }

        BlockState rootState = level.getBlockState(controllerPosition);
        if (!isComponent(rootState)) {
            return Result.empty();
        }

        Set<BlockPos> visited = new HashSet<>();
        Queue<Node> pending = new ArrayDeque<>();
        List<BlockPos> positions = new ArrayList<>();

        BlockPos root = controllerPosition.immutable();
        visited.add(root);
        pending.add(new Node(root, 0));

        int minX = root.getX();
        int minY = root.getY();
        int minZ = root.getZ();
        int maxX = minX;
        int maxY = minY;
        int maxZ = minZ;

        boolean incomplete = false;
        boolean limitReached = false;
        while (!pending.isEmpty() && positions.size() < MAX_BLOCKS) {
            Node node = pending.remove();
            positions.add(node.position());

            minX = Math.min(minX, node.position().getX());
            minY = Math.min(minY, node.position().getY());
            minZ = Math.min(minZ, node.position().getZ());
            maxX = Math.max(maxX, node.position().getX());
            maxY = Math.max(maxY, node.position().getY());
            maxZ = Math.max(maxZ, node.position().getZ());

            BlockState currentState = level.getBlockState(node.position());

            if (node.distance() >= MAX_DISTANCE) {
                for (Direction direction : Direction.values()) {
                    if (!canConnect(currentState, direction)) {
                        continue;
                    }
                    BlockPos adjacent = node.position().relative(direction);
                    if (!level.hasChunkAt(adjacent)) {
                        incomplete = true;
                    } else {
                        BlockState adjacentState = level.getBlockState(adjacent);
                        if (isComponent(adjacentState)
                                && canConnect(currentState, adjacentState, direction)
                                && !adjacentState.is(PSFBlocks.CONTROLLER_SIMPLE.get())
                                && !isOwnedByAnotherController(level, adjacent, controllerPosition)
                                && !visited.contains(adjacent)) {
                            limitReached = true;
                        }
                    }
                }
                continue;
            }

            for (Direction direction : Direction.values()) {
                if (!canConnect(currentState, direction)) {
                    continue;
                }

                BlockPos adjacent = node.position().relative(direction);
                if (visited.contains(adjacent)) {
                    continue;
                }
                if (!level.hasChunkAt(adjacent)) {
                    incomplete = true;
                    continue;
                }
                BlockState adjacentState = level.getBlockState(adjacent);
                if (!isComponent(adjacentState)
                        || !canConnect(currentState, adjacentState, direction)
                        || adjacentState.is(PSFBlocks.CONTROLLER_SIMPLE.get())
                        || isOwnedByAnotherController(level, adjacent, controllerPosition)) {
                    continue;
                }
                if (visited.size() >= MAX_BLOCKS) {
                    limitReached = true;
                    continue;
                }

                visited.add(adjacent);
                pending.add(new Node(adjacent, node.distance() + 1));
            }
        }

        positions.sort((a, b) -> {
            int y = Integer.compare(a.getY(), b.getY());
            if (y != 0) return y;
            int z = Integer.compare(a.getZ(), b.getZ());
            return z != 0 ? z : Integer.compare(a.getX(), b.getX());
        });

        return new Result(positions, new BlockPos(minX, minY, minZ), new BlockPos(maxX, maxY, maxZ),
                incomplete || limitReached || !pending.isEmpty());
    }

    private static boolean isOwnedByAnotherController(Level level, BlockPos position,
                                                        BlockPos controllerPosition) {
        BlockEntity blockEntity = level.getBlockEntity(position);
        return blockEntity instanceof ModuleBlockEntity module
                && module.isOwnedByOtherController(controllerPosition);
    }

    /**
     * Returns whether a component exposes a connection on the face pointing
     * toward {@code direction}. A directional module's FACING property points
     * away from its support, so its valid connection face is the opposite face.
     */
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
            if (adjacent.getValue(BlockLaser.DUMMY)) {
                return false;
            }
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

    private static boolean isComponent(BlockState state) {
        // Do not absorb every block from this mod namespace (for example,
        // decorative or future utility blocks). Only explicitly approved
        // spacecraft structure blocks participate in the assembly scan.
        return state.is(PSFBlocks.CONTROLLER_SIMPLE.get())
                || state.is(PSFBlocks.STRUT_CUBE.get())
                || state.is(PSFBlocks.FUEL_TANK.get())
                || state.is(PSFBlocks.FUEL_VALVE.get())
                || state.is(PSFBlocks.THRUSTER_SIMPLE.get())
                || state.is(PSFBlocks.BATTERY_SIMPLE.get())
                || state.is(PSFBlocks.SOLAR_PANEL_SMALL.get())
                || state.is(PSFBlocks.SOLAR_PANEL_LARGE.get())
                || state.is(PSFBlocks.LASER.get());
    }

    private record Node(BlockPos position, int distance) {}

    public record Result(List<BlockPos> positions, BlockPos minimum, BlockPos maximum,
                        boolean truncated) {
        public Result {
            positions = Collections.unmodifiableList(new ArrayList<>(positions));
        }

        public static Result empty() {
            return new Result(List.of(), BlockPos.ZERO, BlockPos.ZERO, false);
        }

        public boolean isValid() {
            return !positions.isEmpty() && !truncated;
        }

        public int size() {
            return positions.size();
        }
    }
}
