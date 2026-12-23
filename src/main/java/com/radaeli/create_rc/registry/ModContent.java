package com.radaeli.create_rc.registry;

import com.radaeli.create_rc.fpv.camera.CameraOutline;
import com.radaeli.create_rc.fpv.camera.FpvCameraBlock;
import com.radaeli.create_rc.fpv.camera.FpvCameraBlockEntity;
import com.radaeli.create_rc.fpv.goggles.FpvGogglesItem;
import com.radaeli.create_rc.fpv.gps.GpsModuleItem;
import com.radaeli.create_rc.pairing.RcuBinding;
import com.radaeli.create_rc.range.AntennaItem;
import com.radaeli.create_rc.range.AntennaTier;
import com.radaeli.create_rc.rcu.RcuUpgradesMenu;
import com.simibubi.create.content.processing.sequenced.SequencedAssemblyItem;
import com.radaeli.create_rc.rcu.RcuOutline;
import com.radaeli.create_rc.rcu.RemoteControlUnitBlock;
import com.radaeli.create_rc.rcu.RemoteControlUnitBlockEntity;
import com.radaeli.create_rc.transmitter.TransmitterItem;
import com.radaeli.create_rc.transmitter.TransmitterTier;
import com.radaeli.create_rc.transmitter.bindings.TransmitterBindings;
import com.radaeli.create_rc.transmitter.upgrade.TransmitterUpgradeRecipe;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import static com.radaeli.create_rc.neoforge.CreateRcMod.MOD_ID;

/** Every registry entry this mod adds. Resources for each entry live under {@code assets/} and {@code data/}. */
public final class ModContent {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(MOD_ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MOD_ID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MOD_ID);
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, MOD_ID);
    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, MOD_ID);
    public static final DeferredRegister<CreativeModeTab> CREATIVE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MOD_ID);
    public static final DeferredRegister.DataComponents DATA_COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, MOD_ID);

    public static final DeferredBlock<RemoteControlUnitBlock> REMOTE_CONTROL_UNIT = BLOCKS.register(
            "remote_control_unit",
            () -> new RemoteControlUnitBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(2.5F)
                    .sound(SoundType.METAL)
                    .noOcclusion()));

    public static final DeferredItem<BlockItem> REMOTE_CONTROL_UNIT_ITEM =
            ITEMS.registerSimpleBlockItem(REMOTE_CONTROL_UNIT);

    /**
     * The RCU's remodel under review beside the original (docs/PLANO-REMODELAGEM-VISUAL.md): the same block with other
     * models and outline. Only by {@code /give}: no recipe, not in the creative tab.
     */
    public static final DeferredBlock<RemoteControlUnitBlock> NEW_REMOTE_CONTROL_UNIT = BLOCKS.register(
            "new_remote_control_unit",
            () -> new RemoteControlUnitBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(2.5F)
                    .sound(SoundType.METAL)
                    .noOcclusion(), RcuOutline.PREVIEW));

    public static final DeferredItem<BlockItem> NEW_REMOTE_CONTROL_UNIT_ITEM =
            ITEMS.registerSimpleBlockItem(NEW_REMOTE_CONTROL_UNIT);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RemoteControlUnitBlockEntity>>
            REMOTE_CONTROL_UNIT_ENTITY = BLOCK_ENTITY_TYPES.register(
            "remote_control_unit",
            () -> BlockEntityType.Builder.of(RemoteControlUnitBlockEntity::new, REMOTE_CONTROL_UNIT.get(),
                            NEW_REMOTE_CONTROL_UNIT.get())
                    .build(null));

    public static final DeferredBlock<FpvCameraBlock> FPV_CAMERA = BLOCKS.register(
            "fpv_camera",
            () -> new FpvCameraBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.STONE)
                    .strength(3.0F)
                    .sound(SoundType.STONE)
                    .noOcclusion()));

    public static final DeferredItem<BlockItem> FPV_CAMERA_ITEM = ITEMS.registerSimpleBlockItem(FPV_CAMERA);

    /** The camera's remodel under review, like {@link #NEW_REMOTE_CONTROL_UNIT}: the same block, only by {@code /give}. */
    public static final DeferredBlock<FpvCameraBlock> NEW_FPV_CAMERA = BLOCKS.register(
            "new_fpv_camera",
            () -> new FpvCameraBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.STONE)
                    .strength(3.0F)
                    .sound(SoundType.STONE)
                    .noOcclusion(), CameraOutline.PREVIEW));

    public static final DeferredItem<BlockItem> NEW_FPV_CAMERA_ITEM = ITEMS.registerSimpleBlockItem(NEW_FPV_CAMERA);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FpvCameraBlockEntity>>
            FPV_CAMERA_ENTITY = BLOCK_ENTITY_TYPES.register(
            "fpv_camera",
            () -> BlockEntityType.Builder.of(FpvCameraBlockEntity::new, FPV_CAMERA.get(), NEW_FPV_CAMERA.get())
                    .build(null));

    public static final DeferredItem<FpvGogglesItem> FPV_GOGGLES =
            ITEMS.register("fpv_goggles", () -> new FpvGogglesItem(new Item.Properties().stacksTo(1)));

    /** The T1 transmitter (DESIGN-CONTROLE.md); the id is provisional. */
    public static final DeferredItem<TransmitterItem> BASIC_CONTROLLER = ITEMS.register(
            TransmitterTier.BASIC.modelId(),
            () -> new TransmitterItem(TransmitterTier.BASIC, new Item.Properties().stacksTo(1)));

    /** The T2 transmitter (DESIGN-CONTROLE.md); the id is provisional. */
    public static final DeferredItem<TransmitterItem> INTERMEDIATE_CONTROLLER = ITEMS.register(
            TransmitterTier.INTERMEDIATE.modelId(),
            () -> new TransmitterItem(TransmitterTier.INTERMEDIATE, new Item.Properties().stacksTo(1)));

    /** The T3 transmitter (DESIGN-CONTROLE.md); the id is provisional. */
    public static final DeferredItem<TransmitterItem> ADVANCED_CONTROLLER = ITEMS.register(
            TransmitterTier.ADVANCED.modelId(),
            () -> new TransmitterItem(TransmitterTier.ADVANCED, new Item.Properties().stacksTo(1)));

    /** The menu of an RCU's upgrade slots; the extra data is the block position. */
    public static final DeferredHolder<MenuType<?>, MenuType<RcuUpgradesMenu>> RCU_UPGRADES_MENU =
            MENUS.register("rcu_upgrades", () -> IMenuTypeExtension.create(RcuUpgradesMenu::new));

    public static final DeferredItem<AntennaItem> COPPER_ANTENNA = antenna(AntennaTier.COPPER);
    public static final DeferredItem<AntennaItem> BRASS_ANTENNA = antenna(AntennaTier.BRASS);
    public static final DeferredItem<AntennaItem> DISH_ANTENNA = antenna(AntennaTier.DISH);
    public static final DeferredItem<AntennaItem> AETHER_ANTENNA = antenna(AntennaTier.AETHER);

    /** The RCU upgrade that adds navigation to the FPV view. */
    public static final DeferredItem<GpsModuleItem> GPS_MODULE =
            ITEMS.register("gps_module", () -> new GpsModuleItem(new Item.Properties().stacksTo(1)));

    /** The transitional item of the brass antenna's sequenced assembly. Not meant to be obtained. */
    public static final DeferredItem<SequencedAssemblyItem> INCOMPLETE_BRASS_ANTENNA = ITEMS.register(
            "incomplete_brass_antenna", () -> new SequencedAssemblyItem(new Item.Properties()));

    /** The RCU bound to a controller. Saved with the item and synchronised so the tooltip can show it. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<RcuBinding>> RCU_BINDING =
            DATA_COMPONENTS.registerComponentType("rcu_binding", builder -> builder
                    .persistent(RcuBinding.CODEC)
                    .networkSynchronized(RcuBinding.STREAM_CODEC));

    /**
     * What each button and axis of a transmitter sends and which keys drive it (only what differs from the tier's
     * defaults). Saved with the item and synchronised: the client drives its input from the keys it holds.
     */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<TransmitterBindings>>
            TRANSMITTER_BINDINGS = DATA_COMPONENTS.registerComponentType("transmitter_bindings", builder -> builder
            .persistent(TransmitterBindings.CODEC)
            .networkSynchronized(TransmitterBindings.STREAM_CODEC));

    /** The shaped recipe that upgrades a transmitter to the next tier and keeps its bindings and pairing (C5). */
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<TransmitterUpgradeRecipe>>
            TRANSMITTER_UPGRADE_SERIALIZER = RECIPE_SERIALIZERS.register("transmitter_upgrade",
            TransmitterUpgradeRecipe.Serializer::new);

    /** The mod's creative tab, with the FPV Goggles as its icon. */
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> CREATIVE_TAB = CREATIVE_TABS.register(
            MOD_ID, () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup." + MOD_ID))
                    .icon(() -> new ItemStack(FPV_GOGGLES.get()))
                    .displayItems((parameters, output) -> {
                        output.accept(REMOTE_CONTROL_UNIT_ITEM);
                        output.accept(FPV_CAMERA_ITEM);
                        output.accept(FPV_GOGGLES);
                        output.accept(BASIC_CONTROLLER);
                        output.accept(INTERMEDIATE_CONTROLLER);
                        output.accept(ADVANCED_CONTROLLER);
                        output.accept(COPPER_ANTENNA);
                        output.accept(BRASS_ANTENNA);
                        output.accept(DISH_ANTENNA);
                        output.accept(AETHER_ANTENNA);
                        output.accept(GPS_MODULE);
                    })
                    .build());

    private ModContent() {
    }

    private static DeferredItem<AntennaItem> antenna(AntennaTier tier) {
        return ITEMS.register(tier.itemId(), () -> new AntennaItem(tier, new Item.Properties().stacksTo(1)));
    }

    public static void register(IEventBus modBus) {
        MENUS.register(modBus);
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITY_TYPES.register(modBus);
        DATA_COMPONENTS.register(modBus);
        RECIPE_SERIALIZERS.register(modBus);
        CREATIVE_TABS.register(modBus);
    }
}
