package net.gegy1000.psf.server.block.production;

import net.gegy1000.psf.server.init.PSFMenuTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.VanillaContainerWrapper;
import net.neoforged.neoforge.transfer.transaction.Transaction;

public final class KeroseneExtractorMenu extends AbstractContainerMenu {
    private static final int INPUT_SLOT_COUNT = 1;
    private static final int PLAYER_SLOT_START = INPUT_SLOT_COUNT;
    private static final int PLAYER_SLOT_END = PLAYER_SLOT_START + 36;

    private final Level level;
    private final BlockPos position;
    private final Container inputContainer = new SimpleContainer(INPUT_SLOT_COUNT);

    private int keroseneAmount;
    private int extractionTime;
    private int extractionAmount = -1;
    private int active;

    public KeroseneExtractorMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf data) {
        this(containerId, inventory, inventory.player.level(), data.readBlockPos());
    }

    public KeroseneExtractorMenu(int containerId, Inventory inventory, Level level, BlockPos position) {
        super(PSFMenuTypes.KEROSENE_EXTRACTOR.get(), containerId);
        this.level = level;
        this.position = position.immutable();

        addSlot(new FuelInputSlot(inputContainer, 0, 49, 30));
        addStandardInventorySlots(inventory, 8, 84);

        addSyncedInt(() -> keroseneAmount, value -> keroseneAmount = value);
        addSyncedInt(() -> extractionTime, value -> extractionTime = value);
        addSyncedInt(() -> extractionAmount, value -> extractionAmount = value);
        addSyncedInt(() -> active, value -> active = value);

        if (!level.isClientSide()) updateValues();
    }

    private void addSyncedInt(java.util.function.IntSupplier getter,
                              java.util.function.IntConsumer setter) {
        int[] synchronizedValue = {getter.getAsInt()};
        addDataSlot(new DataSlot() {
            @Override public int get() { return getter.getAsInt() & 0xFFFF; }
            @Override public void set(int low) {
                synchronizedValue[0] = (synchronizedValue[0] & 0xFFFF0000) | (low & 0xFFFF);
                setter.accept(synchronizedValue[0]);
            }
        });
        addDataSlot(new DataSlot() {
            @Override public int get() { return (getter.getAsInt() >>> 16) & 0xFFFF; }
            @Override public void set(int high) {
                synchronizedValue[0] = (synchronizedValue[0] & 0x0000FFFF) | ((high & 0xFFFF) << 16);
                setter.accept(synchronizedValue[0]);
            }
        });
    }

    @Override
    public void broadcastChanges() {
        if (!level.isClientSide()) {
            transferInput();
            updateValues();
        }
        super.broadcastChanges();
    }

    private void transferInput() {
        BlockEntity entity = level.getBlockEntity(position);
        if (!(entity instanceof KeroseneExtractorBlockEntity extractor)) return;
        var source = VanillaContainerWrapper.of(inputContainer);
        try (Transaction transaction = Transaction.openRoot()) {
            int moved = ResourceHandlerUtil.moveStacking(
                    source, extractor.itemHandler(), resource -> !resource.isEmpty(),
                    Integer.MAX_VALUE, transaction);
            if (moved > 0) transaction.commit();
        }
    }

    private void updateValues() {
        BlockEntity entity = level.getBlockEntity(position);
        if (entity instanceof KeroseneExtractorBlockEntity extractor) {
            keroseneAmount = extractor.keroseneAmount();
            extractionTime = extractor.extractionTime();
            extractionAmount = extractor.totalExtractionAmount();
            active = extractor.isActive() ? 1 : 0;
        } else {
            keroseneAmount = extractionTime = active = 0;
            extractionAmount = -1;
        }
    }

    @Override
    public boolean stillValid(Player player) {
        if (player.level() != level || !level.hasChunkAt(position)
                || player.distanceToSqr(position.getX() + 0.5D,
                position.getY() + 0.5D, position.getZ() + 0.5D) > 64.0D) return false;
        return level.getBlockEntity(position) instanceof KeroseneExtractorBlockEntity;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slotIndex) {
        if (slotIndex < 0 || slotIndex >= slots.size()) return ItemStack.EMPTY;
        Slot slot = slots.get(slotIndex);
        if (!slot.hasItem()) return ItemStack.EMPTY;

        ItemStack source = slot.getItem();
        ItemStack original = source.copy();
        if (slotIndex < PLAYER_SLOT_START) {
            if (!moveItemStackTo(source, PLAYER_SLOT_START, PLAYER_SLOT_END, true)) return ItemStack.EMPTY;
        } else if (!moveItemStackTo(source, 0, INPUT_SLOT_COUNT, false)) {
            return ItemStack.EMPTY;
        }

        if (source.isEmpty()) slot.set(ItemStack.EMPTY); else slot.setChanged();
        if (source.getCount() == original.getCount()) return ItemStack.EMPTY;
        slot.onTake(player, source);
        return original;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (!level.isClientSide()) clearContainer(player, inputContainer);
    }

    public int keroseneAmount() { return keroseneAmount; }
    public int extractionTime() { return extractionTime; }
    public int extractionAmount() { return extractionAmount; }
    public boolean active() { return active != 0; }

    private static final class FuelInputSlot extends Slot {
        private FuelInputSlot(Container container, int index, int x, int y) {
            super(container, index, x, y, Slot.Section.INPUT);
        }

        @Override public boolean mayPlace(ItemStack stack) {
            return KeroseneExtractorBlockEntity.acceptsFuel(stack);
        }

        @Override public int getMaxStackSize() {
            return 64;
        }
    }
}
