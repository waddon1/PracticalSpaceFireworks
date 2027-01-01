package net.gegy1000.psf.server.block.valve;

import net.gegy1000.psf.server.block.module.BlockFuelValve;
import net.gegy1000.psf.server.block.controller.ControllerBlockEntity;
import net.gegy1000.psf.server.block.module.ModuleBlockEntity;
import net.gegy1000.psf.server.init.PSFFluids;
import net.gegy1000.psf.server.init.PSFMenuTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.VanillaContainerWrapper;
import net.neoforged.neoforge.transfer.transaction.Transaction;

public final class FuelValveMenu extends AbstractContainerMenu {
    private static final int INPUT_SLOT_COUNT = 2;
    private static final int PLAYER_SLOT_START = INPUT_SLOT_COUNT;
    private static final int PLAYER_SLOT_END = PLAYER_SLOT_START + 36;

    private final Level level;
    private final BlockPos valvePosition;
    private final net.minecraft.world.Container inputContainer = new net.minecraft.world.SimpleContainer(INPUT_SLOT_COUNT);

    private int keroseneAmount;
    private int keroseneCapacity;
    private int oxygenAmount;
    private int oxygenCapacity;

    public FuelValveMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, inventory, inventory.player.level(), extraData.readBlockPos());
    }

    public FuelValveMenu(int containerId, Inventory inventory, Level level, BlockPos valvePosition) {
        super(PSFMenuTypes.FUEL_VALVE.get(), containerId);
        this.level = level;
        this.valvePosition = valvePosition.immutable();

        checkContainerSize(inputContainer, INPUT_SLOT_COUNT);
        addSlot(new FuelContainerSlot(inputContainer, 0, 26, 36, PSFFluids.KEROSENE.get()));
        addSlot(new FuelContainerSlot(inputContainer, 1, 134, 36, PSFFluids.LIQUID_OXYGEN.get()));
        addStandardInventorySlots(inventory, 8, 84);

        addSyncedInt(() -> keroseneAmount, value -> keroseneAmount = value);
        addSyncedInt(() -> keroseneCapacity, value -> keroseneCapacity = value);
        addSyncedInt(() -> oxygenAmount, value -> oxygenAmount = value);
        addSyncedInt(() -> oxygenCapacity, value -> oxygenCapacity = value);
        if (!level.isClientSide()) {
            updateFuelValues();
        }
    }

    /**
     * DataSlot synchronizes a signed 16-bit value. Split each counter into two
     * unsigned halves so large spacecraft fuel capacities remain accurate.
     */
    private void addSyncedInt(java.util.function.IntSupplier getter,
                              java.util.function.IntConsumer setter) {
        int[] synchronizedValue = {getter.getAsInt()};
        addDataSlot(new DataSlot() {
            @Override
            public int get() {
                return getter.getAsInt() & 0xFFFF;
            }

            @Override
            public void set(int lowBits) {
                synchronizedValue[0] = (synchronizedValue[0] & 0xFFFF0000) | (lowBits & 0xFFFF);
                setter.accept(synchronizedValue[0]);
            }
        });
        addDataSlot(new DataSlot() {
            @Override
            public int get() {
                return (getter.getAsInt() >>> 16) & 0xFFFF;
            }

            @Override
            public void set(int highBits) {
                synchronizedValue[0] = (synchronizedValue[0] & 0x0000FFFF) | ((highBits & 0xFFFF) << 16);
                setter.accept(synchronizedValue[0]);
            }
        });
    }

    public int keroseneAmount() {
        return keroseneAmount;
    }

    public int keroseneCapacity() {
        return keroseneCapacity;
    }

    public int oxygenAmount() {
        return oxygenAmount;
    }

    public int oxygenCapacity() {
        return oxygenCapacity;
    }

    @Override
    public void broadcastChanges() {
        if (!level.isClientSide()) {
            transferInput(0, PSFFluids.KEROSENE.get());
            transferInput(1, PSFFluids.LIQUID_OXYGEN.get());
            updateFuelValues();
        }
        super.broadcastChanges();
    }

    private void transferInput(int slot, net.minecraft.world.level.material.Fluid expectedFluid) {
        BlockEntity entity = level.getBlockEntity(valvePosition);
        if (!(entity instanceof ModuleBlockEntity valve)
                || !ModuleBlockEntity.FUEL_VALVE_MODULE_ID.equals(valve.moduleId())) {
            return;
        }

        ResourceHandler<ItemResource> itemStorage = VanillaContainerWrapper.of(inputContainer);
        ItemAccess itemAccess = ItemAccess.forHandlerIndexStrict(itemStorage, slot).oneByOne();
        ResourceHandler<FluidResource> containerFluids = itemAccess.getCapability(Capabilities.Fluid.ITEM);
        ResourceHandler<FluidResource> connectedTanks = valve.fluidHandler();
        if (containerFluids == null || connectedTanks == null || containerFluids.size() == 0) {
            return;
        }

        try (Transaction transaction = Transaction.openRoot()) {
            int moved = ResourceHandlerUtil.moveStacking(
                    containerFluids,
                    connectedTanks,
                    resource -> resource.getFluid() == expectedFluid,
                    Integer.MAX_VALUE,
                    transaction
            );
            if (moved > 0) {
                transaction.commit();
            }
        }
    }

    private void updateFuelValues() {
        BlockEntity entity = level.getBlockEntity(valvePosition);
        if (!(entity instanceof ModuleBlockEntity valve)
                || !ModuleBlockEntity.FUEL_VALVE_MODULE_ID.equals(valve.moduleId())) {
            keroseneAmount = keroseneCapacity = oxygenAmount = oxygenCapacity = 0;
            return;
        }

        ResourceHandler<FluidResource> tanks = valve.fluidHandler();
        if (tanks == null) {
            keroseneAmount = keroseneCapacity = oxygenAmount = oxygenCapacity = 0;
            return;
        }

        FluidResource kerosene = FluidResource.of(PSFFluids.KEROSENE.get());
        FluidResource oxygen = FluidResource.of(PSFFluids.LIQUID_OXYGEN.get());
        int kAmount = 0;
        int kCapacity = 0;
        int oAmount = 0;
        int oCapacity = 0;
        for (int index = 0; index < tanks.size(); index++) {
            FluidResource resource = tanks.getResource(index);
            if (resource.getFluid() == PSFFluids.KEROSENE.get()) {
                kAmount += tanks.getAmountAsInt(index);
                kCapacity += tanks.getCapacityAsInt(index, kerosene);
            } else if (resource.getFluid() == PSFFluids.LIQUID_OXYGEN.get()) {
                oAmount += tanks.getAmountAsInt(index);
                oCapacity += tanks.getCapacityAsInt(index, oxygen);
            } else {
                // Empty tank indices still have a known channel: each fuel tank
                // exposes kerosene first and liquid oxygen second.
                if (index % 2 == 0) {
                    kCapacity += tanks.getCapacityAsInt(index, kerosene);
                } else {
                    oCapacity += tanks.getCapacityAsInt(index, oxygen);
                }
            }
        }
        keroseneAmount = kAmount;
        keroseneCapacity = kCapacity;
        oxygenAmount = oAmount;
        oxygenCapacity = oCapacity;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slotIndex) {
        if (slotIndex < 0 || slotIndex >= slots.size()) {
            return ItemStack.EMPTY;
        }

        Slot slot = slots.get(slotIndex);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }

        ItemStack source = slot.getItem();
        ItemStack original = source.copy();
        if (slotIndex < PLAYER_SLOT_START) {
            if (!moveItemStackTo(source, PLAYER_SLOT_START, PLAYER_SLOT_END, true)) {
                return ItemStack.EMPTY;
            }
        } else if (!moveItemStackTo(source, 0, INPUT_SLOT_COUNT, false)) {
            return ItemStack.EMPTY;
        }

        if (source.isEmpty()) {
            slot.set(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        if (source.getCount() == original.getCount()) {
            return ItemStack.EMPTY;
        }
        slot.onTake(player, source);
        return original;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (!level.isClientSide()) {
            clearContainer(player, inputContainer);
        }
    }

    @Override
    public boolean stillValid(Player player) {
        if (player.level() != level || !level.hasChunkAt(valvePosition)
                || !(level.getBlockState(valvePosition).getBlock() instanceof BlockFuelValve)
                || player.distanceToSqr(valvePosition.getX() + 0.5D,
                valvePosition.getY() + 0.5D, valvePosition.getZ() + 0.5D) > 64.0D) {
            return false;
        }
        BlockEntity entity = level.getBlockEntity(valvePosition);
        if (!(entity instanceof ModuleBlockEntity valve)
                || !ModuleBlockEntity.FUEL_VALVE_MODULE_ID.equals(valve.moduleId())) {
            return false;
        }

        BlockPos controllerPosition = valve.ownerController();
        if (controllerPosition == null || !level.hasChunkAt(controllerPosition)) {
            return false;
        }

        BlockEntity controllerEntity = level.getBlockEntity(controllerPosition);
        return controllerEntity instanceof ControllerBlockEntity controller
                && controller.connectedComponents().contains(valvePosition);
    }

    private static final class FuelContainerSlot extends Slot {
        private final net.minecraft.world.level.material.Fluid expectedFluid;

        private FuelContainerSlot(net.minecraft.world.Container container, int index,
                                  int x, int y, net.minecraft.world.level.material.Fluid expectedFluid) {
            super(container, index, x, y, Slot.Section.INPUT);
            this.expectedFluid = expectedFluid;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            ItemAccess access = ItemAccess.forStack(stack);
            ResourceHandler<FluidResource> fluids = access.getCapability(Capabilities.Fluid.ITEM);
            return fluids != null && fluids.size() == 1
                    && !fluids.getResource(0).isEmpty()
                    && fluids.getResource(0).getFluid() == expectedFluid;
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }
    }
}
