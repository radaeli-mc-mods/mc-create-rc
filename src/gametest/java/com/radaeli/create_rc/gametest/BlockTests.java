package com.radaeli.create_rc.gametest;

import com.radaeli.create_rc.rcu.RemoteControlUnitBlock;
import com.radaeli.create_rc.registry.ModContent;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.function.Consumer;

import static com.radaeli.create_rc.gametest.RcuScene.check;

/** What every block of the mod does, whichever it is, and how the RCU is mounted. The mounts are tried along z = 4400. */
@PrefixGameTestTemplate(false)
public final class BlockTests {
    private static final String TEMPLATE = "empty";

    private BlockTests() {
    }

    /** A sneaking right click with Create's wrench, through the game's own path for a player's click. */
    private static void sneakWrench(ServerLevel level, ServerPlayer player, BlockPos pos) {
        RcuScene.stand(player, pos);
        player.setShiftKeyDown(true);
        ItemStack wrench = AllItems.WRENCH.asStack();
        player.setItemInHand(InteractionHand.MAIN_HAND, wrench);
        player.gameMode.useItemOn(player, level, wrench, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
        player.setShiftKeyDown(false);
    }

    private static int carried(ServerPlayer player, ItemStack what) {
        return player.getInventory().countItem(what.getItem());
    }

    /** Only inside a test's own structure, where entities are tracked from the first tick: a drop is an entity. */
    private static int dropped(ServerLevel level, BlockPos pos, ItemStack what) {
        return level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(3), item -> item.getItem().is(what.getItem())).size();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "blocks_wrench", timeoutTicks = 200)
    public static void theWrenchTakesEveryBlockIntoTheInventory(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 2, 1));
        List<Block> blocks = ModContent.BLOCKS.getEntries().stream().<Block>map(holder -> holder.get()).toList();
        check(!blocks.isEmpty(), "the mod has no blocks");
        for (Block block : blocks) {
            check(block instanceof IWrenchable, block + " cannot be taken with the wrench: implement WrenchRemovable");
            ServerPlayer player = RcuScene.placer(level);
            player.setGameMode(GameType.SURVIVAL);
            level.setBlock(pos, block.defaultBlockState(), 3);
            sneakWrench(level, player, pos);
            check(level.getBlockState(pos).isAir(), block + " was not removed");
            check(carried(player, new ItemStack(block)) == 1, block + " did not go to the inventory");
            check(dropped(level, pos, new ItemStack(block)) == 0, block + " was dropped as well");
        }
        RcuScene.releaseAll();
        helper.succeed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "blocks_wrench_upgrades", timeoutTicks = 200)
    public static void anRcuTakenWithTheWrenchLeavesItsUpgradesAndAClaimStopsIt(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 2, 1));
        ServerPlayer owner = RcuScene.placer(level);
        owner.setGameMode(GameType.SURVIVAL);
        RcuScene.placeBareUnit(level, pos, owner);
        RcuScene.unit(level, pos).upgrades().setItem(0, new ItemStack(ModContent.BRASS_ANTENNA.get()));

        // What a claim does: the break is refused, and the block stays with all it holds.
        Consumer<BlockEvent.BreakEvent> claim = event -> event.setCanceled(event.getPos().equals(pos));
        NeoForge.EVENT_BUS.addListener(BlockEvent.BreakEvent.class, claim);
        try {
            sneakWrench(level, owner, pos);
        } finally {
            NeoForge.EVENT_BUS.unregister(claim);
        }
        check(RcuScene.unit(level, pos).antennaTier() == 2, "a protected RCU was taken or lost its antenna");

        sneakWrench(level, owner, pos);
        check(level.getBlockState(pos).isAir(), "the RCU was not removed");
        check(carried(owner, new ItemStack(ModContent.REMOTE_CONTROL_UNIT_ITEM.get())) == 1, "the RCU did not go to the inventory");
        check(dropped(level, pos, new ItemStack(ModContent.BRASS_ANTENNA.get())) == 1, "the antenna was lost");
        RcuScene.releaseAll();
        helper.succeed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "blocks_rcu_mount", timeoutTicks = 200)
    public static void anRcuIsMountedOnTheFaceClickedAndTurnsWithAStructure(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        BlockPos pos = new BlockPos(3020, 100, 4400);
        RcuScene.force(level, pos, 1);
        ServerPlayer player = RcuScene.placer(level);
        RemoteControlUnitBlock unit = ModContent.REMOTE_CONTROL_UNIT.get();
        ItemStack stack = new ItemStack(ModContent.REMOTE_CONTROL_UNIT_ITEM.get());
        for (Direction face : Direction.values()) {
            BlockState placed = unit.getStateForPlacement(new BlockPlaceContext(player, InteractionHand.MAIN_HAND, stack,
                    new BlockHitResult(Vec3.atCenterOf(pos), face, pos, false)));
            check(placed.getValue(RemoteControlUnitBlock.FACING) == face, "clicked " + face + ", got " + placed);
            check(placed.rotate(level, pos, Rotation.CLOCKWISE_90).getValue(RemoteControlUnitBlock.FACING)
                    == Rotation.CLOCKWISE_90.rotate(face), "a turned structure left the RCU facing " + face);
            // The antenna is outlined where it is drawn, sticking out of the RCU's top.
            AABB outline = placed.setValue(RemoteControlUnitBlock.ANTENNA, 1).getShape(level, pos).bounds();
            double reach = face.getAxisDirection() == Direction.AxisDirection.POSITIVE
                    ? outline.max(face.getAxis()) - 1 : -outline.min(face.getAxis());
            check(Math.abs(reach - 13 / 16.0) < 1e-6, "facing " + face + " the antenna reaches " + reach);
        }
        check(unit.defaultBlockState().getValue(RemoteControlUnitBlock.FACING) == Direction.UP,
                "an RCU from an older world must keep standing");
        RcuScene.releaseAll();
        helper.succeed();
    }
}
