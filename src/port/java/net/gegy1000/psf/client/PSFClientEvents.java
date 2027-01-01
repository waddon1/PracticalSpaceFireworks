package net.gegy1000.psf.client;

import net.gegy1000.psf.PracticalSpaceFireworks;
import net.gegy1000.psf.client.gui.FuelValveScreen;
import net.gegy1000.psf.server.init.PSFMenuTypes;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = PracticalSpaceFireworks.MOD_ID, value = Dist.CLIENT)
public final class PSFClientEvents {
    private PSFClientEvents() {}

    @SubscribeEvent
    public static void registerMenuScreens(RegisterMenuScreensEvent event) {
        event.register(PSFMenuTypes.FUEL_VALVE.get(), FuelValveScreen::new);
    }
}
