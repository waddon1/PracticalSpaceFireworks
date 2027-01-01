package net.gegy1000.psf.server.init;

import net.gegy1000.psf.PracticalSpaceFireworks;
import net.gegy1000.psf.server.block.valve.FuelValveMenu;
import net.gegy1000.psf.server.block.control.SpacecraftComputerMenu;
import net.gegy1000.psf.server.block.production.AirCompressorMenu;
import net.gegy1000.psf.server.block.production.AirSeparatorMenu;
import net.gegy1000.psf.server.block.production.KeroseneExtractorMenu;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class PSFMenuTypes {
    private PSFMenuTypes() {}

    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, PracticalSpaceFireworks.MOD_ID);

    public static final DeferredHolder<MenuType<?>, MenuType<SpacecraftComputerMenu>> SPACECRAFT_COMPUTER =
            MENUS.register("spacecraft_computer", () -> IMenuTypeExtension.create(SpacecraftComputerMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<FuelValveMenu>> FUEL_VALVE =
            MENUS.register("fuel_valve", () -> IMenuTypeExtension.create(FuelValveMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<AirCompressorMenu>> AIR_COMPRESSOR =
            MENUS.register("air_compressor", () -> IMenuTypeExtension.create(AirCompressorMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<AirSeparatorMenu>> AIR_SEPARATOR =
            MENUS.register("air_separator", () -> IMenuTypeExtension.create(AirSeparatorMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<KeroseneExtractorMenu>> KEROSENE_EXTRACTOR =
            MENUS.register("kerosene_extractor", () -> IMenuTypeExtension.create(KeroseneExtractorMenu::new));

    public static void register(IEventBus modEventBus) {
        MENUS.register(modEventBus);
    }
}
