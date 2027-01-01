package net.gegy1000.psf.client.gui;

import net.gegy1000.psf.server.block.production.AirSeparatorMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;

public final class AirSeparatorScreen extends AbstractContainerScreen<AirSeparatorMenu> {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
            "practicalspacefireworks", "textures/gui/air_separator.png");

    public AirSeparatorScreen(AirSeparatorMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 176, 166);
        titleLabelX = 8;
        titleLabelY = 5;
        inventoryLabelX = 8;
        inventoryLabelY = 72;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics) {
        graphics.blit(TEXTURE, leftPos, topPos, leftPos + imageWidth, topPos + imageHeight,
                0.0F, imageWidth / 256.0F, 0.0F, imageHeight / 256.0F);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics) {
        super.extractLabels(graphics);
        int capacity = menu.capacity();
        drawTank(graphics, 79, 14, menu.inputAmount(), capacity, 0xFF8BD5F5);
        drawTank(graphics, 34, 14, menu.nitrogenAmount(), capacity, 0xFFB7E7F7);
        drawTank(graphics, 124, 14, menu.oxygenAmount(), capacity, 0xFF8FCFF2);
        if (menu.active()) graphics.fill(65, 29, 111, 59, 0x6655CC66);
    }

    private void drawTank(GuiGraphicsExtractor graphics, int x, int y, int amount, int capacity, int color) {
        int height = capacity <= 0 ? 0 : (int) (63.0D * Math.min(1.0D, amount / (double) capacity));
        graphics.fill(x, y, x + 16, y + 63, 0xAA20252A);
        if (height > 0) graphics.fill(x + 1, y + 62 - height, x + 15, y + 62, color);
    }
}
