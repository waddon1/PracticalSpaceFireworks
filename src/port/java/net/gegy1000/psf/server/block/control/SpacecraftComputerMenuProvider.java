package net.gegy1000.psf.server.block.control;

import net.gegy1000.psf.server.spacecraft.OrbitingSpacecraftData;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.neoforged.neoforge.common.extensions.IMenuProviderExtension;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Builds a server-authoritative snapshot of spacecraft across all dimensions. */
public final class SpacecraftComputerMenuProvider implements MenuProvider, IMenuProviderExtension {
    private final List<SpacecraftComputerMenu.CraftEntry> crafts;

    public SpacecraftComputerMenuProvider(ServerLevel openedFrom) {
        this.crafts = collectCrafts(openedFrom);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("gui.practicalspacefireworks.spacecraft_computer");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new SpacecraftComputerMenu(containerId, inventory, crafts);
    }

    private static List<SpacecraftComputerMenu.CraftEntry> collectCrafts(ServerLevel openedFrom) {
        List<SpacecraftComputerMenu.CraftEntry> result = new ArrayList<>();
        for (ServerLevel level : openedFrom.getServer().getAllLevels()) {
            OrbitingSpacecraftData data = level.getDataStorage().get(OrbitingSpacecraftData.TYPE);
            if (data == null) continue;
            String dimension = level.dimension().toString();
            int separator = dimension.lastIndexOf('/');
            String dimensionLabel = separator >= 0 ? dimension.substring(separator + 1).replace("]", "").trim() : dimension;
            for (OrbitingSpacecraftData.CraftInfo craft : data.crafts()) {
                int componentCount = craft.snapshot().getListOrEmpty("parts").size();
                result.add(new SpacecraftComputerMenu.CraftEntry(
                        craft.id(), craft.name(), dimension, dimensionLabel, componentCount));
            }
        }
        result.sort(Comparator.comparing(SpacecraftComputerMenu.CraftEntry::name,
                String.CASE_INSENSITIVE_ORDER));
        return List.copyOf(result);
    }

    @Override
    public void writeClientSideData(ServerPlayer player, AbstractContainerMenu menu,
                                    RegistryFriendlyByteBuf buffer) {
        buffer.writeVarInt(crafts.size());
        for (SpacecraftComputerMenu.CraftEntry craft : crafts) {
            buffer.writeUUID(craft.id());
            buffer.writeUtf(craft.name(), 128);
            buffer.writeUtf(craft.dimension(), 256);
            buffer.writeUtf(craft.dimensionLabel(), 256);
            buffer.writeVarInt(craft.componentCount());
        }
    }
}
