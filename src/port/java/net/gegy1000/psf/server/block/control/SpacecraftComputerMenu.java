package net.gegy1000.psf.server.block.control;

import net.gegy1000.psf.server.init.PSFMenuTypes;
import net.gegy1000.psf.server.network.TerrainScanPayload;
import net.gegy1000.psf.server.network.CraftPreviewPayload;
import net.gegy1000.psf.server.network.WeatherScanPayload;
import net.gegy1000.psf.server.spacecraft.OrbitingSpacecraftData;
import net.gegy1000.psf.server.spacecraft.SpacecraftSnapshot;
import net.gegy1000.psf.server.spacecraft.SpacecraftRecoveryService;
import net.gegy1000.psf.server.spacecraft.SpacecraftDeorbitService;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.item.ItemStack;
import net.gegy1000.psf.server.item.ItemSpacecraftRemote;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Shared control-terminal menu; the list is snapshotted by the logical server. */
public final class SpacecraftComputerMenu extends AbstractContainerMenu {
    private final List<CraftEntry> crafts;
    private int selectedIndex = -1;
    private int detectorRange;
    private int detectorEnabled;
    private int hasCustomDetector;
    private int selectedDetectorIndex;
    private int customDetectorCount;
    private int laserStrengthOrdinal;
    private int hasLaser;

    private void setDetectorState(OrbitingSpacecraftData data, ServerLevel level, CraftEntry craft) {
        detectorRange = 0;
        detectorEnabled = 0;
        hasCustomDetector = 0;
        List<OrbitingSpacecraftData.EntityDetectorInfo> detectors = data.customEntityDetectors(level, craft.id());
        customDetectorCount = detectors.size();
        if (detectors.isEmpty()) return;
        selectedDetectorIndex = Math.clamp(selectedDetectorIndex, 0, detectors.size() - 1);
        OrbitingSpacecraftData.EntityDetectorInfo detector = detectors.get(selectedDetectorIndex);
        detectorRange = detector.range();
        detectorEnabled = detector.enabled() ? 1 : 0;
        hasCustomDetector = 1;
    }

    private void addDetectorDataSlots() {
        addDataSlot(new DataSlot() {
            @Override public int get() { return detectorRange; }
            @Override public void set(int value) { detectorRange = value; }
        });
        addDataSlot(new DataSlot() {
            @Override public int get() { return detectorEnabled; }
            @Override public void set(int value) { detectorEnabled = value; }
        });
        addDataSlot(new DataSlot() {
            @Override public int get() { return hasCustomDetector; }
            @Override public void set(int value) { hasCustomDetector = value; }
        });
        addDataSlot(new DataSlot() {
            @Override public int get() { return selectedDetectorIndex; }
            @Override public void set(int value) { selectedDetectorIndex = value; }
        });
        addDataSlot(new DataSlot() {
            @Override public int get() { return customDetectorCount; }
            @Override public void set(int value) { customDetectorCount = value; }
        });
    }

        addDataSlot(new DataSlot() {
            @Override public int get() { return laserStrengthOrdinal; }
            @Override public void set(int value) { laserStrengthOrdinal = Math.clamp(value, 0, 2); }
        });
        addDataSlot(new DataSlot() {
            @Override public int get() { return hasLaser; }
            @Override public void set(int value) { hasLaser = value; }
        });

    public int laserStrengthOrdinal() { return laserStrengthOrdinal; }
    public boolean hasLaser() { return hasLaser != 0; }
    public int detectorRange() { return detectorRange; }
    public boolean detectorEnabled() { return detectorEnabled != 0; }
    public boolean hasCustomDetector() { return hasCustomDetector != 0; }
    public int selectedDetectorIndex() { return selectedDetectorIndex; }
    public int customDetectorCount() { return customDetectorCount; }


    public SpacecraftComputerMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        super(PSFMenuTypes.SPACECRAFT_COMPUTER.get(), containerId);
        int count = Math.clamp(buffer.readVarInt(), 0, 256);
        List<CraftEntry> entries = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            entries.add(new CraftEntry(buffer.readUUID(), buffer.readUtf(128),
                    buffer.readUtf(256), buffer.readUtf(256), buffer.readVarInt()));
        }
        crafts = List.copyOf(entries);
        addDataSlot(new DataSlot() {
            @Override public int get() { return selectedIndex + 1; }
            @Override public void set(int value) { selectedIndex = value - 1; }
        });
        addDetectorDataSlots();
    }

    public SpacecraftComputerMenu(int containerId, Inventory inventory, List<CraftEntry> crafts) {
        super(PSFMenuTypes.SPACECRAFT_COMPUTER.get(), containerId);
        this.crafts = List.copyOf(crafts);
        addDataSlot(new DataSlot() {
            @Override public int get() { return selectedIndex + 1; }
            @Override public void set(int value) { selectedIndex = value - 1; }
        });
        addDetectorDataSlots();
    }

    public List<CraftEntry> crafts() { return crafts; }
    public int selectedIndex() { return selectedIndex; }

    private void updateLaserState(OrbitingSpacecraftData data, ServerLevel level, CraftEntry craft) {
        var lasers = data.lasers(level, craft.id());
        hasLaser = lasers.isEmpty() ? 0 : 1;
        if (!lasers.isEmpty()) laserStrengthOrdinal = lasers.getFirst().strength().ordinal();
    }

    @Override
    public boolean clickMenuButton(Player player, int buttonId) {
        if (buttonId == 1031) {
            if (!(player instanceof ServerPlayer serverPlayer)
                    || selectedIndex < 0 || selectedIndex >= crafts.size()) return false;
            CraftEntry selected = crafts.get(selectedIndex);
            ResourceKey<net.minecraft.world.level.Level> dimension =
                    ResourceKey.create(Registries.DIMENSION, Identifier.parse(selected.dimension()));
            ServerLevel targetLevel = serverPlayer.level().getServer().getLevel(dimension);
            if (targetLevel == null) return false;
            OrbitingSpacecraftData data = OrbitingSpacecraftData.get(targetLevel);
            var lasers = data.lasers(targetLevel, selected.id());
            if (lasers.isEmpty()) {
                updateLaserState(data, targetLevel, selected);
                return false;
            }
            var laser = lasers.getFirst();
            var strengths = net.gegy1000.psf.server.spacecraft.SpaceLaserRuntime.Strength.values();
            var next = strengths[(laser.strength().ordinal() + 1) % strengths.length];
            boolean updated = data.setLaserStrength(targetLevel, selected.id(), laser.relativePosition(), next);
            updateLaserState(data, targetLevel, selected);
            return updated;
        }
        if (buttonId >= 1025 && buttonId <= 1028) {
            if (!(player instanceof ServerPlayer serverPlayer)
                    || selectedIndex < 0 || selectedIndex >= crafts.size()) return false;
            CraftEntry selected = crafts.get(selectedIndex);
            ResourceKey<net.minecraft.world.level.Level> dimension =
                    ResourceKey.create(Registries.DIMENSION, Identifier.parse(selected.dimension()));
            ServerLevel targetLevel = serverPlayer.level().getServer().getLevel(dimension);
            if (targetLevel == null) return false;
            OrbitingSpacecraftData data = OrbitingSpacecraftData.get(targetLevel);
            List<OrbitingSpacecraftData.EntityDetectorInfo> detectors =
                    data.customEntityDetectors(targetLevel, selected.id());
            if (detectors.isEmpty()) {
                setDetectorState(data, targetLevel, selected);
                return false;
            }
            if (buttonId == 1028) {
                selectedDetectorIndex = (selectedDetectorIndex + 1) % detectors.size();
                setDetectorState(data, targetLevel, selected);
                return true;
            }
            selectedDetectorIndex = Math.clamp(selectedDetectorIndex, 0, detectors.size() - 1);
            OrbitingSpacecraftData.EntityDetectorInfo detector = detectors.get(selectedDetectorIndex);
            int range = detector.range();
            boolean enabled = detector.enabled();
            if (buttonId == 1025) enabled = !enabled;
            if (buttonId == 1026) range = Math.max(1, range - 1);
            if (buttonId == 1027) range = Math.min(16, range + 1);
            boolean updated = data.setCustomEntityDetectorSettings(targetLevel, selected.id(),
                    detector.relativePosition(), range, enabled);
            setDetectorState(data, targetLevel, selected);
            return updated;
        }
        if (buttonId == 1029) {
            if (!(player instanceof ServerPlayer serverPlayer)
                    || selectedIndex < 0 || selectedIndex >= crafts.size()) return false;
            CraftEntry selected = crafts.get(selectedIndex);
            ResourceKey<net.minecraft.world.level.Level> dimension =
                    ResourceKey.create(Registries.DIMENSION, Identifier.parse(selected.dimension()));
            ServerLevel targetLevel = serverPlayer.level().getServer().getLevel(dimension);
            if (targetLevel == null) {
                serverPlayer.sendSystemMessage(Component.translatable(
                        "message.practicalspacefireworks.recovery.unavailable"));
                return false;
            }

            SpacecraftRecoveryService.Result result =
                    SpacecraftRecoveryService.recover(targetLevel, selected.id());
            String messageKey = switch (result) {
                case SUCCESS -> "message.practicalspacefireworks.recovery.success";
                case UNAVAILABLE -> "message.practicalspacefireworks.recovery.unavailable";
                case INVALID_SNAPSHOT -> "message.practicalspacefireworks.recovery.invalid";
                case CHUNKS_NOT_LOADED -> "message.practicalspacefireworks.recovery.unloaded";
                case DESTINATION_OCCUPIED -> "message.practicalspacefireworks.recovery.occupied";
                case PLACEMENT_FAILED, BLOCK_ENTITY_FAILED ->
                        "message.practicalspacefireworks.recovery.failed";
            };
            serverPlayer.sendSystemMessage(Component.translatable(messageKey, selected.name()));
            if (result == SpacecraftRecoveryService.Result.SUCCESS) {
                serverPlayer.closeContainer();
            }
            return result == SpacecraftRecoveryService.Result.SUCCESS;
        }
        if (buttonId == 1030) {
            if (!(player instanceof ServerPlayer serverPlayer)
                    || selectedIndex < 0 || selectedIndex >= crafts.size()) return false;
            CraftEntry selected = crafts.get(selectedIndex);
            ResourceKey<net.minecraft.world.level.Level> dimension =
                    ResourceKey.create(Registries.DIMENSION, Identifier.parse(selected.dimension()));
            ServerLevel targetLevel = serverPlayer.level().getServer().getLevel(dimension);
            if (targetLevel == null) {
                serverPlayer.sendSystemMessage(Component.translatable(
                        "message.practicalspacefireworks.deorbit.unavailable"));
                return false;
            }
            SpacecraftDeorbitService.Result result =
                    SpacecraftDeorbitService.deorbit(targetLevel, selected.id());
            String messageKey = switch (result) {
                case SUCCESS -> "message.practicalspacefireworks.deorbit.success";
                case UNAVAILABLE -> "message.practicalspacefireworks.deorbit.unavailable";
                case INVALID_SNAPSHOT -> "message.practicalspacefireworks.deorbit.invalid";
                case SPAWN_FAILED -> "message.practicalspacefireworks.deorbit.failed";
            };
            serverPlayer.sendSystemMessage(Component.translatable(messageKey, selected.name()));
            if (result == SpacecraftDeorbitService.Result.SUCCESS) serverPlayer.closeContainer();
            return result == SpacecraftDeorbitService.Result.SUCCESS;
        }
        if (buttonId == 1024) {
            if (selectedIndex < 0 || selectedIndex >= crafts.size()) return false;
            CraftEntry selected = crafts.get(selectedIndex);
            for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
                ItemStack stack = player.getInventory().getItem(slot);
                if (ItemSpacecraftRemote.bind(stack, selected.id(), selected.dimension())) {
                    if (player instanceof ServerPlayer serverPlayer) {
                        serverPlayer.sendSystemMessage(Component.translatable(
                                "message.practicalspacefireworks.remote_bound", selected.name()));
                    }
                    return true;
                }
            }
            if (player instanceof ServerPlayer serverPlayer) {
                serverPlayer.sendSystemMessage(Component.translatable(
                        "message.practicalspacefireworks.remote_missing"));
            }
            return false;
        }
        if (buttonId < 0 || buttonId >= crafts.size()) return false;
        selectedIndex = buttonId;
        if (player instanceof ServerPlayer serverPlayer) {
            CraftEntry selected = crafts.get(buttonId);
            ResourceKey<net.minecraft.world.level.Level> selectedDimension =
                    ResourceKey.create(Registries.DIMENSION, Identifier.parse(selected.dimension()));
            ServerLevel selectedLevel = serverPlayer.level().getServer().getLevel(selectedDimension);
            if (selectedLevel != null) {
                setDetectorState(OrbitingSpacecraftData.get(selectedLevel), selectedLevel, selected);
                updateLaserState(OrbitingSpacecraftData.get(selectedLevel), selectedLevel, selected);
            } else {
                detectorRange = detectorEnabled = hasCustomDetector = customDetectorCount = selectedDetectorIndex = 0;
            }
            serverPlayer.sendSystemMessage(Component.translatable(
                    "message.practicalspacefireworks.spacecraft_selected", selected.name()));
            ResourceKey<net.minecraft.world.level.Level> dimension =
                    ResourceKey.create(Registries.DIMENSION, Identifier.parse(selected.dimension()));
            var targetLevel = serverPlayer.level().getServer().getLevel(dimension);
            if (targetLevel == null) {
                PacketDistributor.sendToPlayer(serverPlayer, TerrainScanPayload.empty(selected.id()));
                PacketDistributor.sendToPlayer(serverPlayer, CraftPreviewPayload.empty(selected.id()));
                PacketDistributor.sendToPlayer(serverPlayer, WeatherScanPayload.empty(selected.id()));
                return true;
            }
            OrbitingSpacecraftData data = targetLevel.getDataStorage().get(OrbitingSpacecraftData.TYPE);
            if (data == null) {
                PacketDistributor.sendToPlayer(serverPlayer, TerrainScanPayload.empty(selected.id()));
                PacketDistributor.sendToPlayer(serverPlayer, CraftPreviewPayload.empty(selected.id()));
                PacketDistributor.sendToPlayer(serverPlayer, WeatherScanPayload.empty(selected.id()));
                return true;
            }
            List<OrbitingSpacecraftData.TerrainScanInfo> scans = data.terrainScans(targetLevel, selected.id());
            try {
                TerrainScanPayload payload = scans.isEmpty()
                        ? TerrainScanPayload.empty(selected.id())
                        : TerrainScanPayload.from(selected.id(), scans.getFirst());
                PacketDistributor.sendToPlayer(serverPlayer, payload);
            } catch (RuntimeException exception) {
                net.gegy1000.psf.PracticalSpaceFireworks.LOGGER.error(
                        "Could not transfer terrain survey for spacecraft {}", selected.id(), exception);
                PacketDistributor.sendToPlayer(serverPlayer, TerrainScanPayload.empty(selected.id()));
            }
            try {
                PacketDistributor.sendToPlayer(serverPlayer,
                        WeatherScanPayload.from(selected.id(), data.weatherScans(targetLevel, selected.id())));
            } catch (RuntimeException exception) {
                net.gegy1000.psf.PracticalSpaceFireworks.LOGGER.error(
                        "Could not transfer weather readings for spacecraft {}", selected.id(), exception);
                PacketDistributor.sendToPlayer(serverPlayer, WeatherScanPayload.empty(selected.id()));
            }
            try {
                var craftInfo = data.find(selected.id());
                if (craftInfo.isEmpty()) {
                    PacketDistributor.sendToPlayer(serverPlayer, CraftPreviewPayload.empty(selected.id()));
                } else {
                    SpacecraftSnapshot snapshot = SpacecraftSnapshot.load(
                            craftInfo.get().snapshot(), targetLevel.registryAccess());
                    PacketDistributor.sendToPlayer(serverPlayer,
                            CraftPreviewPayload.from(selected.id(), snapshot.parts()));
                }
            } catch (RuntimeException exception) {
                net.gegy1000.psf.PracticalSpaceFireworks.LOGGER.error(
                        "Could not transfer visual spacecraft model {}", selected.id(), exception);
                PacketDistributor.sendToPlayer(serverPlayer, CraftPreviewPayload.empty(selected.id()));
            }
        }
        return true;
    }

    @Override public boolean stillValid(Player player) { return true; }
    @Override public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }

    public record CraftEntry(UUID id, String name, String dimension, String dimensionLabel, int componentCount) {}
}
