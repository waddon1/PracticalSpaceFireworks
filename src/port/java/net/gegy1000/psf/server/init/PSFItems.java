package net.gegy1000.psf.server.init;

import net.gegy1000.psf.PracticalSpaceFireworks;
import net.minecraft.world.item.BlockItem;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class PSFItems {
    private PSFItems() {}

    public static final DeferredRegister.Items ITEMS =
            DeferredRegister.createItems(PracticalSpaceFireworks.MOD_ID);

    public static final DeferredItem<BlockItem> CONTROLLER_SIMPLE = ITEMS.registerSimpleBlockItem(
            "controller_simple", PSFBlocks.CONTROLLER_SIMPLE
    );

    public static final DeferredItem<BlockItem> STRUT_CUBE = ITEMS.registerSimpleBlockItem(
            "strut_cube", PSFBlocks.STRUT_CUBE
    );

    public static void register(IEventBus modEventBus) {
        ITEMS.register(modEventBus);
    }
}
