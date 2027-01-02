package net.gegy1000.psf.server.spacecraft;

import net.gegy1000.psf.server.block.module.ModuleBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.gegy1000.psf.server.init.PSFFluids;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Calculates the propellant contribution to a spacecraft's mass.
 *
 * <p>The legacy module formula uses each tank's fill fraction multiplied by
 * the fluid density and a 0.4 scaling factor. Dry structural mass is handled
 * separately by the spacecraft construction stage.</p>
 */
public final class SpacecraftFuelMass {
    private SpacecraftFuelMass() {}

    public static Result calculate(Level level, List<BlockPos> componentPositions) {
        if (level.isClientSide()) {
            throw new IllegalArgumentException("Spacecraft mass must be calculated on the logical server");
        }

        double additionalMass = 0.0D;
        int tankCount = 0;
        int keroseneAmount = 0;
        int oxygenAmount = 0;

        for (BlockPos position : componentPositions) {
            if (!level.hasChunkAt(position)) {
                return Result.incomplete();
            }

            BlockEntity blockEntity = level.getBlockEntity(position);
            if (!(blockEntity instanceof ModuleBlockEntity module)
                    || !ModuleBlockEntity.FUEL_TANK_MODULE_ID.equals(module.moduleId())) {
                continue;
            }

            tankCount++;
            keroseneAmount += module.fuelAmount(0);
            oxygenAmount += module.fuelAmount(1);
            additionalMass += module.additionalFuelMass();
        }

        return new Result(tankCount, keroseneAmount, oxygenAmount, additionalMass, true);
    }

    /**
     * Atomically consumes a requested quantity of both propellants from the
     * connected tanks. If either propellant is insufficient, no tank changes.
     */
    public static boolean consume(Level level, List<BlockPos> componentPositions,
                                  int keroseneRequired, int oxygenRequired) {
        if (level.isClientSide()) {
            throw new IllegalArgumentException("Spacecraft fuel must be consumed on the logical server");
        }
        if (keroseneRequired < 0 || oxygenRequired < 0) {
            throw new IllegalArgumentException("Fuel requirements cannot be negative");
        }
        if (keroseneRequired == 0 && oxygenRequired == 0) {
            return true;
        }

        try (Transaction transaction = Transaction.openRoot()) {
            int keroseneRemaining = keroseneRequired;
            int oxygenRemaining = oxygenRequired;

            for (BlockPos position : componentPositions) {
                if (!level.hasChunkAt(position)) {
                    return false;
                }
                BlockEntity blockEntity = level.getBlockEntity(position);
                if (!(blockEntity instanceof ModuleBlockEntity module)
                        || !ModuleBlockEntity.FUEL_TANK_MODULE_ID.equals(module.moduleId())) {
                    continue;
                }

                var storage = module.fluidHandler();
                if (storage == null) {
                    continue;
                }
                if (keroseneRemaining > 0) {
                    int extracted = storage.extract(0,
                            FluidResource.of(PSFFluids.KEROSENE.get()),
                            keroseneRemaining, transaction);
                    keroseneRemaining -= extracted;
                }
                if (oxygenRemaining > 0) {
                    int extracted = storage.extract(1,
                            FluidResource.of(PSFFluids.LIQUID_OXYGEN.get()),
                            oxygenRemaining, transaction);
                    oxygenRemaining -= extracted;
                }
                if (keroseneRemaining == 0 && oxygenRemaining == 0) {
                    transaction.commit();
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Calculates propellant mass from a detached spacecraft snapshot. Module
     * block entities are reconstructed from their saved data; no world chunks
     * or original construction positions are required.
     */
    public static Result calculate(SpacecraftSnapshot snapshot, HolderLookup.Provider registries) {
        if (snapshot == null || registries == null) {
            throw new IllegalArgumentException("Snapshot and registries are required");
        }

        int tankCount = 0;
        int keroseneAmount = 0;
        int oxygenAmount = 0;
        double additionalMass = 0.0D;

        for (SpacecraftSnapshot.Part part : snapshot.parts()) {
            CompoundTag blockEntityData = part.blockEntityData();
            if (blockEntityData == null) continue;

            BlockEntity blockEntity = BlockEntity.loadStatic(
                    part.relativePosition(), part.state(), blockEntityData, registries);
            if (!(blockEntity instanceof ModuleBlockEntity module)
                    || !ModuleBlockEntity.FUEL_TANK_MODULE_ID.equals(module.moduleId())) {
                continue;
            }

            tankCount++;
            keroseneAmount = Math.addExact(keroseneAmount, module.fuelAmount(0));
            oxygenAmount = Math.addExact(oxygenAmount, module.fuelAmount(1));
            additionalMass += module.additionalFuelMass();
        }

        return new Result(tankCount, keroseneAmount, oxygenAmount, additionalMass, true);
    }

    /**
     * Consumes both propellants atomically from detached fuel-tank block
     * entities and returns a new snapshot containing the updated tank data.
     * On insufficient supply, the original snapshot remains unchanged.
     */
    /**
     * Mirrors the legacy launch state: it checked that both propellants had
     * some fluid available, then attempted to drain the force-scaled amount.
     * A short tank could therefore supply a partial drain while the launch
     * curve still applied its full calculated thrust for that tick.
     */
    public static SnapshotConsumption consume(SpacecraftSnapshot snapshot,
                                              HolderLookup.Provider registries,
                                              int keroseneRequired, int oxygenRequired) {
        if (snapshot == null || registries == null) {
            throw new IllegalArgumentException("Snapshot and registries are required");
        }
        if (keroseneRequired < 0 || oxygenRequired < 0) {
            throw new IllegalArgumentException("Fuel requirements cannot be negative");
        }

        Map<BlockPos, ModuleBlockEntity> tanks = new HashMap<>();
        int availableKerosene = 0;
        int availableOxygen = 0;
        for (SpacecraftSnapshot.Part part : snapshot.parts()) {
            CompoundTag blockEntityData = part.blockEntityData();
            if (blockEntityData == null) continue;

            BlockEntity blockEntity = BlockEntity.loadStatic(
                    part.relativePosition(), part.state(), blockEntityData, registries);
            if (blockEntity instanceof ModuleBlockEntity module
                    && ModuleBlockEntity.FUEL_TANK_MODULE_ID.equals(module.moduleId())) {
                tanks.put(part.relativePosition(), module);
                availableKerosene = Math.addExact(availableKerosene, module.fuelAmount(0));
                availableOxygen = Math.addExact(availableOxygen, module.fuelAmount(1));
            }
        }

        // The original preview-drain check required both fluids to be
        // non-empty, not to contain the entire requested amount.
        if (availableKerosene <= 0 || availableOxygen <= 0) {
            return new SnapshotConsumption(snapshot, false);
        }

        Map<BlockPos, CompoundTag> changed = new HashMap<>();
        try (Transaction transaction = Transaction.openRoot()) {
            int keroseneRemaining = keroseneRequired;
            int oxygenRemaining = oxygenRequired;
            for (Map.Entry<BlockPos, ModuleBlockEntity> entry : tanks.entrySet()) {
                ModuleBlockEntity tank = entry.getValue();
                var storage = tank.fluidHandler();
                if (storage == null) continue;
                if (keroseneRemaining > 0) {
                    int extracted = storage.extract(0,
                            FluidResource.of(PSFFluids.KEROSENE.get()),
                            keroseneRemaining, transaction);
                    keroseneRemaining -= extracted;
                }
                if (oxygenRemaining > 0) {
                    int extracted = storage.extract(1,
                            FluidResource.of(PSFFluids.LIQUID_OXYGEN.get()),
                            oxygenRemaining, transaction);
                    oxygenRemaining -= extracted;
                }
                if (keroseneRemaining == 0 && oxygenRemaining == 0) break;
            }

            // Commit whatever the old handler could actually drain. A
            // zero-amount force-curve tick still succeeds if both tanks were
            // non-empty, exactly as the legacy preview/execute pair did.
            transaction.commit();
        }

        tanks.forEach((position, module) ->
                changed.put(position, module.saveWithFullMetadata(registries)));
        return new SnapshotConsumption(snapshot.withBlockEntityData(changed), true);
    }

    public record SnapshotConsumption(SpacecraftSnapshot snapshot, boolean consumed) {
        public SnapshotConsumption {
            if (snapshot == null) throw new IllegalArgumentException("Snapshot cannot be null");
        }
    }

    public record Result(int tankCount, int keroseneAmount, int liquidOxygenAmount,
                         double additionalMass, boolean complete) {
        public Result {
            if (tankCount < 0 || keroseneAmount < 0 || liquidOxygenAmount < 0
                    || !Double.isFinite(additionalMass) || additionalMass < 0.0D) {
                throw new IllegalArgumentException("Invalid spacecraft fuel mass result");
            }
        }

        public static Result incomplete() {
            return new Result(0, 0, 0, 0.0D, false);
        }
    }
}
