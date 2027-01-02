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

    public static final DeferredHolder<SoundEvent, SoundEvent> SPACECRAFT_LAUNCH =
            SOUNDS.register("entity.spacecraft.launch", () -> SoundEvent.createVariableRangeEvent(
                    Identifier.fromNamespaceAndPath(PracticalSpaceFireworks.MOD_ID, "entity.spacecraft.launch")));

    public static final DeferredHolder<SoundEvent, SoundEvent> LASER_FIRE =
            SOUNDS.register("laser.fire", () -> SoundEvent.createVariableRangeEvent(
                    Identifier.fromNamespaceAndPath(PracticalSpaceFireworks.MOD_ID, "laser.fire")));

    public static final DeferredHolder<SoundEvent, SoundEvent> PAYLOAD_SEPARATOR_CONNECT =
            SOUNDS.register("payload_separator.connect", () -> SoundEvent.createVariableRangeEvent(
                    Identifier.fromNamespaceAndPath(PracticalSpaceFireworks.MOD_ID, "payload_separator.connect")));
    public static final DeferredHolder<SoundEvent, SoundEvent> PAYLOAD_SEPARATOR_DISCONNECT =
            SOUNDS.register("payload_separator.disconnect", () -> SoundEvent.createVariableRangeEvent(
                    Identifier.fromNamespaceAndPath(PracticalSpaceFireworks.MOD_ID, "payload_separator.disconnect")));

    private PSFSounds() {}

    public static void register(net.neoforged.bus.api.IEventBus modEventBus) {
        SOUNDS.register(modEventBus);
    }
}
