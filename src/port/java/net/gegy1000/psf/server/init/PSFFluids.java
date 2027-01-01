package net.gegy1000.psf.server.init;

import net.gegy1000.psf.PracticalSpaceFireworks;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Fuel resources used by PSF spacecraft tanks.
 *
 * <p>These fluids are currently registered for internal storage and
 * transactional transfer. World fluid blocks, buckets and the legacy
 * extractor are separate porting steps.</p>
 */
public final class PSFFluids {
    private PSFFluids() {}

    private static final DeferredRegister<Fluid> FLUIDS =
            DeferredRegister.create(Registries.FLUID, PracticalSpaceFireworks.MOD_ID);

    public static final DeferredHolder<Fluid, BaseFlowingFluid> KEROSENE =
            FLUIDS.register("kerosene",
                    () -> new BaseFlowingFluid(Fluid.Properties.of(), null));

    public static final DeferredHolder<Fluid, BaseFlowingFluid> LIQUID_OXYGEN =
            FLUIDS.register("liquid_oxygen",
                    () -> new BaseFlowingFluid(Fluid.Properties.of(), null));

    public static void register(IEventBus modEventBus) {
        FLUIDS.register(modEventBus);
    }
}
