package net.gegy1000.psf.client.gui;

import net.gegy1000.psf.server.block.control.SpacecraftComputerMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.util.ArrayList;
import java.util.List;

/** Compact directory for selecting spacecraft registered in any dimension. */
public final class SpacecraftComputerScreen extends AbstractContainerScreen<SpacecraftComputerMenu> {
    private final List<Button> craftButtons = new ArrayList<>();

    public SpacecraftComputerScreen(SpacecraftComputerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 300, 220);
        titleLabelX = 12;
        titleLabelY = 10;
        inventoryLabelX = 12;
        inventoryLabelY = 198;
    }

    @Override
    protected void init() {
        super.init();
        craftButtons.clear();
        int visible = Math.min(menu.crafts().size(), 8);
        for (int index = 0; index < visible; index++) {
            final int craftIndex = index;
            int y = topPos + 42 + index * 18;
            Button button = Button.builder(Component.literal(menu.crafts().get(index).name()),
                    widget -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, craftIndex))
                    .bounds(leftPos + 14, y, 178, 16).build();
            craftButtons.add(addRenderableWidget(button));
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics) {
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xF0182028);
        graphics.fill(leftPos + 1, topPos + 1, leftPos + imageWidth - 1, topPos + imageHeight - 1, 0xF0283540);
        graphics.fill(leftPos + 8, topPos + 30, leftPos + imageWidth - 8, topPos + 31, 0xFF5C879A);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics) {
        graphics.drawString(font, title, 12, 10, 0xFFEAF4F8, false);
        graphics.drawString(font, Component.translatable("gui.practicalspacefireworks.spacecraft_count",
                menu.crafts().size()), 204, 34, 0xFF9CB8C7, false);
        if (menu.crafts().isEmpty()) {
            graphics.drawString(font, Component.translatable("gui.practicalspacefireworks.no_spacecraft"),
                    18, 48, 0xFFB7C6CF, false);
        } else {
            int selected = menu.selectedIndex();
            if (selected >= 0 && selected < menu.crafts().size()) {
                SpacecraftComputerMenu.CraftEntry craft = menu.crafts().get(selected);
                graphics.fill(198, 46, 286, 128, 0xFF17232C);
                graphics.drawString(font, craft.name(), 204, 54, 0xFFEAF4F8, false);
                graphics.drawString(font, craft.dimensionLabel(), 204, 70, 0xFF9CB8C7, false);
                graphics.drawString(font, Component.translatable("gui.practicalspacefireworks.component_count",
                        craft.componentCount()), 204, 86, 0xFFB7C6CF, false);
                graphics.drawString(font, Component.literal(craft.id().toString().substring(0, 8)),
                        204, 102, 0xFF7895A4, false);
            }
            for (int index = 0; index < Math.min(menu.crafts().size(), 8); index++) {
                SpacecraftComputerMenu.CraftEntry craft = menu.crafts().get(index);
                int y = 46 + index * 18;
                graphics.drawString(font, craft.dimensionLabel(), 202, y + 4, 0xFF9CB8C7, false);
            }
            if (menu.crafts().size() > 8) {
                graphics.drawString(font, Component.translatable("gui.practicalspacefireworks.more_spacecraft",
                        menu.crafts().size() - 8), 18, 190, 0xFF9CB8C7, false);
            }
        }
    }
}
