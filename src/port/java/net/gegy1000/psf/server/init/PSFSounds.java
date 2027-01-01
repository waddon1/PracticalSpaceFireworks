package net.gegy1000.psf.server.init;

import net.gegy1000.psf.PracticalSpaceFireworks;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

public final class PSFSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, PracticalSpaceFireworks.MOD_ID);

    public static final DeferredHolder<SoundEvent, SoundEvent> LASER_FIRE =
            SOUNDS.register("laser.fire", () -> SoundEvent.createVariableRangeEvent(
                    Identifier.fromNamespaceAndPath(PracticalSpaceFireworks.MOD_ID, "laser.fire")));

    private PSFSounds() {}

    public static void register(net.neoforged.bus.api.IEventBus modEventBus) {
        SOUNDS.register(modEventBus);
    }
}
