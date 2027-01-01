package net.gegy1000.psf.server.init;

import net.gegy1000.psf.PracticalSpaceFireworks;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Complete world-facing fuel fluid registrations for the 26.4 single-fluid API.
 * Each fluid has one registry entry, a liquid block and a filled bucket.
 */
public final class PSFFluids {
    private PSFFluids() {}

    private static final DeferredRegister<Fluid> FLUIDS =
            DeferredRegister.create(Registries.FLUID, PracticalSpaceFireworks.MOD_ID);
    private static final DeferredRegister.Blocks BLOCKS =
            DeferredRegister.createBlocks(PracticalSpaceFireworks.MOD_ID);
    private static final DeferredRegister.Items ITEMS =
            DeferredRegister.createItems(PracticalSpaceFireworks.MOD_ID);

    private static ResourceKey<Item> bucketKey(String name) {
        return ResourceKey.create(Registries.ITEM,
                net.minecraft.resources.Identifier.fromNamespaceAndPath(
                        PracticalSpaceFireworks.MOD_ID, name + "_bucket"));
    }

    public static final DeferredHolder<Fluid, BaseFlowingFluid> KEROSENE =
            FLUIDS.register("kerosene", () -> new BaseFlowingFluid(
                    Fluid.Properties.of().bucketItem(bucketKey("kerosene")).explosionResistance(100.0F),
                    PSFFluids::keroseneBlock));

    public static final DeferredHolder<Fluid, BaseFlowingFluid> LIQUID_OXYGEN =
            FLUIDS.register("liquid_oxygen", () -> new BaseFlowingFluid(
                    Fluid.Properties.of().bucketItem(bucketKey("liquid_oxygen")).explosionResistance(100.0F),
                    PSFFluids::liquidOxygenBlock));

    public static final DeferredHolder<Fluid, BaseFlowingFluid> LIQUID_NITROGEN =
            FLUIDS.register("liquid_nitrogen", () -> new BaseFlowingFluid(
                    Fluid.Properties.of().bucketItem(bucketKey("liquid_nitrogen")).explosionResistance(100.0F),
                    PSFFluids::liquidNitrogenBlock));

    // Intermediate process fluids intentionally have no world block or bucket.
    public static final DeferredHolder<Fluid, BaseFlowingFluid> FILTERED_AIR =
            FLUIDS.register("filtered_air", () -> new BaseFlowingFluid(Fluid.Properties.of(), null));

    public static final DeferredHolder<Fluid, BaseFlowingFluid> COMPRESSED_AIR =
            FLUIDS.register("compressed_air", () -> new BaseFlowingFluid(Fluid.Properties.of(), null));

    public static final DeferredBlock<LiquidBlock> KEROSENE_BLOCK = BLOCKS.register(
            "kerosene", id -> new LiquidBlock(KEROSENE.get(), BlockBehaviour.Properties.of()
                    .setId(ResourceKey.create(Registries.BLOCK, id))
                    .mapColor(MapColor.COLOR_ORANGE)
                    .noLootTable()));

    public static final DeferredBlock<LiquidBlock> LIQUID_OXYGEN_BLOCK = BLOCKS.register(
            "liquid_oxygen", id -> new LiquidBlock(LIQUID_OXYGEN.get(), BlockBehaviour.Properties.of()
                    .setId(ResourceKey.create(Registries.BLOCK, id))
                    .mapColor(MapColor.COLOR_LIGHT_BLUE)
                    .noLootTable()));

    public static final DeferredBlock<LiquidBlock> LIQUID_NITROGEN_BLOCK = BLOCKS.register(
            "liquid_nitrogen", id -> new LiquidBlock(LIQUID_NITROGEN.get(), BlockBehaviour.Properties.of()
                    .setId(ResourceKey.create(Registries.BLOCK, id))
                    .mapColor(MapColor.COLOR_LIGHT_BLUE)
                    .noLootTable()));

    public static final DeferredHolder<Item, BucketItem> KEROSENE_BUCKET = ITEMS.register(
            "kerosene_bucket", id -> new BucketItem(KEROSENE.get(),
                    new Item.Properties().setId(ResourceKey.create(Registries.ITEM, id)).stacksTo(1)));

    public static final DeferredHolder<Item, BucketItem> LIQUID_OXYGEN_BUCKET = ITEMS.register(
            "liquid_oxygen_bucket", id -> new BucketItem(LIQUID_OXYGEN.get(),
                    new Item.Properties().setId(ResourceKey.create(Registries.ITEM, id)).stacksTo(1)));

    public static final DeferredHolder<Item, BucketItem> LIQUID_NITROGEN_BUCKET = ITEMS.register(
            "liquid_nitrogen_bucket", id -> new BucketItem(LIQUID_NITROGEN.get(),
                    new Item.Properties().setId(ResourceKey.create(Registries.ITEM, id)).stacksTo(1)));

    private static LiquidBlock keroseneBlock() {
        return KEROSENE_BLOCK.get();
    }

    private static LiquidBlock liquidOxygenBlock() {
        return LIQUID_OXYGEN_BLOCK.get();
    }

    private static LiquidBlock liquidNitrogenBlock() {
        return LIQUID_NITROGEN_BLOCK.get();
    }

    public static void register(IEventBus modEventBus) {
        FLUIDS.register(modEventBus);
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
    }
}
