package net.gegy1000.psf.server.block.module;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.CombinedResourceHandler;
import net.neoforged.neoforge.transfer.DelegatingResourceHandler;
import net.gegy1000.psf.server.block.controller.ControllerBlockEntity;
import java.util.ArrayList;
import java.util.List;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.energy.SimpleEnergyHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/**
 * Shared persisted identity for the first migrated PSF modules.
 *
 * <p>The registered simple battery retains its original 100,000-unit capacity and
 * exposes NeoForge's transactional energy capability. Other modules do not
 * expose energy storage through this block entity.</p>
 */
public final class ModuleBlockEntity extends BlockEntity {
    public static final String ENTITY_DETECTOR_SIMPLE_MODULE_ID = "practicalspacefireworks:entity_detector_simple";
    public static final String ENTITY_MARKER_MODULE_ID = "practicalspacefireworks:entity_marker";
    public static final String TERRAIN_SCANNER_MODULE_ID = "practicalspacefireworks:terrain_scanner";
    public static final String SOLAR_PANEL_SMALL_MODULE_ID = "practicalspacefireworks:solar_panel_small";
    public static final String SOLAR_PANEL_LARGE_MODULE_ID = "practicalspacefireworks:solar_panel_large";
    public static final String THRUSTER_MODULE_ID = "practicalspacefireworks:thruster_simple";
    private static final double SIMPLE_THRUSTER_THRUST = 150_000.0D;
    private static final int SIMPLE_THRUSTER_FUEL_DRAIN = 125;
    public static final String FUEL_TANK_MODULE_ID = "practicalspacefireworks:fuel_tank";
    public static final String FUEL_VALVE_MODULE_ID = "practicalspacefireworks:fuel_valve";
    private static final String BATTERY_MODULE_ID = "practicalspacefireworks:battery_simple";
    private static final int FUEL_TANK_CAPACITY = 500;
    private static final double KEROSENE_DENSITY = 810.0D;
    private static final double LIQUID_OXYGEN_DENSITY = 1141.0D;
    public static final int SIMPLE_BATTERY_CAPACITY = 100_000;

    private String moduleId;

    // Runtime-only ownership. Rebuilt from each controller's structure scan;
    // deliberately not persisted so a crash cannot leave modules orphaned.
    private BlockPos ownerController;
    private BlockPos dummyMasterOffset;

    private final FluidStacksResourceHandler fuelStorage = new FluidStacksResourceHandler(2, FUEL_TANK_CAPACITY) {
        @Override
        public boolean isValid(int index, FluidResource resource) {
            if (index == 0) {
                return resource.getFluid() == net.gegy1000.psf.server.init.PSFFluids.KEROSENE.get();
            }
            if (index == 1) {
                return resource.getFluid() == net.gegy1000.psf.server.init.PSFFluids.LIQUID_OXYGEN.get();
            }
            return false;
        }

        @Override
        protected void onContentsChanged(int index, FluidStack previousContents) {
            setChanged();
        }
    };

    private final SimpleEnergyHandler batteryStorage = new SimpleEnergyHandler(SIMPLE_BATTERY_CAPACITY, SIMPLE_BATTERY_CAPACITY,
            SIMPLE_BATTERY_CAPACITY, SIMPLE_BATTERY_CAPACITY) {
        @Override
        protected void onEnergyChanged(int previousAmount) {
            setChanged();
        }
    };

    public ModuleBlockEntity(BlockPos position, BlockState state) {
        super(net.gegy1000.psf.server.init.PSFBlockEntities.MODULE.get(), position, state);
        this.moduleId = blockId(state);
    }

    public String moduleId() {
        return moduleId;
    }

    public boolean isOwnedByOtherController(BlockPos controllerPosition) {
        return ownerController != null && !ownerController.equals(controllerPosition);
    }

    public boolean isOwnedByController(BlockPos controllerPosition) {
        return ownerController != null && ownerController.equals(controllerPosition);
    }

    public boolean claimController(BlockPos controllerPosition) {
        if (isOwnedByOtherController(controllerPosition)) {
            return false;
        }
        ownerController = controllerPosition.immutable();
        return true;
    }

    public void releaseController(BlockPos controllerPosition) {
        if (ownerController != null && ownerController.equals(controllerPosition)) {
            ownerController = null;
        }
    }

    public BlockPos ownerController() {
        return ownerController;
    }

    public void setDummyMaster(BlockPos masterPosition) {
        if (!SOLAR_PANEL_LARGE_MODULE_ID.equals(moduleId)) {
            throw new IllegalStateException("Only large solar panel blocks can be dummy parts");
        }
        this.dummyMasterOffset = masterPosition.subtract(getBlockPos());
        setChanged();
    }

    public BlockPos dummyMasterPosition() {
        return dummyMasterOffset == null ? null : getBlockPos().offset(dummyMasterOffset);
    }

    public EnergyHandler energyHandler() {
        return BATTERY_MODULE_ID.equals(moduleId) ? batteryStorage : null;
    }

    public boolean isBattery() {
        return BATTERY_MODULE_ID.equals(moduleId);
    }

    public int batteryCapacity() {
        return isBattery() ? SIMPLE_BATTERY_CAPACITY : 0;
    }

    public ResourceHandler<FluidResource> fluidHandler() {
        if (FUEL_TANK_MODULE_ID.equals(moduleId)) {
            return fuelStorage;
        }
        if (FUEL_VALVE_MODULE_ID.equals(moduleId)) {
            // Keep the capability live: pipes may cache this wrapper while the
            // controller's connected structure changes.
            return new DelegatingResourceHandler<>(this::connectedFuelTankHandler);
        }
        return null;
    }

    private ResourceHandler<FluidResource> connectedFuelTankHandler() {
        if (level == null || ownerController == null || level.isClientSide()
                || !level.hasChunkAt(ownerController)) {
            return new FluidStacksResourceHandler(0, 0);
        }

        BlockEntity controllerEntity = level.getBlockEntity(ownerController);
        if (!(controllerEntity instanceof ControllerBlockEntity controller)) {
            return new FluidStacksResourceHandler(0, 0);
        }

        List<ResourceHandler<FluidResource>> connectedTanks = new ArrayList<>();
        for (BlockPos position : controller.connectedComponents()) {
            if (position.equals(getBlockPos()) || !level.hasChunkAt(position)) {
                continue;
            }
            BlockEntity connectedEntity = level.getBlockEntity(position);
            if (connectedEntity instanceof ModuleBlockEntity tank
                    && FUEL_TANK_MODULE_ID.equals(tank.moduleId())) {
                connectedTanks.add(tank.fuelStorage);
            }
        }

        return connectedTanks.isEmpty()
                ? new FluidStacksResourceHandler(0, 0)
                : new CombinedResourceHandler<>(connectedTanks);
    }

    /** Fills both original propellants, used only for creative-mode placement. */
    public void fillFuelTank() {
        if (!FUEL_TANK_MODULE_ID.equals(moduleId)) {
            return;
        }
        try (Transaction transaction = Transaction.openRoot()) {
            int keroseneInserted = fuelStorage.insert(0,
                    FluidResource.of(net.gegy1000.psf.server.init.PSFFluids.KEROSENE.get()),
                    FUEL_TANK_CAPACITY, transaction);
            int oxygenInserted = fuelStorage.insert(1,
                    FluidResource.of(net.gegy1000.psf.server.init.PSFFluids.LIQUID_OXYGEN.get()),
                    FUEL_TANK_CAPACITY, transaction);
            if (keroseneInserted == FUEL_TANK_CAPACITY && oxygenInserted == FUEL_TANK_CAPACITY) {
                transaction.commit();
            }
        }
    }

    public int fuelAmount(int index) {
        if (!FUEL_TANK_MODULE_ID.equals(moduleId) || index < 0 || index >= fuelStorage.size()) {
            return 0;
        }
        return fuelStorage.getAmountAsInt(index);
    }

    public double additionalFuelMass() {
        if (!FUEL_TANK_MODULE_ID.equals(moduleId)) {
            return 0.0D;
        }
        return (fuelAmount(0) / (double) FUEL_TANK_CAPACITY) * KEROSENE_DENSITY * 0.4D
                + (fuelAmount(1) / (double) FUEL_TANK_CAPACITY) * LIQUID_OXYGEN_DENSITY * 0.4D;
    }

    /**
     * Original module energy schedule. These are per-operation costs and
     * intervals; the orbital module runtime consumes them when restored.
     */
    public ModuleEnergyStats moduleEnergyStats() {
        if (ENTITY_DETECTOR_SIMPLE_MODULE_ID.equals(moduleId)) {
            return new ModuleEnergyStats(6_000, 200);
        }
        if (ENTITY_MARKER_MODULE_ID.equals(moduleId)) {
            return new ModuleEnergyStats(5_000, 40);
        }
        if (TERRAIN_SCANNER_MODULE_ID.equals(moduleId)) {
            return new ModuleEnergyStats(100_000, 1_200);
        }
        return null;
    }

    public record ModuleEnergyStats(int energyPerOperation, int intervalTicks) {
        public ModuleEnergyStats {
            if (energyPerOperation <= 0 || intervalTicks <= 0) {
                throw new IllegalArgumentException("Module energy schedule must be positive");
            }
        }
    }

    public SolarPanelStats solarPanelStats() {
        if (SOLAR_PANEL_SMALL_MODULE_ID.equals(moduleId)) {
            return new SolarPanelStats(8);
        }
        if (SOLAR_PANEL_LARGE_MODULE_ID.equals(moduleId)) {
            return new SolarPanelStats(20);
        }
        return null;
    }

    public record SolarPanelStats(int energyPerTick) {
        public SolarPanelStats {
            if (energyPerTick <= 0) throw new IllegalArgumentException("Solar output must be positive");
        }
    }

    public ThrusterStats thrusterStats() {
        return THRUSTER_MODULE_ID.equals(moduleId)
                ? new ThrusterStats(SIMPLE_THRUSTER_THRUST, SIMPLE_THRUSTER_FUEL_DRAIN)
                : null;
    }

    public record ThrusterStats(double thrust, int fuelDrain) {
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putString("module_id", moduleId);
        if (dummyMasterOffset != null) {
            output.putLong("dummy_master_offset", dummyMasterOffset.asLong());
        }
        if (BATTERY_MODULE_ID.equals(moduleId)) {
            batteryStorage.serialize(output);
        }
        if (FUEL_TANK_MODULE_ID.equals(moduleId)) {
            fuelStorage.serialize(output.child("fuel_storage"));
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        this.moduleId = input.getStringOr("module_id", blockId(getBlockState()));
        this.dummyMasterOffset = input.getLong("dummy_master_offset")
                .map(BlockPos::of).orElse(null);
        if (BATTERY_MODULE_ID.equals(moduleId)) {
            batteryStorage.deserialize(input);
        }
        if (FUEL_TANK_MODULE_ID.equals(moduleId)) {
            fuelStorage.deserialize(input.childOrEmpty("fuel_storage"));
        }
    }

    private static String blockId(BlockState state) {
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
    }
}
