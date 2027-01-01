package net.gegy1000.psf.server.block.production;

import net.gegy1000.psf.server.init.PSFMenuTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class AirSeparatorMenu extends AbstractContainerMenu {
    private static final int PLAYER_START = 0;
    private static final int PLAYER_END = 36;
    private final Level level;
    private final BlockPos position;
    private int inputAmount;
    private int oxygenAmount;
    private int nitrogenAmount;
    private int capacity;
    private int active;

    public AirSeparatorMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf data) {
        this(containerId, inventory, inventory.player.level(), data.readBlockPos());
    }

    public AirSeparatorMenu(int containerId, Inventory inventory, Level level, BlockPos position) {
        super(PSFMenuTypes.AIR_SEPARATOR.get(), containerId);
        this.level = level;
        this.position = position.immutable();
        addStandardInventorySlots(inventory, 8, 84);
        
        addSyncedInt(() -> inputAmount, value -> inputAmount = value);
        addSyncedInt(() -> oxygenAmount, value -> oxygenAmount = value);
        addSyncedInt(() -> nitrogenAmount, value -> nitrogenAmount = value);
        addSyncedInt(() -> capacity, value -> capacity = value);
        addSyncedInt(() -> active, value -> active = value);
        if (!level.isClientSide()) updateValues();
    }

    private void updateValues() {
        BlockEntity entity = level.getBlockEntity(position);
        if (entity instanceof AirSeparatorBlockEntity machine) {
            inputAmount = machine.inputAmount();
            oxygenAmount = machine.oxygenAmount();
            nitrogenAmount = machine.nitrogenAmount();
            capacity = machine.combinedCapacity();
            active = machine.isActive() ? 1 : 0;
        } else { inputAmount = oxygenAmount = nitrogenAmount = capacity = active = 0; }
    }

    @Override public void broadcastChanges() {
        if (!level.isClientSide()) updateValues();
        super.broadcastChanges();
    }

    @Override public boolean stillValid(Player player) {
        if (player.level() != level || !level.hasChunkAt(position)
                || player.distanceToSqr(position.getX() + 0.5D, position.getY() + 0.5D, position.getZ() + 0.5D) > 64.0D) return false;
        BlockEntity entity = level.getBlockEntity(position);
        return entity instanceof AirSeparatorBlockEntity;
    }

    @Override public ItemStack quickMoveStack(Player player, int slotIndex) {
        if (slotIndex < 0 || slotIndex >= slots.size()) return ItemStack.EMPTY;
        Slot slot = slots.get(slotIndex);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack source = slot.getItem();
        ItemStack original = source.copy();
        if (!moveItemStackTo(source, PLAYER_START, PLAYER_END, true)) return ItemStack.EMPTY;
        if (source.isEmpty()) slot.set(ItemStack.EMPTY); else slot.setChanged();
        if (source.getCount() == original.getCount()) return ItemStack.EMPTY;
        slot.onTake(player, source);
        return original;
    }

    private void addSyncedInt(java.util.function.IntSupplier getter, java.util.function.IntConsumer setter) {
        int[] value = {getter.getAsInt()};
        addDataSlot(new DataSlot() {
            @Override public int get() { return getter.getAsInt() & 0xFFFF; }
            @Override public void set(int low) { value[0] = (value[0] & 0xFFFF0000) | (low & 0xFFFF); setter.accept(value[0]); }
        });
        addDataSlot(new DataSlot() {
            @Override public int get() { return (getter.getAsInt() >>> 16) & 0xFFFF; }
            @Override public void set(int high) { value[0] = (value[0] & 0x0000FFFF) | ((high & 0xFFFF) << 16); setter.accept(value[0]); }
        });
    }

    addSyncedInt(() -> inputAmount, value -> inputAmount = value);
        addSyncedInt(() -> oxygenAmount, value -> oxygenAmount = value);
        addSyncedInt(() -> nitrogenAmount, value -> nitrogenAmount = value);
        addSyncedInt(() -> capacity, value -> capacity = value);
        addSyncedInt(() -> active, value -> active = value);
}
