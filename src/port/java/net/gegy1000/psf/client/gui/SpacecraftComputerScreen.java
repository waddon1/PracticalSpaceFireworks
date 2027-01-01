package net.gegy1000.psf.client.gui;

import net.gegy1000.psf.server.block.control.SpacecraftComputerMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** Shared directory and per-spacecraft module dashboard for computer and remote. */
public final class SpacecraftComputerScreen extends AbstractContainerScreen<SpacecraftComputerMenu> {
    private static final int PAGE_SIZE = 8;
    private int page;

    public SpacecraftComputerScreen(SpacecraftComputerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 300, 250);
        titleLabelX = 12;
        titleLabelY = 10;
        inventoryLabelY = 1000;
    }

    @Override
    protected void init() {
        super.init();
        if (menu.detailMode()) {
            buildDetailView();
        } else {
            buildDirectoryView();
        }
    }

    private void buildDirectoryView() {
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

        Button open = Button.builder(Component.translatable("gui.practicalspacefireworks.open_spacecraft"),
                widget -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 1025))
                .bounds(leftPos + 104, topPos + 222, 92, 18).build();
        addRenderableWidget(open);

        Button previous = Button.builder(Component.literal("< Previous"), widget -> {
            if (page > 0) {
                page--;
                rebuildWidgets();
            }
        }).bounds(leftPos + 8, topPos + 222, 88, 18).build();
        previous.active = page > 0;
        addRenderableWidget(previous);

        Button next = Button.builder(Component.literal("Next >"), widget -> {
            if (page + 1 < pageCount) {
                page++;
                rebuildWidgets();
            }
        }).bounds(leftPos + 204, topPos + 222, 88, 18).build();
        next.active = page + 1 < pageCount;
        addRenderableWidget(next);
    }

    private void buildDetailView() {
        if (menu.crafts().isEmpty()) return;
        SpacecraftComputerMenu.CraftEntry craft = menu.crafts().get(0);
        Button heading = Button.builder(Component.literal(craft.name() + "  [" + craft.dimensionLabel() + "]"),
                widget -> {}).bounds(leftPos + 8, topPos + 8, 284, 20).build();
        heading.active = false;
        addRenderableWidget(heading);

        if (craft.lasers().isEmpty()) {
            Button noLasers = Button.builder(Component.translatable("gui.practicalspacefireworks.no_laser_installed"),
                    widget -> {}).bounds(leftPos + 14, topPos + 42, 272, 20).build();
            noLasers.active = false;
            addRenderableWidget(noLasers);
        } else {
            int visible = Math.min(craft.lasers().size(), 7);
            for (int index = 0; index < visible; index++) {
                final int laserIndex = index;
                SpacecraftComputerMenu.LaserEntry laser = craft.lasers().get(index);
                String selected = menu.selectedLaserIndex() == index ? "> " : "";
                String state = laser.active() ? "ACTIVE" : "IDLE";
                String label = selected + "Laser " + (index + 1) + " @ "
                        + laser.relativePosition().getX() + "," + laser.relativePosition().getY() + ","
                        + laser.relativePosition().getZ() + "  " + laser.strength().name() + "  " + state
                        + "  " + laser.storedCharge() + "/" + laser.requiredEnergy();
                Button button = Button.builder(Component.literal(label),
                        widget -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 512 + laserIndex))
                        .bounds(leftPos + 14, topPos + 36 + index * 20, 272, 18).build();
                addRenderableWidget(button);
            }
        }

        Button low = Button.builder(Component.literal("LOW"),
                widget -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 2048))
                .bounds(leftPos + 14, topPos + 184, 64, 18).build();
        Button normal = Button.builder(Component.literal("NORMAL"),
                widget -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 2049))
                .bounds(leftPos + 84, topPos + 184, 72, 18).build();
        Button high = Button.builder(Component.literal("HIGH"),
                widget -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 2050))
                .bounds(leftPos + 162, topPos + 184, 64, 18).build();
        Button cancel = Button.builder(Component.translatable("gui.practicalspacefireworks.cancel_laser"),
                widget -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 2051))
                .bounds(leftPos + 232, topPos + 184, 56, 18).build();
        addRenderableWidget(low);
        addRenderableWidget(normal);
        addRenderableWidget(high);
        addRenderableWidget(cancel);

        Button bind = Button.builder(Component.translatable("gui.practicalspacefireworks.bind_remote"),
                widget -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 1024))
                .bounds(leftPos + 14, topPos + 222, 272, 18).build();
        addRenderableWidget(bind);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics) {
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xF0182028);
        graphics.fill(leftPos + 1, topPos + 1, leftPos + imageWidth - 1, topPos + imageHeight - 1, 0xF0283540);
        graphics.fill(leftPos + 8, topPos + 32, leftPos + imageWidth - 8, topPos + 33, 0xFF5C879A);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics) {
        // Directory and module labels are rendered by native buttons.
    }
}
