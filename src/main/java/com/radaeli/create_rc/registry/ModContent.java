package com.radaeli.create_rc.registry;

import com.radaeli.create_rc.rcu.RemoteControlUnitBlock;
import com.radaeli.create_rc.rcu.RemoteControlUnitBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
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

    public static final DeferredBlock<RemoteControlUnitBlock> REMOTE_CONTROL_UNIT = BLOCKS.register(
            "remote_control_unit",
            () -> new RemoteControlUnitBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .strength(2.5F)
                    .sound(SoundType.METAL)));

    public static final DeferredItem<BlockItem> REMOTE_CONTROL_UNIT_ITEM =
            ITEMS.registerSimpleBlockItem(REMOTE_CONTROL_UNIT);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RemoteControlUnitBlockEntity>>
            REMOTE_CONTROL_UNIT_ENTITY = BLOCK_ENTITY_TYPES.register(
            "remote_control_unit",
            () -> BlockEntityType.Builder.of(RemoteControlUnitBlockEntity::new, REMOTE_CONTROL_UNIT.get())
                    .build(null));

    private ModContent() {
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITY_TYPES.register(modBus);
    }
}
