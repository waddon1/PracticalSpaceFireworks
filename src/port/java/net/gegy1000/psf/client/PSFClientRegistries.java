package net.gegy1000.psf.client;

import net.gegy1000.psf.PracticalSpaceFireworks;
import net.gegy1000.psf.client.gui.FuelValveScreen;
import net.gegy1000.psf.client.gui.SpacecraftComputerScreen;
import net.gegy1000.psf.client.render.terrain.TerrainScanPreviewRenderer;
import net.gegy1000.psf.client.render.terrain.TerrainScanPreviewRenderState;
import net.gegy1000.psf.client.gui.AirCompressorScreen;
import net.gegy1000.psf.client.gui.AirSeparatorScreen;
import net.gegy1000.psf.client.gui.KeroseneExtractorScreen;
import net.gegy1000.psf.server.init.PSFMenuTypes;
import net.gegy1000.psf.server.init.PSFEntities;
import net.gegy1000.psf.client.render.spacecraft.SpacecraftFlightRenderer;
import net.gegy1000.psf.client.render.laser.LaserBeamClientState;
import net.gegy1000.psf.client.render.laser.LaserBeamRenderer;
import net.gegy1000.psf.client.SpacecraftCameraShake;
import net.gegy1000.psf.client.sound.SpacecraftLaunchSoundManager;
import net.gegy1000.psf.client.particle.RocketPlumeParticle;
import net.gegy1000.psf.server.init.PSFParticleTypes;
import net.gegy1000.psf.server.network.LaserBeamPayload;
import net.gegy1000.psf.server.network.TerrainScanPayload;
import net.gegy1000.psf.server.network.CraftPreviewPayload;
import net.gegy1000.psf.server.network.WeatherScanPayload;
import net.gegy1000.psf.server.init.PSFFluids;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.RegisterFluidModelsEvent;
import net.neoforged.neoforge.client.event.RegisterPictureInPictureRenderersEvent;
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.registries.DependentDeferredRegister;

public final class PSFClientRegistries {
    private static final DependentDeferredRegister.MenuScreen MENU_SCREENS =
            DependentDeferredRegister.createMenuScreens(PracticalSpaceFireworks.MOD_ID);
    private static final DependentDeferredRegister.EntityRenderers ENTITY_RENDERERS =
            DependentDeferredRegister.createEntityRenderers(PracticalSpaceFireworks.MOD_ID);
    private static final DependentDeferredRegister.ParticleProviders PARTICLE_PROVIDERS =
            DependentDeferredRegister.createParticleProviders(PracticalSpaceFireworks.MOD_ID);

    static {
        MENU_SCREENS.registerScreen(PSFMenuTypes.SPACECRAFT_COMPUTER, SpacecraftComputerScreen::new);
        MENU_SCREENS.registerScreen(PSFMenuTypes.FUEL_VALVE, FuelValveScreen::new);
        MENU_SCREENS.registerScreen(PSFMenuTypes.AIR_COMPRESSOR, AirCompressorScreen::new);
        MENU_SCREENS.registerScreen(PSFMenuTypes.AIR_SEPARATOR, AirSeparatorScreen::new);
        MENU_SCREENS.registerScreen(PSFMenuTypes.KEROSENE_EXTRACTOR, KeroseneExtractorScreen::new);
        ENTITY_RENDERERS.registerRenderer(PSFEntities.SPACECRAFT_FLIGHT, SpacecraftFlightRenderer::new);
        PARTICLE_PROVIDERS.registerSpriteRegistration(
                PSFParticleTypes.ROCKET_PLUME, RocketPlumeParticle.Provider::new);
    }

    private PSFClientRegistries() {}

    public static void register(IEventBus modEventBus) {
        MENU_SCREENS.register(modEventBus);
        ENTITY_RENDERERS.register(modEventBus);
        PARTICLE_PROVIDERS.register(modEventBus);
        modEventBus.addListener(PSFClientRegistries::registerFluidModels);
        modEventBus.addListener(PSFClientRegistries::registerPictureInPictureRenderers);
        modEventBus.addListener(PSFClientRegistries::registerPayloadHandlers);
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> LaserBeamClientState.tick());
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> SpacecraftCameraShake.tick());
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> SpacecraftLaunchSoundManager.tick());
        NeoForge.EVENT_BUS.addListener(SpacecraftCameraShake::computeCameraAngles);
        NeoForge.EVENT_BUS.addListener(LaserBeamRenderer::extract);
        NeoForge.EVENT_BUS.addListener(LaserBeamRenderer::submit);
    }

    private static void registerPictureInPictureRenderers(RegisterPictureInPictureRenderersEvent event) {
        event.register(TerrainScanPreviewRenderState.class, TerrainScanPreviewRenderer::new);
    }

    private static void registerPayloadHandlers(RegisterClientPayloadHandlersEvent event) {
        event.register(LaserBeamPayload.TYPE,
                (payload, context) -> LaserBeamClientState.accept(payload));
        event.register(TerrainScanPayload.TYPE,
                (payload, context) -> TerrainScanClientState.accept(payload));
        event.register(WeatherScanPayload.TYPE,
                (payload, context) -> WeatherScanClientState.accept(payload));
        event.register(CraftPreviewPayload.TYPE,
                (payload, context) -> CraftPreviewClientState.accept(payload));
    }

    private static void registerFluidModels(RegisterFluidModelsEvent event) {
        event.register(PSFFluids.KEROSENE, new FluidModel.Unbaked(
                translucentMaterial("block/kerosene_still"),
                material("block/kerosene_flow"),
                null, null));
        event.register(PSFFluids.LIQUID_OXYGEN, new FluidModel.Unbaked(
                translucentMaterial("block/liquid_oxygen_still"),
                material("block/liquid_oxygen_flow"),
                null, null));
        event.register(PSFFluids.LIQUID_NITROGEN, new FluidModel.Unbaked(
                translucentMaterial("block/liquid_nitrogen_still"),
                material("block/liquid_nitrogen_flow"),
                null, null));
    }
    private static Material material(String path) {
        return new Material(Identifier.fromNamespaceAndPath(PracticalSpaceFireworks.MOD_ID, path));
    }

    private static Material translucentMaterial(String path) {
        return new Material(Identifier.fromNamespaceAndPath(PracticalSpaceFireworks.MOD_ID, path), true);
    }
}
