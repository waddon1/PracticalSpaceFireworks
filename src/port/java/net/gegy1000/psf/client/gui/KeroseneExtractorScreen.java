package net.gegy1000.psf.client.gui;

import net.gegy1000.psf.server.block.production.KeroseneExtractorMenu;
import net.gegy1000.psf.server.block.production.KeroseneExtractorBlockEntity;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;

public final class KeroseneExtractorScreen extends AbstractContainerScreen<KeroseneExtractorMenu> {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
            "practicalspacefireworks", "textures/gui/kerosene_extractor.png");

    public KeroseneExtractorScreen(KeroseneExtractorMenu menu, Inventory inventory, Component title) {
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

        int amount = menu.keroseneAmount();
        int capacity = KeroseneExtractorBlockEntity.TANK_CAPACITY;
        int fillHeight = capacity <= 0 ? 0
                : (int) Math.round(59.0D * Math.min(1.0D, amount / (double) capacity));
        graphics.fill(116, 14, 144, 73, 0xFF20252A);
        if (fillHeight > 0) {
            graphics.fill(117, 72 - fillHeight, 143, 72, 0xFFE5A52B);
        }

        int total = menu.extractionAmount();
        int progress = total <= 0 ? 0
                : (int) Math.round(24.0D * Math.min(1.0D, menu.extractionTime() / (double) total));
        graphics.fill(82, 37, 106, 54, 0xFF30363B);
        if (progress > 0) graphics.fill(82, 37, 82 + progress, 54, 0xFFE5A52B);

        if (menu.active()) graphics.fill(50, 56, 64, 70, 0xFF55CC66);

        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        if (mouseX >= 116 && mouseX <= 144 && mouseY >= 14 && mouseY <= 73) {
            graphics.setTooltipForNextFrame(font, java.util.List.of(
                    Component.translatable("fluid.psf.kerosene").getVisualOrderText(),
                    Component.literal(amount + " / " + capacity + " mB").getVisualOrderText()
            ), mouseX, mouseY);
        }
    }
}
