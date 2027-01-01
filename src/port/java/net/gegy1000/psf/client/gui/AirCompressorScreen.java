package net.gegy1000.psf.client.gui;

import net.gegy1000.psf.server.block.production.AirCompressorMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;

public final class AirCompressorScreen extends AbstractContainerScreen<AirCompressorMenu> {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
            "practicalspacefireworks", "textures/gui/air_compressor.png");

    public AirCompressorScreen(AirCompressorMenu menu, Inventory inventory, Component title) {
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
        drawTank(graphics, 52, 14, menu.inputAmount(), 1000, 0xFF8BD5F5);
        drawTank(graphics, 106, 14, menu.outputAmount(), 1000, 0xFFB8DDF0);
        if (menu.active()) {
            graphics.fill(72, 31, 105, 64, 0x6655CC66);
        }
    }

    private void drawTank(GuiGraphicsExtractor graphics, int x, int y, int amount, int capacity, int color) {
        int height = capacity <= 0 ? 0 : (int) (63.0D * Math.min(1.0D, amount / (double) capacity));
        graphics.fill(x, y, x + 16, y + 63, 0xAA20252A);
        if (height > 0) graphics.fill(x + 1, y + 62 - height, x + 15, y + 62, color);
    }
}
