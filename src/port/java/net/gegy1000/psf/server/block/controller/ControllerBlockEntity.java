package net.gegy1000.psf.server.block.controller;

import net.gegy1000.psf.server.block.module.ModuleBlockEntity;
import net.gegy1000.psf.server.init.PSFBlockEntities;
import net.gegy1000.psf.server.spacecraft.SpacecraftStructureScanner;
import net.gegy1000.psf.server.spacecraft.SpacecraftFuelMass;
import net.gegy1000.psf.server.spacecraft.SpacecraftPower;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/**
 * Server-side owner for a connected spacecraft assembly.
 *
 * <p>Component positions are refreshed once per second. Solar production is
 * intentionally deferred until an assembly is an actual orbiting spacecraft;
 * a placed controller must not generate free energy in the world.</p>
 */
public final class ControllerBlockEntity extends BlockEntity {
    private static final long RESCAN_INTERVAL_TICKS = 20L;

    private List<BlockPos> connectedComponents = List.of();
    private CraftGraph craftGraph = CraftGraph.empty();
    private long nextStructureScan = Long.MIN_VALUE;

    public ControllerBlockEntity(BlockPos position, BlockState state) {
        super(PSFBlockEntities.CONTROLLER.get(), position, state);
    }

    public static void serverTick(Level level, BlockPos position, BlockState state,
                                  ControllerBlockEntity controller) {
        if (level.isClientSide()) {
            return;
        }

        long gameTime = level.getGameTime();
        if (gameTime >= controller.nextStructureScan) {
            controller.refreshStructure(level);
            controller.nextStructureScan = gameTime + RESCAN_INTERVAL_TICKS;
        }

    }

    /** Returns the current connected assembly's propellant mass contribution. */
    public SpacecraftFuelMass.Result fuelMass(Level level) {
        return SpacecraftFuelMass.calculate(level, connectedComponents);
    }

    /** Atomically consumes propellant from the currently connected tanks. */
    public boolean consumeFuel(Level level, int keroseneAmount, int oxygenAmount) {
        return SpacecraftFuelMass.consume(level, connectedComponents, keroseneAmount, oxygenAmount);
    }

    public List<BlockPos> connectedComponents() {
        return connectedComponents;
    }

    /** Returns the current assembly's potential solar output and battery capacity. */
    public SpacecraftPower.Result powerStats(Level level) {
        return SpacecraftPower.inspect(level, connectedComponents);
    }

    /** Returns the current face-to-face connectivity graph for this assembly. */
    public CraftGraph craftGraph() {
        return craftGraph;
    }

    private void refreshStructure(Level level) {
        releaseConnectedModules(level);

        SpacecraftStructureScanner.Result result =
                SpacecraftStructureScanner.scan(level, getBlockPos());
        if (!result.isValid()) {
            connectedComponents = List.of();
            craftGraph = CraftGraph.empty();
            return;
        }

        List<BlockPos> claimedComponents = new ArrayList<>();

        for (BlockPos componentPosition : result.positions()) {
            if (componentPosition.equals(getBlockPos())) {
                claimedComponents.add(componentPosition);
                continue;
            }

            BlockEntity component = level.getBlockEntity(componentPosition);
            if (component instanceof ModuleBlockEntity module
                    && module.claimController(getBlockPos())) {
                claimedComponents.add(componentPosition);
            }
        }

        craftGraph = CraftGraph.build(level, claimedComponents);
        connectedComponents = craftGraph.positions();
    }

    private void releaseConnectedModules(Level level) {
        BlockPos controllerPosition = getBlockPos();
        for (BlockPos componentPosition : connectedComponents) {
            if (componentPosition.equals(controllerPosition)
                    || !level.hasChunkAt(componentPosition)) {
                continue;
            }

            BlockEntity component = level.getBlockEntity(componentPosition);
            if (component instanceof ModuleBlockEntity module) {
                module.releaseController(controllerPosition);
            }
        }
        connectedComponents = List.of();
        craftGraph = CraftGraph.empty();
    }

    @Override
    public void setRemoved() {
        Level level = getLevel();
        if (level != null && !level.isClientSide()) {
            releaseConnectedModules(level);
        }
        super.setRemoved();
    }

}
