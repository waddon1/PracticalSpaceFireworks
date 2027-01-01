package net.gegy1000.psf.client.gui;

import net.gegy1000.psf.server.block.control.SpacecraftComputerMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** Shared directory for the central computer and the bound handheld remote. */
public final class SpacecraftComputerScreen extends AbstractContainerScreen<SpacecraftComputerMenu> {
    private static final int PAGE_SIZE = 8;
    private int page;

    public SpacecraftComputerScreen(SpacecraftComputerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 300, 220);
        titleLabelX = 12;
        titleLabelY = 10;
        inventoryLabelY = 1000;
    }

    @Override
    protected void init() {
        super.init();
        Button heading = Button.builder(
                Component.translatable("gui.practicalspacefireworks.spacecraft_computer",
                        menu.crafts().size()), widget -> {})
                .bounds(leftPos + 8, topPos + 8, 284, 20).build();
        heading.active = false;
        addRenderableWidget(heading);

        int pageCount = Math.max(1, (menu.crafts().size() + PAGE_SIZE - 1) / PAGE_SIZE);
        page = Math.max(0, Math.min(page, pageCount - 1));
        int start = page * PAGE_SIZE;
        int end = Math.min(menu.crafts().size(), start + PAGE_SIZE);
        if (start == end) {
            Button empty = Button.builder(Component.translatable("gui.practicalspacefireworks.no_spacecraft"),
                    widget -> {}).bounds(leftPos + 14, topPos + 42, 272, 20).build();
            empty.active = false;
            addRenderableWidget(empty);
        }

        for (int index = start; index < end; index++) {
            final int craftIndex = index;
            SpacecraftComputerMenu.CraftEntry craft = menu.crafts().get(index);
            String label = craft.name() + "  [" + craft.dimensionLabel() + "]";
            Button button = Button.builder(Component.literal(label),
                    widget -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, craftIndex))
                    .bounds(leftPos + 14, topPos + 36 + (index - start) * 18, 272, 16).build();
            addRenderableWidget(button);
        }

        Button bind = Button.builder(Component.translatable("gui.practicalspacefireworks.bind_remote"),
                widget -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 1024))
                .bounds(leftPos + 104, topPos + 192, 92, 18).build();
        addRenderableWidget(bind);

        Button previous = Button.builder(Component.literal("< Previous"), widget -> {
            if (page > 0) {
                page--;
                rebuildWidgets();
            }
        }).bounds(leftPos + 8, topPos + 192, 88, 18).build();
        previous.active = page > 0;
        addRenderableWidget(previous);

        Button next = Button.builder(Component.literal("Next >"), widget -> {
            if (page + 1 < pageCount) {
                page++;
                rebuildWidgets();
            }
        }).bounds(leftPos + 204, topPos + 192, 88, 18).build();
        next.active = page + 1 < pageCount;
        addRenderableWidget(next);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics) {
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xF0182028);
        graphics.fill(leftPos + 1, topPos + 1, leftPos + imageWidth - 1, topPos + imageHeight - 1, 0xF0283540);
        graphics.fill(leftPos + 8, topPos + 32, leftPos + imageWidth - 8, topPos + 33, 0xFF5C879A);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics) {
        // Directory labels are rendered by native buttons.
    }
}
