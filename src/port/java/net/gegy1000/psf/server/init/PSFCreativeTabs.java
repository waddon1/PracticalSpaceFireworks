package net.gegy1000.psf.server.init;

import net.gegy1000.psf.PracticalSpaceFireworks;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class PSFCreativeTabs {
    private PSFCreativeTabs() {}

    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, PracticalSpaceFireworks.MOD_ID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN =
            TABS.register("main", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.psf"))
                    .icon(() -> PSFItems.CONTROLLER_SIMPLE.get().getDefaultInstance())
                    .displayItems((parameters, output) -> {
                        output.accept(PSFItems.CONTROLLER_SIMPLE.get());
                        output.accept(PSFItems.SPACECRAFT_REMOTE.get());
                        output.accept(PSFItems.TARGET_SELECTOR.get());
                        output.accept(PSFItems.MIRROR.get());
                        output.accept(PSFItems.LIGHT_FILAMENT.get());
                        output.accept(PSFItems.REMOTE_CONTROL_SYSTEM.get());
                        output.accept(PSFItems.STRUT_CUBE.get());
                        output.accept(PSFItems.THRUSTER_SIMPLE.get());
                        output.accept(PSFItems.BATTERY_SIMPLE.get());
                        output.accept(PSFItems.SOLAR_PANEL_SMALL.get());
                        output.accept(PSFItems.SOLAR_PANEL_LARGE.get());
                        output.accept(PSFItems.LASER.get());
                        output.accept(PSFItems.ENTITY_DETECTOR_SIMPLE.get());
                        output.accept(PSFItems.ENTITY_DETECTOR_ADVANCED.get());
                        output.accept(PSFItems.ENTITY_DETECTOR_CUSTOM.get());
                        output.accept(PSFItems.ENTITY_MARKER.get());
                        output.accept(PSFItems.TERRAIN_SCANNER.get());
                        output.accept(PSFItems.WEATHER_SCANNER.get());
                        output.accept(PSFItems.FUEL_TANK.get());
                        output.accept(PSFItems.FUEL_VALVE.get());
                        output.accept(PSFItems.KEROSENE_EXTRACTOR.get());
                        output.accept(PSFItems.AIR_INTAKE.get());
                        output.accept(PSFItems.AIR_COMPRESSOR.get());
                        output.accept(PSFItems.AIR_SEPARATOR.get());
                        output.accept(PSFFluids.KEROSENE_BUCKET.get());
                        output.accept(PSFFluids.LIQUID_OXYGEN_BUCKET.get());
                        output.accept(PSFFluids.LIQUID_NITROGEN_BUCKET.get());
                    })
                    .build());

    public static void register(IEventBus modEventBus) {
        TABS.register(modEventBus);
    }
}
