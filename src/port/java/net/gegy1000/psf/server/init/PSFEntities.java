package net.gegy1000.psf.server.init;

import net.gegy1000.psf.PracticalSpaceFireworks;
import net.gegy1000.psf.server.entity.spacecraft.SpacecraftFlightEntity;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.world.entity.EntityType;

/** Registrations for PSF server-side entities. */
public final class PSFEntities {
    public static final DeferredRegister.Entities ENTITY_TYPES =
            DeferredRegister.createEntities(PracticalSpaceFireworks.MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<SpacecraftFlightEntity>> SPACECRAFT_FLIGHT =
            ENTITY_TYPES.registerEntityType(
                    "spacecraft_flight",
                    SpacecraftFlightEntity::new,
                    MobCategory.MISC,
                    builder -> builder
                            .sized(1.0F, 1.0F)
                            .clientTrackingRange(32)
                            .updateInterval(1)
            );

    private PSFEntities() {
    }

    public static void register(net.neoforged.bus.api.IEventBus modEventBus) {
        ENTITY_TYPES.register(modEventBus);
    }
}
