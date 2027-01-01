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
        if (visible == 0) {
            Button empty = Button.builder(Component.translatable("gui.practicalspacefireworks.no_spacecraft"),
                    widget -> {}).bounds(leftPos + 14, topPos + 42, 272, 20).build();
            empty.active = false;
            addRenderableWidget(empty);
        }
        for (int index = 0; index < visible; index++) {
            final int craftIndex = index;
            int y = topPos + 42 + index * 18;
            SpacecraftComputerMenu.CraftEntry craft = menu.crafts().get(index);
            String label = craft.name() + "  [" + craft.dimensionLabel() + "]";
            Button button = Button.builder(Component.literal(label),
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
        // All directory text is rendered by native buttons; the background stays deliberately minimal.
    }
}
