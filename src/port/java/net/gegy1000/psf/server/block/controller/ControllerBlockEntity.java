package net.gegy1000.psf.server.block.controller;

import net.gegy1000.psf.server.block.module.ModuleBlockEntity;
import net.gegy1000.psf.server.init.PSFBlockEntities;
import net.gegy1000.psf.server.spacecraft.SpacecraftStructureScanner;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.ArrayList;
import java.util.List;

/**
 * Server-side owner for a connected spacecraft assembly.
 *
 * <p>Component positions are refreshed once per second. Solar modules then
 * transfer their generated energy into batteries in that cached assembly,
 * once per game tick.</p>
 */
public final class ControllerBlockEntity extends BlockEntity {
    private static final long RESCAN_INTERVAL_TICKS = 20L;
    private static final int SMALL_SOLAR_PANEL_OUTPUT = 8;

    private List<BlockPos> connectedComponents = List.of();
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

        controller.transferSolarEnergy(level);
    }

    private void refreshStructure(Level level) {
        releaseConnectedModules(level);

        SpacecraftStructureScanner.Result result =
                SpacecraftStructureScanner.scan(level, getBlockPos());
        if (!result.isValid()) {
            connectedComponents = List.of();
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

        connectedComponents = List.copyOf(claimedComponents);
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
    }

    @Override
    public void setRemoved() {
        Level level = getLevel();
        if (level != null && !level.isClientSide()) {
            releaseConnectedModules(level);
        }
        super.setRemoved();
    }

    private void transferSolarEnergy(Level level) {
        if (connectedComponents.isEmpty()) {
            return;
        }

        List<EnergyHandler> batteries = new ArrayList<>();
        int solarPanelCount = 0;

        for (BlockPos componentPosition : connectedComponents) {
            if (componentPosition.equals(getBlockPos())) {
                continue;
            }

            BlockEntity component = level.getBlockEntity(componentPosition);
            if (!(component instanceof ModuleBlockEntity module)
                    || !module.isOwnedByController(getBlockPos())) {
                continue;
            }

            if (ModuleBlockEntity.SOLAR_PANEL_MODULE_ID.equals(module.moduleId())) {
                solarPanelCount++;
            }

            EnergyHandler energy = module.energyHandler();
            if (energy != null) {
                batteries.add(energy);
            }
        }

        if (solarPanelCount == 0 || batteries.isEmpty()) {
            return;
        }

        int energyPerPanel = (int) Math.ceil(
                SMALL_SOLAR_PANEL_OUTPUT * solarMultiplier(level.getDefaultClockTime())
        );
        if (energyPerPanel <= 0) {
            return;
        }

        for (int panel = 0; panel < solarPanelCount; panel++) {
            int remaining = energyPerPanel;
            for (EnergyHandler battery : batteries) {
                if (remaining <= 0) {
                    break;
                }

                try (Transaction transaction = Transaction.openRoot()) {
                    int inserted = battery.insert(remaining, transaction);
                    if (inserted > 0) {
                        transaction.commit();
                    }
                    remaining -= inserted;
                }
            }
        }
    }

    /**
     * Preserves the original 1.12 solar panel's smoothed celestial-angle
     * calculation and logistic output curve.
     */
    private static double solarMultiplier(long clockTime) {
        double angle = celestialAngle(clockTime);
        if (angle <= 0.5D) {
            return 1.0D - 0.9D / (1.0D + Math.exp(-80.0D * (angle - 0.25D)));
        }
        return 0.1D + 0.9D / (1.0D + Math.exp(-80.0D * (angle - 0.75D)));
    }

    private static double celestialAngle(long clockTime) {
        double angle = Math.floorMod(clockTime, 24_000L) / 24_000.0D - 0.25D;
        if (angle < 0.0D) {
            angle += 1.0D;
        } else if (angle > 1.0D) {
            angle -= 1.0D;
        }

        double smoothed = 1.0D - (Math.cos(angle * Math.PI) + 1.0D) / 2.0D;
        return angle + (smoothed - angle) / 3.0D;
    }
}
