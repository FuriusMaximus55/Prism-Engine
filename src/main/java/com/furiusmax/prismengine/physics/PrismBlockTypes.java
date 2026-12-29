package com.furiusmax.prismengine.physics;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Blocks of the engine
 */
public final class PrismBlockTypes {
    private PrismBlockTypes() {}

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks("prismengine");
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems("prismengine");
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, "prismengine");

    public static final DeferredBlock<AssemblyCoreBlock> CORE = BLOCKS.register("assembly_core",
            () -> new AssemblyCoreBlock(BlockBehaviour.Properties.of().strength(2.5f).sound(SoundType.WOOD)));
    public static final DeferredItem<BlockItem> CORE_ITEM = ITEMS.registerSimpleBlockItem(CORE);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AssemblyCoreEntity>> CORE_ENTITY =
            ENTITIES.register("assembly_core",
                    () -> BlockEntityType.Builder.of(AssemblyCoreEntity::new, CORE.get()).build(null));

    public static final DeferredBlock<HelmBlock> HELM = BLOCKS.register("helm",
            () -> new HelmBlock(BlockBehaviour.Properties.of().strength(2f).sound(SoundType.WOOD).noOcclusion()));
    public static final DeferredItem<BlockItem> HELM_ITEM = ITEMS.registerSimpleBlockItem(HELM);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<HelmEntity>> HELM_ENTITY =
            ENTITIES.register("helm", () -> BlockEntityType.Builder.of(HelmEntity::new, HELM.get()).build(null));

    public static final DeferredBlock<MastBlock> MAST = BLOCKS.register("mast",
            () -> new MastBlock(BlockBehaviour.Properties.of().strength(2f).sound(SoundType.WOOD).noOcclusion()));
    public static final DeferredItem<BlockItem> MAST_ITEM = ITEMS.registerSimpleBlockItem(MAST);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MastEntity>> MAST_ENTITY =
            ENTITIES.register("mast", () -> BlockEntityType.Builder.of(MastEntity::new, MAST.get()).build(null));

    public static final DeferredBlock<AnchorBlock> ANCHOR = BLOCKS.register("anchor",
            () -> new AnchorBlock(BlockBehaviour.Properties.of().strength(3f).sound(SoundType.METAL).noOcclusion()));
    public static final DeferredItem<BlockItem> ANCHOR_ITEM = ITEMS.registerSimpleBlockItem(ANCHOR);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AnchorEntity>> ANCHOR_ENTITY =
            ENTITIES.register("anchor", () -> BlockEntityType.Builder.of(AnchorEntity::new, ANCHOR.get()).build(null));

    public static final DeferredBlock<BraceBlock> BRACE = BLOCKS.register("brace",
            () -> new BraceBlock(BlockBehaviour.Properties.of().strength(2f).sound(SoundType.WOOD).noOcclusion()));
    public static final DeferredItem<BlockItem> BRACE_ITEM = ITEMS.registerSimpleBlockItem(BRACE);

    public static final DeferredItem<KineticGunItem> KINETIC_GUN = ITEMS.registerItem("kinetic_gun",
            KineticGunItem::new, new Item.Properties().stacksTo(1));

    /**
     * Registers the blocks
     *
     * @param modBus event bus of the mod
     */
    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        ENTITIES.register(modBus);
        modBus.addListener((BuildCreativeModeTabContentsEvent e) -> {
            if (e.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
                e.accept(CORE_ITEM.get());
                e.accept(HELM_ITEM.get());
                e.accept(MAST_ITEM.get());
                e.accept(ANCHOR_ITEM.get());
                e.accept(BRACE_ITEM.get());
                e.accept(KINETIC_GUN.get());
            }
        });
    }
}
