package net.gegy1000.psf.server.block.production;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.extensions.IMenuProviderExtension;

public final class AirCompressorMenuProvider implements MenuProvider, IMenuProviderExtension {
    private final Level level;
    private final BlockPos position;

    public AirCompressorMenuProvider(Level level, BlockPos position) {
        this.level = level;
        this.position = position.immutable();
    }

    @Override public Component getDisplayName() {
        return Component.translatable("gui.psf.aircompressormenu");
    }

    @Override public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new AirCompressorMenu(containerId, inventory, level, position);
    }

    @Override public void writeClientSideData(ServerPlayer player, AbstractContainerMenu menu,
                                              RegistryFriendlyByteBuf buffer) {
        buffer.writeBlockPos(position);
    }
}
