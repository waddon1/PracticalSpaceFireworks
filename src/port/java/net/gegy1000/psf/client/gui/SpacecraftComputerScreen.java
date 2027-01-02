package net.gegy1000.psf.client.gui;

import net.gegy1000.psf.client.TerrainScanClientState;
import net.gegy1000.psf.client.CraftPreviewClientState;
import net.gegy1000.psf.client.WeatherScanClientState;
import net.gegy1000.psf.client.render.terrain.TerrainScanPreviewRenderState;
import net.gegy1000.psf.server.block.control.SpacecraftComputerMenu;
import net.gegy1000.psf.server.network.WeatherScanPayload;
import net.gegy1000.psf.server.network.RenameSpacecraftPayload;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** Shared directory and terrain-preview view for the control terminal and remote. */
public final class SpacecraftComputerScreen extends AbstractContainerScreen<SpacecraftComputerMenu> {
    private static final int PAGE_SIZE = 7;
    private static final int PREVIEW_X = 160;
    private static final int PREVIEW_Y = 36;
    private static final int PREVIEW_WIDTH = 148;
    private static final int PREVIEW_HEIGHT = 142;
    private int page;
    private int previewMode;
    private Button detectorEnabledButton;
    private Button detectorRangeDownButton;
    private Button detectorRangeValueButton;
    private Button detectorRangeUpButton;
    private Button detectorSelectButton;
    private Button recoverButton;
    private Button deorbitButton;
    private Button laserStrengthButton;
    private EditBox renameField;

    public SpacecraftComputerScreen(SpacecraftComputerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 320, 252);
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
                 .bounds(leftPos + 8, topPos + 8, 304, 20).build();
        heading.active = false;
        addRenderableWidget(heading);

        int pageCount = Math.max(1, (menu.crafts().size() + PAGE_SIZE - 1) / PAGE_SIZE);
        page = Math.max(0, Math.min(page, pageCount - 1));
        int start = page * PAGE_SIZE;
        int end = Math.min(menu.crafts().size(), start + PAGE_SIZE);
        if (start == end) {
            Button empty = Button.builder(Component.translatable("gui.practicalspacefireworks.no_spacecraft"),
                    widget -> {}) .bounds(leftPos + 12, topPos + 42, 140, 20).build();
            empty.active = false;
            addRenderableWidget(empty);
        }

        for (int index = start; index < end; index++) {
            final int craftIndex = index;
            SpacecraftComputerMenu.CraftEntry craft = menu.crafts().get(index);
            String label = craft.name() + "  [" + craft.dimensionLabel() + "]";
            Button button = Button.builder(Component.literal(label),
                    widget -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, craftIndex))
                     .bounds(leftPos + 12, topPos + 36 + (index - start) * 19, 140, 17).build();
            addRenderableWidget(button);
        }

        Button bind = Button.builder(Component.translatable("gui.practicalspacefireworks.bind_remote_short"),
                widget -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 1024))
                 .bounds(leftPos + 84, topPos + 226, 56, 18).build();
        addRenderableWidget(bind);

        recoverButton = Button.builder(Component.translatable("gui.practicalspacefireworks.recover_spacecraft"),
                widget -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 1029))
                 .bounds(leftPos + 142, topPos + 226, 68, 18).build();
        recoverButton.active = menu.selectedIndex() >= 0;
        addRenderableWidget(recoverButton);

        deorbitButton = Button.builder(Component.translatable("gui.practicalspacefireworks.deorbit_spacecraft"),
                widget -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 1030))
                 .bounds(leftPos + 12, topPos + 174, 140, 18).build();
        deorbitButton.active = menu.selectedIndex() >= 0;
        addRenderableWidget(deorbitButton);

        renameField = new EditBox(font, leftPos + 12, topPos + 194, 96, 18,
                Component.translatable("gui.practicalspacefireworks.rename_spacecraft"));
        renameField.setMaxLength(32);
        if (menu.selectedIndex() >= 0 && menu.selectedIndex() < menu.crafts().size()) {
            renameField.setValue(menu.crafts().get(menu.selectedIndex()).name());
        }
        addRenderableWidget(renameField);
        Button renameButton = Button.builder(Component.translatable("gui.practicalspacefireworks.rename"),
                widget -> {
                    int selected = menu.selectedIndex();
                    if (selected < 0 || selected >= menu.crafts().size()) return;
                    var craft = menu.crafts().get(selected);
                    String newName = renameField.getValue().strip();
                    if (!newName.isEmpty()) {
                        ClientPacketDistributor.sendToServer(new RenameSpacecraftPayload(
                                craft.id(), craft.dimension(), newName));
                    }
                }).bounds(leftPos + 110, topPos + 194, 42, 18).build();
        renameButton.active = menu.selectedIndex() >= 0;
        addRenderableWidget(renameButton);

        laserStrengthButton = Button.builder(Component.literal(laserStrengthLabel()),
                widget -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 1031))
                .bounds(leftPos + 12, topPos + 214, 140, 18).build();
        laserStrengthButton.active = menu.selectedIndex() >= 0 && menu.hasLaser();
        addRenderableWidget(laserStrengthButton);

        detectorSelectButton = Button.builder(Component.literal(detectorLabel()),
                widget -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 1028))
                 .bounds(leftPos + PREVIEW_X, topPos + 182, PREVIEW_WIDTH, 18).build();
        detectorSelectButton.active = menu.customDetectorCount() > 1;
        addRenderableWidget(detectorSelectButton);

        detectorEnabledButton = Button.builder(
                Component.literal(menu.hasCustomDetector()
                        ? (menu.detectorEnabled() ? "Detector ON" : "Detector OFF")
                        : "No detector"),
                widget -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 1025))
                 .bounds(leftPos + PREVIEW_X, topPos + 204, 70, 18).build();
        detectorEnabledButton.active = menu.hasCustomDetector();
        addRenderableWidget(detectorEnabledButton);

        detectorRangeDownButton = Button.builder(Component.literal("-"),
                widget -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 1026))
                 .bounds(leftPos + PREVIEW_X + 72, topPos + 204, 18, 18).build();
        addRenderableWidget(detectorRangeDownButton);

        detectorRangeValueButton = Button.builder(Component.literal(menu.hasCustomDetector()
                        ? menu.detectorRange() + " ch" : "--"),
                widget -> {}) .bounds(leftPos + PREVIEW_X + 92, topPos + 204, 36, 18).build();
        detectorRangeValueButton.active = false;
        addRenderableWidget(detectorRangeValueButton);

        detectorRangeUpButton = Button.builder(Component.literal("+"),
                widget -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 1027))
                 .bounds(leftPos + PREVIEW_X + 130, topPos + 204, 18, 18).build();
        addRenderableWidget(detectorRangeUpButton);

        Button previewModeButton = Button.builder(Component.literal(previewModeLabel()), widget -> {
            previewMode = (previewMode + 1) % 3;
            rebuildWidgets();
        }) .bounds(leftPos + PREVIEW_X + PREVIEW_WIDTH - 48, topPos + PREVIEW_Y + 3, 44, 16).build();
        addRenderableWidget(previewModeButton);

        Button previous = Button.builder(Component.literal("< Previous"), widget -> {
            if (page > 0) {
                page--;
                rebuildWidgets();
            }
        }) .bounds(leftPos + 8, topPos + 226, 72, 18).build();
        previous.active = page > 0;
        addRenderableWidget(previous);

        Button next = Button.builder(Component.literal("Next >"), widget -> {
            if (page + 1 < pageCount) {
                page++;
                rebuildWidgets();
            }
        }) .bounds(leftPos + 238, topPos + 226, 70, 18).build();
        next.active = page + 1 < pageCount;
        addRenderableWidget(next);
    }

    private String laserStrengthLabel() {
        if (!menu.hasLaser()) return "Laser: none installed";
        return "Laser: " + switch (menu.laserStrengthOrdinal()) {
            case 0 -> "LOW";
            case 2 -> "HIGH";
            default -> "NORMAL";
        } + " (click to change)";
    }

    private String previewModeLabel() {
        return switch (previewMode) {
            case 1 -> "CRAFT";
            case 2 -> "WEATHER";
            default -> "MAP";
        };
    }

    private static String formatTicks(int ticks) {
        int seconds = Math.max(0, ticks) / 20;
        return String.format(java.util.Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60);
    }

    private String detectorLabel() {
        return menu.customDetectorCount() > 0
                ? (menu.selectedDetectorIndex() + 1) + "/" + menu.customDetectorCount()
                : "0/0";
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (detectorEnabledButton == null) return;
        recoverButton.active = menu.selectedIndex() >= 0;
        deorbitButton.active = menu.selectedIndex() >= 0;
        boolean present = menu.hasCustomDetector();
        detectorEnabledButton.setMessage(Component.literal(present
                ? (menu.detectorEnabled() ? "Detector ON" : "Detector OFF") : "No detector"));
        detectorEnabledButton.active = present;
        detectorRangeValueButton.setMessage(Component.literal(present ? menu.detectorRange() + " ch" : "--"));
        detectorRangeDownButton.active = present && menu.detectorRange() > 1;
        detectorRangeUpButton.active = present && menu.detectorRange() < 16;
        detectorSelectButton.setMessage(Component.literal(detectorLabel()));
        detectorSelectButton.active = menu.customDetectorCount() > 1;
        if (laserStrengthButton != null) {
            laserStrengthButton.setMessage(Component.literal(laserStrengthLabel()));
            laserStrengthButton.active = menu.selectedIndex() >= 0 && menu.hasLaser();
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics) {
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xF0182028);
        graphics.fill(leftPos + 1, topPos + 1, leftPos + imageWidth - 1, topPos + imageHeight - 1, 0xF0283540);
        graphics.fill(leftPos + 8, topPos + 32, leftPos + imageWidth - 8, topPos + 33, 0xFF5C879A);

        graphics.fill(leftPos + PREVIEW_X - 1, topPos + PREVIEW_Y - 1,
                leftPos + PREVIEW_X + PREVIEW_WIDTH + 1,
                topPos + PREVIEW_Y + PREVIEW_HEIGHT + 1, 0xFF718B96);
        graphics.fill(leftPos + PREVIEW_X, topPos + PREVIEW_Y,
                leftPos + PREVIEW_X + PREVIEW_WIDTH,
                topPos + PREVIEW_Y + PREVIEW_HEIGHT, 0xFF101820);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics) {
        int selected = menu.selectedIndex();
        if (selected < 0 || selected >= menu.crafts().size()) {
            graphics.text(font, Component.literal("Select a spacecraft"), PREVIEW_X + 8, PREVIEW_Y + 26,
                    0xFFB8C7CE, false);
            return;
        }

        SpacecraftComputerMenu.CraftEntry craft = menu.crafts().get(selected);
        graphics.text(font, Component.literal(craft.name()), PREVIEW_X + 6, PREVIEW_Y + 5,
                0xFFFFFFFF, false);

        float ticks = minecraft.player == null ? 0.0F
                : minecraft.player.tickCount + graphics.partialTicks();
        float rotation = ticks % 360.0F;
        if (previewMode == 2) {
            var readings = WeatherScanClientState.get(craft.id());
            if (readings == null) {
                graphics.text(font, Component.literal("Receiving weather report..."), PREVIEW_X + 6, PREVIEW_Y + 24,
                        0xFFB8C7CE, false);
                return;
            }
            if (readings.isEmpty()) {
                graphics.text(font, Component.literal("No weather scanner data available"),
                        PREVIEW_X + 6, PREVIEW_Y + 24, 0xFFB8C7CE, false);
                return;
            }
            int shown = Math.min(3, readings.size());
            for (int i = 0; i < shown; i++) {
                WeatherScanPayload.ScannerReading reading = readings.get(i);
                int y = PREVIEW_Y + 24 + i * 38;
                graphics.text(font, Component.literal(String.format(java.util.Locale.ROOT,
                        "Scanner %d (%d, %d, %d)", i + 1, reading.x(), reading.y(), reading.z())),
                        PREVIEW_X + 6, y, 0xFFFFFFFF, false);
                graphics.text(font, Component.literal("Clear  " + formatTicks(reading.clearWeatherTicks())),
                        PREVIEW_X + 8, y + 10, 0xFFB8C7CE, false);
                graphics.text(font, Component.literal("Rain   " + formatTicks(reading.rainTicks())),
                        PREVIEW_X + 8, y + 19, 0xFFB8C7CE, false);
                graphics.text(font, Component.literal("Thunder " + formatTicks(reading.thunderTicks())),
                        PREVIEW_X + 8, y + 28, 0xFFB8C7CE, false);
            }
            if (readings.size() > shown) {
                graphics.text(font, Component.literal("+ " + (readings.size() - shown) + " more scanners"),
                        PREVIEW_X + 6, PREVIEW_Y + PREVIEW_HEIGHT - 12, 0xFFB8C7CE, false);
            }
            return;
        }
        if (previewMode == 0) {
            TerrainScanClientState.Survey survey = TerrainScanClientState.get(craft.id());
            if (survey == null) {
                graphics.text(font, Component.literal("Receiving survey..."), PREVIEW_X + 6, PREVIEW_Y + 20,
                        0xFFB8C7CE, false);
                return;
            }
            if (!survey.hasData() || survey.mesh() == null || survey.mesh().vertexCount() == 0) {
                graphics.text(font, Component.literal("No terrain survey available"), PREVIEW_X + 6, PREVIEW_Y + 20,
                        0xFFB8C7CE, false);
            } else {
                graphics.text(font, Component.literal(survey.chunkCount() + " scanned chunks"),
                        PREVIEW_X + 6, PREVIEW_Y + PREVIEW_HEIGHT - 12, 0xFFB8C7CE, false);
            }
            graphics.submitPictureInPictureRenderState(TerrainScanPreviewRenderState.create(
                    PREVIEW_X + 3, PREVIEW_Y + 18, PREVIEW_WIDTH - 6, PREVIEW_HEIGHT - 34,
                    survey.mesh(), rotation, graphics.peekScissorStack()));
        } else {
            var parts = CraftPreviewClientState.get(craft.id());
            if (parts == null) {
                graphics.text(font, Component.literal("Receiving craft model..."), PREVIEW_X + 6, PREVIEW_Y + 20,
                        0xFFB8C7CE, false);
                return;
            }
            if (parts.isEmpty()) {
                graphics.text(font, Component.literal("Craft model unavailable"), PREVIEW_X + 6, PREVIEW_Y + 20,
                        0xFFB8C7CE, false);
                return;
            }
            graphics.text(font, Component.literal(parts.size() + " components"),
                    PREVIEW_X + 6, PREVIEW_Y + PREVIEW_HEIGHT - 12, 0xFFB8C7CE, false);
            graphics.submitPictureInPictureRenderState(TerrainScanPreviewRenderState.createCraft(
                    PREVIEW_X + 3, PREVIEW_Y + 18, PREVIEW_WIDTH - 6, PREVIEW_HEIGHT - 34,
                    parts, rotation, graphics.peekScissorStack()));
        }
    }
}
