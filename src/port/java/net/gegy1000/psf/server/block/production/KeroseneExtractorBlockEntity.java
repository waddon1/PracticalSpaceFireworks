package net.gegy1000.psf.server.block.production;

import net.gegy1000.psf.server.init.PSFBlockEntities;
import net.gegy1000.psf.server.init.PSFFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.energy.SimpleEnergyHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemStacksResourceHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/**
 * Converts eligible solid fuels into kerosene. A batch is only consumed when
 * the entire output will fit; each produced millibucket costs 40 energy.
 */
public final class KeroseneExtractorBlockEntity extends BlockEntity {
    public static final int TANK_CAPACITY = 1_000;
    public static final int ENERGY_CAPACITY = 5_000;
    public static final int ENERGY_PER_TICK = 40;
    private static final TagKey<Item> CHARCOAL_BLOCKS = TagKey.create(Registries.ITEM,
            Identifier.fromNamespaceAndPath("c", "storage_blocks/charcoal"));

    private final ItemStacksResourceHandler items = new ItemStacksResourceHandler(1) {
        @Override
        public boolean isValid(int index, ItemResource resource) {
            return index == 0 && fuelYield(resource) > 0;
        }

        @Override
        protected void onContentsChanged(int index, ItemStack previousContents) {
            setChanged();
        }
    };

    private final FluidStacksResourceHandler kerosene = new FluidStacksResourceHandler(1, TANK_CAPACITY) {
        @Override
        public boolean isValid(int index, FluidResource resource) {
            return index == 0 && resource.getFluid() == PSFFluids.KEROSENE.get();
        }

        @Override
        protected void onContentsChanged(int index, net.neoforged.neoforge.fluids.FluidStack previousContents) {
            setChanged();
        }
    };

    private final SimpleEnergyHandler energy = new SimpleEnergyHandler(
            ENERGY_CAPACITY, ENERGY_CAPACITY, ENERGY_CAPACITY, ENERGY_CAPACITY) {
        @Override
        protected void onEnergyChanged(int previousAmount) {
            setChanged();
        }
    };

    private int remainingOutput;
    private int totalOutput;

    public KeroseneExtractorBlockEntity(BlockPos position, BlockState state) {
        super(PSFBlockEntities.KEROSENE_EXTRACTOR.get(), position, state);
    }

    public static void serverTick(Level level, BlockPos position, BlockState state,
                                  KeroseneExtractorBlockEntity extractor) {
        if (level.isClientSide()) return;
        if (extractor.remainingOutput <= 0 && !extractor.beginBatch()) {
            extractor.setActive(false);
            return;
        }

        try (Transaction transaction = Transaction.openRoot()) {
            if (extractor.energy.extract(ENERGY_PER_TICK, transaction) != ENERGY_PER_TICK) {
                extractor.setActive(false);
                return;
            }
            if (extractor.kerosene.insert(0, FluidResource.of(PSFFluids.KEROSENE.get()), 1, transaction) != 1) {
                extractor.setActive(false);
                return;
            }

            transaction.commit();
            extractor.remainingOutput--;
            extractor.setActive(true);
            extractor.setChanged();
        }
    }

    private boolean beginBatch() {
        try (Transaction transaction = Transaction.openRoot()) {
            if (energy.extract(ENERGY_PER_TICK, transaction) != ENERGY_PER_TICK) {
                totalOutput = -1;
                return false;
            }
            // Deliberately do not commit: starting a batch checks available
            // energy without consuming it, matching the original machine.
        }
        ItemResource resource = items.getResource(0);
        if (resource.isEmpty()) {
            totalOutput = -1;
            return false;
        }

        int yield = fuelYield(resource);
        if (yield <= 0 || kerosene.getAmountAsInt(0) + yield > TANK_CAPACITY) {
            totalOutput = -1;
            return false;
        }

        try (Transaction transaction = Transaction.openRoot()) {
            if (items.extract(0, resource, 1, transaction) != 1) return false;
            transaction.commit();
        }
        remainingOutput = yield;
        totalOutput = yield;
        setActive(true);
        setChanged();
        return true;
    }

    public static boolean acceptsFuel(ItemStack stack) {
        return stack != null && !stack.isEmpty() && fuelYield(ItemResource.of(stack)) > 0;
    }

    private static int fuelYield(ItemResource resource) {
        if (resource == null || resource.isEmpty()) return 0;
        if (resource.toStack().is(ItemTags.LOGS)) return 10;
        if (resource.is(Items.CHARCOAL)) return 15;
        if (resource.is(Items.COAL)) return 30;
        if (resource.toStack().is(CHARCOAL_BLOCKS)) return 135;
        if (resource.is(Blocks.COAL_BLOCK)) return 270;
        return 0;
    }

    public ResourceHandler<ItemResource> itemHandler() {
        return items;
    }

    public ResourceHandler<FluidResource> fluidHandler() {
        return kerosene;
    }

    public EnergyHandler energyHandler() {
        return energy;
    }

    public int keroseneAmount() {
        return kerosene.getAmountAsInt(0);
    }

    public int remainingOutput() {
        return remainingOutput;
    }

    public int extractionTime() {
        return totalOutput > 0 ? totalOutput - remainingOutput : 0;
    }

    public int totalExtractionAmount() {
        return totalOutput > 0 ? totalOutput : -1;
    }

    public boolean isActive() {
        return level != null && getBlockState().getValue(BlockKeroseneExtractor.ACTIVE);
    }

    private void setActive(boolean active) {
        if (level == null || level.isClientSide()) return;
        BlockState current = getBlockState();
        if (current.getValue(BlockKeroseneExtractor.ACTIVE) != active) {
            level.setBlockAndUpdate(worldPosition, current.setValue(BlockKeroseneExtractor.ACTIVE, active));
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        items.serialize(output.child("items"));
        kerosene.serialize(output.child("kerosene"));
        energy.serialize(output);
        output.putInt("remaining_output", remainingOutput);
        output.putInt("total_output", totalOutput);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        items.deserialize(input.childOrEmpty("items"));
        kerosene.deserialize(input.childOrEmpty("kerosene"));
        energy.deserialize(input);
        remainingOutput = input.getIntOr("remaining_output", 0);
        totalOutput = input.getIntOr("total_output", remainingOutput);
    }
}
