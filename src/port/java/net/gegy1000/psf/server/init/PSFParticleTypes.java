package net.gegy1000.psf.server.init;

import net.gegy1000.psf.PracticalSpaceFireworks;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Particle types shared by the common launch code and client renderer. */
public final class PSFParticleTypes {
    public static final DeferredRegister<ParticleType<?>> PARTICLES =
            DeferredRegister.create(Registries.PARTICLE_TYPE, PracticalSpaceFireworks.MOD_ID);

    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> ROCKET_PLUME =
            PARTICLES.register("rocket_plume", () -> new SimpleParticleType(false));

    private PSFParticleTypes() {}

    public static void register(net.neoforged.bus.api.IEventBus modEventBus) {
        PARTICLES.register(modEventBus);
    }
}
