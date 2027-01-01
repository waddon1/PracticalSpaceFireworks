package net.gegy1000.psf.server.block.control;

import net.gegy1000.psf.server.init.PSFMenuTypes;
import net.gegy1000.psf.server.item.ItemSpacecraftRemote;
import net.gegy1000.psf.server.spacecraft.OrbitingSpacecraftData;
import net.gegy1000.psf.server.spacecraft.SpaceLaserRuntime;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Shared directory and per-spacecraft module dashboard. */
public final class SpacecraftComputerMenu extends AbstractContainerMenu {
    private final List<CraftEntry> crafts;
    private final boolean detailMode;
    private int selectedIndex = -1;
    private int selectedLaserIndex = -1;

    public SpacecraftComputerMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        super(PSFMenuTypes.SPACECRAFT_COMPUTER.get(), containerId);
        detailMode = buffer.readBoolean();
        int count = Math.clamp(buffer.readVarInt(), 0, 256);
        List<CraftEntry> entries = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            UUID id = buffer.readUUID();
            String name = buffer.readUtf(128);
            String dimension = buffer.readUtf(256);
            String dimensionLabel = buffer.readUtf(256);
            int componentCount = buffer.readVarInt();
            int laserCount = Math.clamp(buffer.readVarInt(), 0, 128);
            List<LaserEntry> lasers = new ArrayList<>(laserCount);
            for (int laser = 0; laser < laserCount; laser++) {
                BlockPos position = BlockPos.STREAM_CODEC.decode(buffer);
                int strengthId = buffer.readVarInt();
                SpaceLaserRuntime.Strength[] strengths = SpaceLaserRuntime.Strength.values();
                if (strengthId < 0 || strengthId >= strengths.length) {
                    throw new IllegalArgumentException("Unknown laser strength " + strengthId);
                }
                boolean active = buffer.readBoolean();
                int charge = buffer.readVarInt();
                int required = buffer.readVarInt();
                int fireTicks = buffer.readVarInt();
                BlockPos target = buffer.readBoolean() ? BlockPos.STREAM_CODEC.decode(buffer) : null;
                lasers.add(new LaserEntry(position, strengths[strengthId], active, charge, required, fireTicks, target));
            }
            entries.add(new CraftEntry(id, name, dimension, dimensionLabel, componentCount, lasers));
        }
        crafts = new ArrayList<>(entries);
        if (detailMode && !crafts.isEmpty()) {
            selectedIndex = 0;
            if (!crafts.get(0).lasers().isEmpty()) selectedLaserIndex = 0;
        }
        addSelectionDataSlots();
    }

    public SpacecraftComputerMenu(int containerId, Inventory inventory,
                                  List<CraftEntry> crafts, boolean detailMode) {
        super(PSFMenuTypes.SPACECRAFT_COMPUTER.get(), containerId);
        this.crafts = new ArrayList<>(crafts);
        this.detailMode = detailMode;
        if (detailMode && !crafts.isEmpty()) {
            selectedIndex = 0;
            if (!crafts.get(0).lasers().isEmpty()) selectedLaserIndex = 0;
        }
        addSelectionDataSlots();
    }

    private void addSelectionDataSlots() {
        addDataSlot(new DataSlot() {
            @Override public int get() { return selectedIndex + 1; }
            @Override public void set(int value) { selectedIndex = value - 1; }
        });
        addDataSlot(new DataSlot() {
            @Override public int get() { return selectedLaserIndex + 1; }
            @Override public void set(int value) { selectedLaserIndex = value - 1; }
        });
    }

    public List<CraftEntry> crafts() { return List.copyOf(crafts); }
    public boolean detailMode() { return detailMode; }
    public int selectedIndex() { return selectedIndex; }
    public int selectedLaserIndex() { return selectedLaserIndex; }

    @Override
    public boolean clickMenuButton(Player player, int buttonId) {
        if (buttonId == 1024) return bindRemote(player);
        if (buttonId == 1025) return openSelectedCraft(player);
        if (buttonId >= 512 && buttonId < 640) {
            if (!detailMode || crafts.isEmpty()) return false;
            int index = buttonId - 512;
            if (index >= crafts.get(0).lasers().size()) return false;
            selectedLaserIndex = index;
            return true;
        }
        if (buttonId >= 2048 && buttonId <= 2050) {
            return setSelectedLaserStrength(player, SpaceLaserRuntime.Strength.values()[buttonId - 2048]);
        }
        if (buttonId == 2051) return cancelSelectedLaser(player);
        if (buttonId < 0 || buttonId >= crafts.size()) return false;
        selectedIndex = buttonId;
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.sendSystemMessage(Component.translatable(
                    "message.practicalspacefireworks.spacecraft_selected", crafts.get(buttonId).name()));
        }
        return true;
    }

    private boolean bindRemote(Player player) {
        CraftEntry craft = selectedCraft();
        if (craft == null) return false;
        BlockPos laserPosition = selectedLaser();
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (ItemSpacecraftRemote.bind(stack, craft.id(), craft.dimension(), laserPosition)) {
                if (player instanceof ServerPlayer serverPlayer) {
                    serverPlayer.sendSystemMessage(Component.translatable(
                            "message.practicalspacefireworks.remote_bound", craft.name()));
                }
                return true;
            }
        }
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.sendSystemMessage(Component.translatable("message.practicalspacefireworks.remote_missing"));
        }
        return false;
    }

    private boolean openSelectedCraft(Player player) {
        CraftEntry craft = selectedCraft();
        if (craft == null || !(player instanceof ServerPlayer serverPlayer)) return false;
        ServerLevel level = findLevel(serverPlayer, craft.dimension());
        if (level == null) return false;
        serverPlayer.openMenu(new SpacecraftComputerMenuProvider(level, craft.id()));
        return true;
    }

    private boolean setSelectedLaserStrength(Player player, SpaceLaserRuntime.Strength strength) {
        CraftEntry craft = selectedCraft();
        BlockPos laserPosition = selectedLaser();
        if (craft == null || laserPosition == null || !(player instanceof ServerPlayer serverPlayer)) return false;
        ServerLevel level = findLevel(serverPlayer, craft.dimension());
        if (level == null) return false;
        OrbitingSpacecraftData data = level.getDataStorage().get(OrbitingSpacecraftData.TYPE);
        if (data == null || !data.setLaserStrength(level, craft.id(), laserPosition, strength)) return false;
        updateSelectedLaser(old -> new LaserEntry(old.relativePosition(), strength, old.active(),
                old.storedCharge(), strength.requiredEnergy(), old.fireTicks(), old.target()));
        serverPlayer.sendSystemMessage(Component.translatable("message.practicalspacefireworks.laser_strength",
                strength.name()));
        return true;
    }

    private boolean cancelSelectedLaser(Player player) {
        CraftEntry craft = selectedCraft();
        BlockPos laserPosition = selectedLaser();
        if (craft == null || laserPosition == null || !(player instanceof ServerPlayer serverPlayer)) return false;
        ServerLevel level = findLevel(serverPlayer, craft.dimension());
        if (level == null) return false;
        OrbitingSpacecraftData data = level.getDataStorage().get(OrbitingSpacecraftData.TYPE);
        if (data == null || !data.cancelLaser(level, craft.id(), laserPosition)) return false;
        updateSelectedLaser(old -> new LaserEntry(old.relativePosition(), old.strength(), false,
                0, old.requiredEnergy(), 0, null));
        serverPlayer.sendSystemMessage(Component.translatable("message.practicalspacefireworks.laser_cancelled"));
        return true;
    }

    private void updateSelectedLaser(java.util.function.UnaryOperator<LaserEntry> update) {
        CraftEntry craft = selectedCraft();
        if (craft == null || selectedLaserIndex < 0 || selectedLaserIndex >= craft.lasers().size()) return;
        List<LaserEntry> lasers = new ArrayList<>(craft.lasers());
        lasers.set(selectedLaserIndex, update.apply(lasers.get(selectedLaserIndex)));
        crafts.set(selectedIndex, craft.withLasers(lasers));
    }

    private CraftEntry selectedCraft() {
        return selectedIndex < 0 || selectedIndex >= crafts.size() ? null : crafts.get(selectedIndex);
    }

    private BlockPos selectedLaser() {
        CraftEntry craft = selectedCraft();
        return craft == null || selectedLaserIndex < 0 || selectedLaserIndex >= craft.lasers().size()
                ? null : craft.lasers().get(selectedLaserIndex).relativePosition();
    }

    private static ServerLevel findLevel(ServerPlayer player, String dimension) {
        for (ServerLevel level : player.level().getServer().getAllLevels()) {
            if (level.dimension().toString().equals(dimension)) return level;
        }
        return null;
    }

    @Override public boolean stillValid(Player player) { return true; }
    @Override public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }

    public record CraftEntry(UUID id, String name, String dimension, String dimensionLabel,
                             int componentCount, List<LaserEntry> lasers) {
        public CraftEntry {
            lasers = List.copyOf(lasers);
        }
        public CraftEntry withLasers(List<LaserEntry> updated) {
            return new CraftEntry(id, name, dimension, dimensionLabel, componentCount, updated);
        }
    }

    public record LaserEntry(BlockPos relativePosition, SpaceLaserRuntime.Strength strength,
                             boolean active, int storedCharge, int requiredEnergy,
                             int fireTicks, BlockPos target) {
        public LaserEntry {
            relativePosition = relativePosition.immutable();
            target = target == null ? null : target.immutable();
        }
    }
}
