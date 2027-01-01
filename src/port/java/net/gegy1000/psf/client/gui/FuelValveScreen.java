package net.gegy1000.psf.client.gui;

import net.gegy1000.psf.server.block.valve.FuelValveMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;

import java.util.List;

public final class FuelValveScreen extends AbstractContainerScreen<FuelValveMenu> {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("psf", "textures/gui/fuel_valve.png");\n    private static final int TEXTURE_WIDTH = 256;\n    private static final int TEXTURE_HEIGHT = 256;\n    private static final int TANK_X = 61;
    private static final int TANK_Y = 13;
    private static final int TANK_WIDTH = 20;
    private static final int TANK_HEIGHT = 63;

    public FuelValveScreen(FuelValveMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 176, 166);
        this.titleLabelX = 8;
        this.titleLabelY = 5;
        this.inventoryLabelX = 8;
        this.inventoryLabelY = 72;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics) {
        graphics.blit(TEXTURE, leftPos, topPos, leftPos + imageWidth, topPos + imageHeight,
                0.0F, imageWidth / (float) TEXTURE_WIDTH,
                0.0F, imageHeight / (float) TEXTURE_HEIGHT);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics) {
        super.extractLabels(graphics);
        drawGauge(graphics, TANK_X, TANK_Y, menu.keroseneAmount(),
                menu.keroseneCapacity(), 0xFFE5A52B, "fluid.psf.kerosene");
        drawGauge(graphics, 91, TANK_Y, menu.oxygenAmount(),
                menu.oxygenCapacity(), 0xFF70D8F2, "fluid.psf.liquid_oxygen");
    }

    private void drawGauge(GuiGraphicsExtractor graphics, int x, int y,
                           int amount, int capacity, int fluidColor, String fluidName) {
        int left = x;
        int top = y;
        int absoluteLeft = leftPos + x;
        int absoluteTop = topPos + y;
        graphics.fill(left, top, left + TANK_WIDTH, top + TANK_HEIGHT, 0xFF20252A);
        int fillHeight = capacity <= 0 ? 0
                : (int) Math.round(TANK_HEIGHT * Math.min(1.0D, amount / (double) capacity));
        if (fillHeight > 0) {
            graphics.fill(left + 1, top + TANK_HEIGHT - fillHeight,
                    left + TANK_WIDTH - 1, top + TANK_HEIGHT - 1, fluidColor);
        }

        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        if (mouseX >= absoluteLeft && mouseX <= absoluteLeft + TANK_WIDTH
                && mouseY >= absoluteTop && mouseY <= absoluteTop + TANK_HEIGHT) {
            float percentage = capacity <= 0 ? 0.0F : amount * 100.0F / capacity;
            graphics.setTooltipForNextFrame(font, List.of(
                    Component.translatable(fluidName).getVisualOrderText(),
                    Component.literal(amount + " / " + capacity + " mB").getVisualOrderText(),
                    Component.literal(String.format(java.util.Locale.ROOT, "%.1f%%", percentage)).getVisualOrderText()
            ), mouseX, mouseY);
        }
    }
}
