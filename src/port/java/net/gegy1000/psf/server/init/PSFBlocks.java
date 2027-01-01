package net.gegy1000.psf.server.init;

import net.gegy1000.psf.PracticalSpaceFireworks;
import net.gegy1000.psf.server.block.controller.BlockController;
import net.gegy1000.psf.server.block.control.BlockSpacecraftComputer;
import net.gegy1000.psf.server.block.module.BlockModule;
import net.gegy1000.psf.server.block.module.BlockLargeSolarPanel;
import net.gegy1000.psf.server.block.module.BlockLaser;
import net.gegy1000.psf.server.block.module.BlockFuelTank;
import net.gegy1000.psf.server.block.module.BlockFuelValve;
import net.gegy1000.psf.server.block.module.BlockPayloadSeparator;
import net.gegy1000.psf.server.block.production.BlockKeroseneExtractor;
import net.gegy1000.psf.server.block.production.BlockAirIntake;
import net.gegy1000.psf.server.block.production.BlockAirCompressor;
import net.gegy1000.psf.server.block.production.BlockAirSeparator;
import net.gegy1000.psf.server.block.structure.BlockStrutCube;
import net.gegy1000.psf.server.block.structure.BlockStrutSlope;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class PSFBlocks {
    private PSFBlocks() {}

    public static final DeferredRegister.Blocks BLOCKS =
            DeferredRegister.createBlocks(PracticalSpaceFireworks.MOD_ID);

    public static final DeferredBlock<Block> CONTROLLER_SIMPLE = BLOCKS.register(
            "controller_simple",
            id -> new BlockController(BlockBehaviour.Properties.of()
                    .setId(ResourceKey.create(Registries.BLOCK, id))
                    .mapColor(MapColor.METAL)
                    .strength(3.0F, 6.0F))
    );

    public static final DeferredBlock<Block> REMOTE_CONTROL_SYSTEM = BLOCKS.register(
            "remote_control_system", id -> new BlockSpacecraftComputer(BlockBehaviour.Properties.of()
                    .setId(ResourceKey.create(Registries.BLOCK, id))
                    .mapColor(MapColor.METAL).strength(3.0F, 6.0F)));

    public static final DeferredBlock<Block> STRUT_CUBE = BLOCKS.register(
            "strut_cube",
            id -> new BlockStrutCube(BlockBehaviour.Properties.of()
                    .setId(ResourceKey.create(Registries.BLOCK, id))
                    .mapColor(MapColor.METAL)
                    .strength(2.0F, 6.0F))
    );

    public static final DeferredBlock<BlockStrutSlope> STRUT_SLOPE = BLOCKS.register(
            "strut_slope", id -> new BlockStrutSlope(BlockBehaviour.Properties.of()
                    .setId(ResourceKey.create(Registries.BLOCK, id))
                    .mapColor(MapColor.METAL).strength(2.0F, 6.0F)));

    public static final DeferredBlock<Block> FUEL_VALVE = BLOCKS.register(
            "fuel_valve",
            id -> new BlockFuelValve(BlockBehaviour.Properties.of()
                    .setId(ResourceKey.create(Registries.BLOCK, id))
                    .mapColor(MapColor.METAL)
                    .strength(3.0F, 6.0F))
    );

    public static final DeferredBlock<Block> FUEL_TANK = BLOCKS.register(
            "fuel_tank",
            id -> new BlockFuelTank(BlockBehaviour.Properties.of()
                    .setId(ResourceKey.create(Registries.BLOCK, id))
                    .mapColor(MapColor.METAL)
                    .strength(3.0F, 6.0F))
    );

    public static final DeferredBlock<Block> AIR_INTAKE = BLOCKS.register(
            "air_intake", id -> new BlockAirIntake(BlockBehaviour.Properties.of()
                    .setId(ResourceKey.create(Registries.BLOCK, id))
                    .mapColor(MapColor.METAL).strength(2.0F, 3.0F)));

    public static final DeferredBlock<Block> AIR_COMPRESSOR = BLOCKS.register(
            "air_compressor", id -> new BlockAirCompressor(BlockBehaviour.Properties.of()
                    .setId(ResourceKey.create(Registries.BLOCK, id))
                    .mapColor(MapColor.METAL).strength(2.0F, 3.0F)));

    public static final DeferredBlock<Block> AIR_SEPARATOR = BLOCKS.register(
            "air_separator", id -> new BlockAirSeparator(BlockBehaviour.Properties.of()
                    .setId(ResourceKey.create(Registries.BLOCK, id))
                    .mapColor(MapColor.METAL).strength(2.0F, 3.0F)));

    public static final DeferredBlock<Block> KEROSENE_EXTRACTOR = BLOCKS.register(
            "kerosene_extractor",
            id -> new BlockKeroseneExtractor(BlockBehaviour.Properties.of()
                    .setId(ResourceKey.create(Registries.BLOCK, id))
                    .mapColor(MapColor.METAL)
                    .strength(2.0F, 3.0F))
    );

    public static final DeferredBlock<Block> THRUSTER_SIMPLE = BLOCKS.register(
            "thruster_simple", id -> new BlockModule(BlockBehaviour.Properties.of()
                    .setId(ResourceKey.create(Registries.BLOCK, id))
                    .mapColor(MapColor.METAL).strength(2.0F, 6.0F),
                    BlockModule.AttachmentRule.SOLID_FACE_EXCEPT_UP));
    public static final DeferredBlock<Block> BATTERY_SIMPLE = registerModule("battery_simple");
    public static final DeferredBlock<Block> SOLAR_PANEL_SMALL = BLOCKS.register(
            "solar_panel_small", id -> new BlockModule(BlockBehaviour.Properties.of()
                    .setId(ResourceKey.create(Registries.BLOCK, id))
                    .mapColor(MapColor.METAL).strength(2.0F, 6.0F),
                    BlockModule.AttachmentRule.SOLID_FACE));
    public static final DeferredBlock<Block> SOLAR_PANEL_LARGE = BLOCKS.register(
            "solar_panel_large", id -> new BlockLargeSolarPanel(BlockBehaviour.Properties.of()
                    .setId(ResourceKey.create(Registries.BLOCK, id))
                    .mapColor(MapColor.METAL).strength(2.0F, 6.0F)));
    public static final DeferredBlock<Block> PAYLOAD_SEPARATOR = BLOCKS.register(
            "payload_separator", id -> new BlockPayloadSeparator(BlockBehaviour.Properties.of()
                    .setId(ResourceKey.create(Registries.BLOCK, id))
                    .mapColor(MapColor.METAL).strength(3.0F, 6.0F)));

    public static final DeferredBlock<Block> ENTITY_DETECTOR_SIMPLE = registerModule("entity_detector_simple");
    public static final DeferredBlock<Block> ENTITY_DETECTOR_ADVANCED = registerModule("entity_detector_advanced");
    public static final DeferredBlock<Block> ENTITY_DETECTOR_CUSTOM = registerModule("entity_detector_custom");
    public static final DeferredBlock<Block> ENTITY_MARKER = registerModule("entity_marker");
    public static final DeferredBlock<Block> TERRAIN_SCANNER = registerModule("terrain_scanner");
    public static final DeferredBlock<Block> WEATHER_SCANNER = registerModule("weather_scanner");

    public static final DeferredBlock<Block> LASER = BLOCKS.register(
            "laser", id -> new BlockLaser(BlockBehaviour.Properties.of()
                    .setId(ResourceKey.create(Registries.BLOCK, id))
                    .mapColor(MapColor.METAL)
                    .strength(3.0F, 6.0F)));


    private static DeferredBlock<Block> registerModule(String name) {
        return BLOCKS.register(name, id -> new BlockModule(BlockBehaviour.Properties.of()
                .setId(ResourceKey.create(Registries.BLOCK, id))
                .mapColor(MapColor.METAL)
                .strength(2.0F, 6.0F)));
    }

    public static void register(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
    }
}
