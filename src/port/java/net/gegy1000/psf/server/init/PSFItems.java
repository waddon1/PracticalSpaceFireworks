package net.gegy1000.psf.server.init;

import net.gegy1000.psf.PracticalSpaceFireworks;
import net.gegy1000.psf.server.item.ItemFuelValve;
import net.gegy1000.psf.server.item.ItemSpacecraftRemote;
import net.gegy1000.psf.server.item.ItemTargetSelector;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class PSFItems {
    private PSFItems() {}

    public static final DeferredRegister.Items ITEMS =
            DeferredRegister.createItems(PracticalSpaceFireworks.MOD_ID);

    public static final DeferredItem<ItemSpacecraftRemote> SPACECRAFT_REMOTE = ITEMS.register(
            "spacecraft_remote", id -> new ItemSpacecraftRemote(new Item.Properties()
                    .setId(ResourceKey.create(Registries.ITEM, id)))
    );

    public static final DeferredItem<ItemTargetSelector> TARGET_SELECTOR = ITEMS.register(
            "target_selector", id -> new ItemTargetSelector(new Item.Properties()
                    .setId(ResourceKey.create(Registries.ITEM, id)))
    );

    // Legacy metadata-based crafting materials are separate modern items.
    public static final DeferredItem<Item> MIRROR = ITEMS.register(
            "mirror", id -> new Item(new Item.Properties()
                    .setId(ResourceKey.create(Registries.ITEM, id)))
    );

    public static final DeferredItem<Item> LIGHT_FILAMENT = ITEMS.register(
            "light_filament", id -> new Item(new Item.Properties()
                    .setId(ResourceKey.create(Registries.ITEM, id)))
    );

    public static final DeferredItem<BlockItem> CONTROLLER_SIMPLE = ITEMS.registerSimpleBlockItem(
            "controller_simple", PSFBlocks.CONTROLLER_SIMPLE
    );

    public static final DeferredItem<BlockItem> REMOTE_CONTROL_SYSTEM = ITEMS.registerSimpleBlockItem(
            "remote_control_system", PSFBlocks.REMOTE_CONTROL_SYSTEM
    );

    public static final DeferredItem<BlockItem> STRUT_CUBE = ITEMS.registerSimpleBlockItem(
            "strut_cube", PSFBlocks.STRUT_CUBE
    );

    public static final DeferredItem<BlockItem> STRUT_SLOPE = ITEMS.registerSimpleBlockItem(
            "strut_slope", PSFBlocks.STRUT_SLOPE
    );

    public static final DeferredItem<BlockItem> FUEL_TANK = ITEMS.registerSimpleBlockItem(
            "fuel_tank", PSFBlocks.FUEL_TANK
    );

    public static final DeferredItem<ItemFuelValve> FUEL_VALVE = ITEMS.register(
            "fuel_valve", id -> new ItemFuelValve(new Item.Properties()
                    .setId(ResourceKey.create(Registries.ITEM, id)))
    );

    public static final DeferredItem<BlockItem> AIR_INTAKE = ITEMS.registerSimpleBlockItem(
            "air_intake", PSFBlocks.AIR_INTAKE
    );

    public static final DeferredItem<BlockItem> AIR_COMPRESSOR = ITEMS.registerSimpleBlockItem(
            "air_compressor", PSFBlocks.AIR_COMPRESSOR
    );

    public static final DeferredItem<BlockItem> AIR_SEPARATOR = ITEMS.registerSimpleBlockItem(
            "air_separator", PSFBlocks.AIR_SEPARATOR
    );

    public static final DeferredItem<BlockItem> KEROSENE_EXTRACTOR = ITEMS.registerSimpleBlockItem(
            "kerosene_extractor", PSFBlocks.KEROSENE_EXTRACTOR
    );

    public static final DeferredItem<BlockItem> THRUSTER_SIMPLE = ITEMS.registerSimpleBlockItem(
            "thruster_simple", PSFBlocks.THRUSTER_SIMPLE
    );

    public static final DeferredItem<BlockItem> BATTERY_SIMPLE = ITEMS.registerSimpleBlockItem(
            "battery_simple", PSFBlocks.BATTERY_SIMPLE
    );

    public static final DeferredItem<BlockItem> SOLAR_PANEL_SMALL = ITEMS.registerSimpleBlockItem(
            "solar_panel_small", PSFBlocks.SOLAR_PANEL_SMALL
    );

    public static final DeferredItem<BlockItem> SOLAR_PANEL_LARGE = ITEMS.registerSimpleBlockItem(
            "solar_panel_large", PSFBlocks.SOLAR_PANEL_LARGE
    );

    public static final DeferredItem<BlockItem> PAYLOAD_SEPARATOR = ITEMS.registerSimpleBlockItem(
            "payload_separator", PSFBlocks.PAYLOAD_SEPARATOR
    );


    public static final DeferredItem<BlockItem> ENTITY_DETECTOR_SIMPLE = ITEMS.registerSimpleBlockItem(
            "entity_detector_simple", PSFBlocks.ENTITY_DETECTOR_SIMPLE
    );
    public static final DeferredItem<BlockItem> ENTITY_DETECTOR_ADVANCED = ITEMS.registerSimpleBlockItem(
            "entity_detector_advanced", PSFBlocks.ENTITY_DETECTOR_ADVANCED
    );
    public static final DeferredItem<BlockItem> ENTITY_DETECTOR_CUSTOM = ITEMS.registerSimpleBlockItem(
            "entity_detector_custom", PSFBlocks.ENTITY_DETECTOR_CUSTOM
    );
    public static final DeferredItem<BlockItem> ENTITY_MARKER = ITEMS.registerSimpleBlockItem(
            "entity_marker", PSFBlocks.ENTITY_MARKER
    );
    public static final DeferredItem<BlockItem> TERRAIN_SCANNER = ITEMS.registerSimpleBlockItem(
            "terrain_scanner", PSFBlocks.TERRAIN_SCANNER
    );
    public static final DeferredItem<BlockItem> WEATHER_SCANNER = ITEMS.registerSimpleBlockItem(
            "weather_scanner", PSFBlocks.WEATHER_SCANNER
    );

    public static final DeferredItem<BlockItem> LASER = ITEMS.registerSimpleBlockItem(
            "laser", PSFBlocks.LASER
    );

    public static void register(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
    }
}
