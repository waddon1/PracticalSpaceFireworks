package net.gegy1000.psf;

import com.mojang.logging.LogUtils;
import net.gegy1000.psf.server.init.PSFBlocks;
import net.gegy1000.psf.server.init.PSFFluids;
import net.gegy1000.psf.server.init.PSFBlockEntities;
import net.gegy1000.psf.server.init.PSFItems;
import net.gegy1000.psf.server.init.PSFMenuTypes;
import net.gegy1000.psf.server.init.PSFEntities;
import net.gegy1000.psf.server.init.PSFSounds;
import net.gegy1000.psf.server.init.PSFParticleTypes;
import net.gegy1000.psf.server.init.PSFCreativeTabs;
import net.gegy1000.psf.server.spacecraft.OrbitingSpacecraftData;
import net.gegy1000.psf.server.network.LaserBeamPayload;
import net.gegy1000.psf.server.network.CraftPreviewPayload;
import net.gegy1000.psf.server.network.TerrainScanPayload;
import net.gegy1000.psf.server.network.WeatherScanPayload;
import net.gegy1000.psf.server.network.RenameSpacecraftPayload;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.loading.FMLEnvironment;
import net.gegy1000.psf.client.PSFClientRegistries;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;

@Mod(PracticalSpaceFireworks.MOD_ID)
public final class PracticalSpaceFireworks {
    public static final String MOD_ID = "practicalspacefireworks";
    public static final Logger LOGGER = LogUtils.getLogger();

    public PracticalSpaceFireworks(IEventBus modEventBus, ModContainer modContainer) {
        PSFFluids.register(modEventBus);
        PSFBlocks.register(modEventBus);
        PSFBlockEntities.register(modEventBus);
        PSFItems.register(modEventBus);
        PSFCreativeTabs.register(modEventBus);
        PSFMenuTypes.register(modEventBus);
        PSFEntities.register(modEventBus);
        PSFSounds.register(modEventBus);
        PSFParticleTypes.register(modEventBus);
        if (FMLEnvironment.getDist() == Dist.CLIENT) {
            PSFClientRegistries.register(modEventBus);
        }
        modEventBus.addListener(this::registerCapabilities);
        modEventBus.addListener(LaserBeamPayload::register);
        modEventBus.addListener(TerrainScanPayload::register);
        modEventBus.addListener(CraftPreviewPayload::register);
        modEventBus.addListener(WeatherScanPayload::register);
        modEventBus.addListener(RenameSpacecraftPayload::register);
        NeoForge.EVENT_BUS.addListener(this::onLevelTick);
        LOGGER.info("Practical Space Fireworks 26.4.1 port initialising");
    }

    private void onLevelTick(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level) {
            OrbitingSpacecraftData data = level.getDataStorage().get(OrbitingSpacecraftData.TYPE);
            if (data != null) {
                data.tick(level);
            }
        }
    }

    private void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(
                Capabilities.Energy.BLOCK,
                PSFBlockEntities.AIR_INTAKE.get(),
                (intake, side) -> intake.energyHandler(side)
        );
        event.registerBlockEntity(
                Capabilities.Fluid.BLOCK,
                PSFBlockEntities.AIR_COMPRESSOR.get(),
                (compressor, side) -> compressor.fluidHandler(side)
        );
        event.registerBlockEntity(
                Capabilities.Energy.BLOCK,
                PSFBlockEntities.AIR_COMPRESSOR.get(),
                (compressor, side) -> compressor.energyHandler(side)
        );
        event.registerBlockEntity(
                Capabilities.Fluid.BLOCK,
                PSFBlockEntities.AIR_SEPARATOR.get(),
                (separator, side) -> separator.fluidHandler(side)
        );
        event.registerBlockEntity(
                Capabilities.Item.BLOCK,
                PSFBlockEntities.KEROSENE_EXTRACTOR.get(),
                (extractor, side) -> extractor.itemHandler()
        );
        event.registerBlockEntity(
                Capabilities.Energy.BLOCK,
                PSFBlockEntities.KEROSENE_EXTRACTOR.get(),
                (extractor, side) -> extractor.energyHandler()
        );
        event.registerBlockEntity(
                Capabilities.Fluid.BLOCK,
                PSFBlockEntities.KEROSENE_EXTRACTOR.get(),
                (extractor, side) -> extractor.fluidHandler()
        );
        event.registerBlockEntity(
                Capabilities.Energy.BLOCK,
                PSFBlockEntities.MODULE.get(),
                (module, side) -> module.energyHandler()
        );
        event.registerBlockEntity(
                Capabilities.Fluid.BLOCK,
                PSFBlockEntities.MODULE.get(),
                (module, side) -> module.fluidHandler()
        );
    }
}
