package net.gegy1000.psf.server.block.control;

import net.gegy1000.psf.server.init.PSFMenuTypes;
import net.gegy1000.psf.server.network.TerrainScanPayload;
import net.gegy1000.psf.server.network.CraftPreviewPayload;
import net.gegy1000.psf.server.spacecraft.OrbitingSpacecraftData;
import net.gegy1000.psf.server.spacecraft.SpacecraftSnapshot;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.item.ItemStack;
import net.gegy1000.psf.server.item.ItemSpacecraftRemote;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Shared control-terminal menu; the list is snapshotted by the logical server. */
public final class SpacecraftComputerMenu extends AbstractContainerMenu {
    private final List<CraftEntry> crafts;
    private int selectedIndex = -1;

    public SpacecraftComputerMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        super(PSFMenuTypes.SPACECRAFT_COMPUTER.get(), containerId);
        int count = Math.clamp(buffer.readVarInt(), 0, 256);
        List<CraftEntry> entries = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            entries.add(new CraftEntry(buffer.readUUID(), buffer.readUtf(128),
                    buffer.readUtf(256), buffer.readUtf(256), buffer.readVarInt()));
        }
        crafts = List.copyOf(entries);
        addDataSlot(new DataSlot() {
            @Override public int get() { return selectedIndex + 1; }
            @Override public void set(int value) { selectedIndex = value - 1; }
        });
    }

    public SpacecraftComputerMenu(int containerId, Inventory inventory, List<CraftEntry> crafts) {
        super(PSFMenuTypes.SPACECRAFT_COMPUTER.get(), containerId);
        this.crafts = List.copyOf(crafts);
        addDataSlot(new DataSlot() {
            @Override public int get() { return selectedIndex + 1; }
            @Override public void set(int value) { selectedIndex = value - 1; }
        });
    }

    public List<CraftEntry> crafts() { return crafts; }
    public int selectedIndex() { return selectedIndex; }

    @Override
    public boolean clickMenuButton(Player player, int buttonId) {
        if (buttonId == 1024) {
            if (selectedIndex < 0 || selectedIndex >= crafts.size()) return false;
            CraftEntry selected = crafts.get(selectedIndex);
            for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
                ItemStack stack = player.getInventory().getItem(slot);
                if (ItemSpacecraftRemote.bind(stack, selected.id(), selected.dimension())) {
                    if (player instanceof ServerPlayer serverPlayer) {
                        serverPlayer.sendSystemMessage(Component.translatable(
                                "message.practicalspacefireworks.remote_bound", selected.name()));
                    }
                    return true;
                }
            }
            if (player instanceof ServerPlayer serverPlayer) {
                serverPlayer.sendSystemMessage(Component.translatable(
                        "message.practicalspacefireworks.remote_missing"));
            }
            return false;
        }
        if (buttonId < 0 || buttonId >= crafts.size()) return false;
        selectedIndex = buttonId;
        if (player instanceof ServerPlayer serverPlayer) {
            CraftEntry selected = crafts.get(buttonId);
            serverPlayer.sendSystemMessage(Component.translatable(
                    "message.practicalspacefireworks.spacecraft_selected", selected.name()));
            ResourceKey<net.minecraft.world.level.Level> dimension =
                    ResourceKey.create(Registries.DIMENSION, Identifier.parse(selected.dimension()));
            var targetLevel = serverPlayer.level().getServer().getLevel(dimension);
            if (targetLevel == null) {
                PacketDistributor.sendToPlayer(serverPlayer, TerrainScanPayload.empty(selected.id()));
                PacketDistributor.sendToPlayer(serverPlayer, CraftPreviewPayload.empty(selected.id()));
                return true;
            }
            OrbitingSpacecraftData data = targetLevel.getDataStorage().get(OrbitingSpacecraftData.TYPE);
            if (data == null) {
                PacketDistributor.sendToPlayer(serverPlayer, TerrainScanPayload.empty(selected.id()));
                PacketDistributor.sendToPlayer(serverPlayer, CraftPreviewPayload.empty(selected.id()));
                return true;
            }
            List<OrbitingSpacecraftData.TerrainScanInfo> scans = data.terrainScans(targetLevel, selected.id());
            try {
                TerrainScanPayload payload = scans.isEmpty()
                        ? TerrainScanPayload.empty(selected.id())
                        : TerrainScanPayload.from(selected.id(), scans.getFirst());
                PacketDistributor.sendToPlayer(serverPlayer, payload);
            } catch (RuntimeException exception) {
                net.gegy1000.psf.PracticalSpaceFireworks.LOGGER.error(
                        "Could not transfer terrain survey for spacecraft {}", selected.id(), exception);
                PacketDistributor.sendToPlayer(serverPlayer, TerrainScanPayload.empty(selected.id()));
            }
            try {
                var craftInfo = data.find(selected.id());
                if (craftInfo.isEmpty()) {
                    PacketDistributor.sendToPlayer(serverPlayer, CraftPreviewPayload.empty(selected.id()));
                } else {
                    SpacecraftSnapshot snapshot = SpacecraftSnapshot.load(
                            craftInfo.get().snapshot(), targetLevel.registryAccess());
                    PacketDistributor.sendToPlayer(serverPlayer,
                            CraftPreviewPayload.from(selected.id(), snapshot.parts()));
                }
            } catch (RuntimeException exception) {
                net.gegy1000.psf.PracticalSpaceFireworks.LOGGER.error(
                        "Could not transfer visual spacecraft model {}", selected.id(), exception);
                PacketDistributor.sendToPlayer(serverPlayer, CraftPreviewPayload.empty(selected.id()));
            }
        }
        return true;
    }

    @Override public boolean stillValid(Player player) { return true; }
    @Override public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }

    public record CraftEntry(UUID id, String name, String dimension, String dimensionLabel, int componentCount) {}
}
