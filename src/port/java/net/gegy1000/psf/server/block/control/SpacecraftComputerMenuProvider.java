package net.gegy1000.psf.server.block.control;

import net.gegy1000.psf.server.spacecraft.OrbitingSpacecraftData;
import net.minecraft.core.BlockPos;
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
import java.util.UUID;

/** Builds server-authoritative spacecraft and module snapshots for the control UI. */
public final class SpacecraftComputerMenuProvider implements MenuProvider, IMenuProviderExtension {
    private final List<SpacecraftComputerMenu.CraftEntry> crafts;
    private final boolean detailMode;

    public SpacecraftComputerMenuProvider(ServerLevel openedFrom) {
        this(openedFrom, null);
    }

    public SpacecraftComputerMenuProvider(ServerLevel openedFrom, UUID onlyCraft) {
        this.detailMode = onlyCraft != null;
        this.crafts = collectCrafts(openedFrom, onlyCraft);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("gui.practicalspacefireworks.spacecraft_computer", crafts.size());
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new SpacecraftComputerMenu(containerId, inventory, crafts, detailMode);
    }

    private static List<SpacecraftComputerMenu.CraftEntry> collectCrafts(ServerLevel openedFrom, UUID onlyCraft) {
        List<SpacecraftComputerMenu.CraftEntry> result = new ArrayList<>();
        for (ServerLevel level : openedFrom.getServer().getAllLevels()) {
            OrbitingSpacecraftData data = level.getDataStorage().get(OrbitingSpacecraftData.TYPE);
            if (data == null) continue;
            String dimension = level.dimension().toString();
            int separator = dimension.lastIndexOf('/');
            String dimensionLabel = separator >= 0
                    ? dimension.substring(separator + 1).replace("]", "").trim() : dimension;
            for (OrbitingSpacecraftData.CraftInfo craft : data.crafts()) {
                if (onlyCraft != null && !onlyCraft.equals(craft.id())) continue;
                int componentCount = craft.snapshot().getListOrEmpty("parts").size();
                List<SpacecraftComputerMenu.LaserEntry> lasers = data.lasers(level, craft.id()).stream()
                        .map(laser -> new SpacecraftComputerMenu.LaserEntry(
                                laser.relativePosition(), laser.strength(), laser.active(),
                                laser.storedCharge(), laser.requiredEnergy(), laser.fireTicks(), laser.target()))
                        .toList();
                result.add(new SpacecraftComputerMenu.CraftEntry(
                        craft.id(), craft.name(), dimension, dimensionLabel, componentCount, lasers));
            }
        }
        result.sort(Comparator.comparing(SpacecraftComputerMenu.CraftEntry::name,
                String.CASE_INSENSITIVE_ORDER));
        return List.copyOf(result);
    }

    @Override
    public void writeClientSideData(ServerPlayer player, AbstractContainerMenu menu,
                                    RegistryFriendlyByteBuf buffer) {
        buffer.writeBoolean(detailMode);
        buffer.writeVarInt(crafts.size());
        for (SpacecraftComputerMenu.CraftEntry craft : crafts) {
            buffer.writeUUID(craft.id());
            buffer.writeUtf(craft.name(), 128);
            buffer.writeUtf(craft.dimension(), 256);
            buffer.writeUtf(craft.dimensionLabel(), 256);
            buffer.writeVarInt(craft.componentCount());
            buffer.writeVarInt(craft.lasers().size());
            for (SpacecraftComputerMenu.LaserEntry laser : craft.lasers()) {
                BlockPos.STREAM_CODEC.encode(buffer, laser.relativePosition());
                buffer.writeVarInt(laser.strength().ordinal());
                buffer.writeBoolean(laser.active());
                buffer.writeVarInt(laser.storedCharge());
                buffer.writeVarInt(laser.requiredEnergy());
                buffer.writeVarInt(laser.fireTicks());
                buffer.writeBoolean(laser.target() != null);
                if (laser.target() != null) BlockPos.STREAM_CODEC.encode(buffer, laser.target());
            }
        }
    }
}
