package net.gegy1000.psf.client;

import net.gegy1000.psf.PracticalSpaceFireworks;
import net.gegy1000.psf.client.gui.FuelValveScreen;
import net.gegy1000.psf.server.init.PSFMenuTypes;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.registries.DependentDeferredRegister;

public final class PSFClientRegistries {
    private static final DependentDeferredRegister.MenuScreen MENU_SCREENS =
            DependentDeferredRegister.createMenuScreens(PracticalSpaceFireworks.MOD_ID);

    static {
        MENU_SCREENS.registerScreen(PSFMenuTypes.FUEL_VALVE, FuelValveScreen::new);
    }

    private PSFClientRegistries() {}

    public static void register(IEventBus modEventBus) {
        MENU_SCREENS.register(modEventBus);
    }
}
