package net.gegy1000.psf.server.init;

import net.gegy1000.psf.PracticalSpaceFireworks;
import net.gegy1000.psf.server.block.controller.ControllerBlockEntity;
import net.gegy1000.psf.server.block.module.ModuleBlockEntity;
import net.gegy1000.psf.server.block.production.KeroseneExtractorBlockEntity;\nimport net.gegy1000.psf.server.block.production.AirIntakeBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class PSFBlockEntities {
    private PSFBlockEntities() {}

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, PracticalSpaceFireworks.MOD_ID);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ControllerBlockEntity>> CONTROLLER =
            BLOCK_ENTITY_TYPES.register("controller", () ->
                    new BlockEntityType<>(ControllerBlockEntity::new, PSFBlocks.CONTROLLER_SIMPLE.get()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AirIntakeBlockEntity>> AIR_INTAKE =\n            BLOCK_ENTITY_TYPES.register("air_intake", () ->\n                    new BlockEntityType<>(AirIntakeBlockEntity::new, PSFBlocks.AIR_INTAKE.get()));\n\n    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<KeroseneExtractorBlockEntity>> KEROSENE_EXTRACTOR =
            BLOCK_ENTITY_TYPES.register("kerosene_extractor", () ->
                    new BlockEntityType<>(KeroseneExtractorBlockEntity::new, PSFBlocks.KEROSENE_EXTRACTOR.get()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ModuleBlockEntity>> MODULE =
            BLOCK_ENTITY_TYPES.register("module", () ->
                    new BlockEntityType<>(ModuleBlockEntity::new,
                            PSFBlocks.STRUT_CUBE.get(),
                            PSFBlocks.FUEL_TANK.get(),
                            PSFBlocks.FUEL_VALVE.get(),
                            PSFBlocks.THRUSTER_SIMPLE.get(),
                            PSFBlocks.BATTERY_SIMPLE.get(),
                            PSFBlocks.SOLAR_PANEL_SMALL.get(),
                            PSFBlocks.SOLAR_PANEL_LARGE.get()));

    public static void register(IEventBus modEventBus) {
        BLOCK_ENTITY_TYPES.register(modEventBus);
    }
}
