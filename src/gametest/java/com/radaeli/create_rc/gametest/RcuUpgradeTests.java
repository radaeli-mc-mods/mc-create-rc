package com.radaeli.create_rc.gametest;

import com.radaeli.create_rc.loading.LoadingConfig;
import com.radaeli.create_rc.permissions.RcuAccessPayloads;
import com.radaeli.create_rc.permissions.RcuAccessService;
import com.radaeli.create_rc.rcu.RcuMenu;
import com.radaeli.create_rc.rcu.RcuScreenLayout;
import com.radaeli.create_rc.rcu.RemoteControlUnitBlock;
import com.radaeli.create_rc.rcu.RemoteControlUnitBlockEntity;
import com.radaeli.create_rc.rcu.UpgradeType;
import com.radaeli.create_rc.registry.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

import static com.radaeli.create_rc.gametest.RcuScene.check;

/** The RCU's upgrade slots: installing an antenna by hand, the menu, what the block keeps and what it drops. */
@PrefixGameTestTemplate(false)
public final class RcuUpgradeTests {
    private static final String TEMPLATE = "empty";

    private RcuUpgradeTests() {
    }

    private static ItemInteractionResult useOn(ServerLevel level, BlockPos pos, ServerPlayer player, ItemStack stack) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        return level.getBlockState(pos).useItemOn(stack, level, player, InteractionHand.MAIN_HAND, hit);
    }

    /** The T4 antenna as worlds saved it while it was called the Aether Antenna. */
    private static CompoundTag formerAntenna() {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", "create_rc:aether_antenna");
        tag.putInt("count", 1);
        return tag;
    }

    private static int stateTier(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getValue(RemoteControlUnitBlock.ANTENNA);
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "upgrade_hand",
            timeoutTicks = 300)
    public static void anAntennaInHandIsInstalledSwappedAndGuarded(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        BlockPos pos = new BlockPos(7500, 100, 3000);
        RcuScene.force(level, pos, 1);
        ServerPlayer owner = RcuScene.placer(level);
        ServerPlayer stranger = RcuScene.placer(level);
        UUID[] id = new UUID[1];

        helper.startSequence()
                .thenExecute(() -> RcuScene.placeBareUnit(level, pos, owner))
                .thenWaitUntil(() -> {
                    id[0] = RcuScene.unitId(level, pos);
                    check(id[0] != null, "identity not assigned yet");
                })
                .thenExecute(() -> {
                    RemoteControlUnitBlockEntity unit = RcuScene.unit(level, pos);
                    RcuScene.stand(owner, pos);
                    check(unit.antennaTier() == 0 && stateTier(level, pos) == 0, "a new RCU has an antenna");

                    // A stack that is not an antenna leaves the other interactions alone.
                    check(useOn(level, pos, owner, new ItemStack(Items.STONE))
                            == ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION, "stone was taken as an antenna");

                    // Someone else may not install.
                    useOn(level, pos, stranger, new ItemStack(ModContent.COPPER_ANTENNA.get()));
                    check(unit.antennaTier() == 0, "a stranger installed an antenna");
                    check(!stranger.getMainHandItem().isEmpty(), "a refused antenna was taken from the stranger");

                    // The owner installs the copper antenna from a stack of two: one is used.
                    ItemStack copper = new ItemStack(ModContent.COPPER_ANTENNA.get());
                    useOn(level, pos, owner, copper);
                    check(unit.antennaTier() == 1, "the copper antenna was not installed");
                    check(stateTier(level, pos) == 1, "the block state does not show the antenna");
                    check(RcuScene.entry(level, id[0]).antennaTier() == 1, "the index does not hold the antenna");
                    check(owner.getMainHandItem().isEmpty(), "the installed antenna stayed in hand");

                    // A better one swaps: the old antenna comes back to the hand.
                    useOn(level, pos, owner, new ItemStack(ModContent.BRASS_ANTENNA.get()));
                    check(unit.antennaTier() == 2 && stateTier(level, pos) == 2, "the swap did not install the brass antenna");
                    check(RcuScene.entry(level, id[0]).antennaTier() == 2, "the index kept the old tier");
                    check(owner.getMainHandItem().is(ModContent.COPPER_ANTENNA.get()),
                            "the replaced antenna was lost: " + owner.getMainHandItem());
                })
                .thenExecute(() -> RcuScene.releaseAll())
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "upgrade_cards",
            timeoutTicks = 300)
    public static void theHomeCardsFollowTheInstalledAntenna(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        BlockPos pos = new BlockPos(7510, 100, 3000);
        RcuScene.force(level, pos, 1);
        ServerPlayer owner = RcuScene.placer(level);
        UUID[] id = new UUID[1];

        helper.startSequence()
                .thenExecute(() -> RcuScene.placeBareUnit(level, pos, owner))
                .thenWaitUntil(() -> {
                    id[0] = RcuScene.unitId(level, pos);
                    check(id[0] != null, "identity not assigned yet");
                })
                .thenExecute(() -> {
                    RemoteControlUnitBlockEntity unit = RcuScene.unit(level, pos);
                    RcuScene.stand(owner, pos);

                    // One card per upgrade type, in slot order; the empty antenna slot tells the native range.
                    List<RcuAccessPayloads.UpgradeCard> cards = RcuAccessService.upgradeCards(unit);
                    check(cards.size() == UpgradeType.values().length, "cards: " + cards.size());
                    RcuAccessPayloads.UpgradeCard antenna = cards.get(UpgradeType.ANTENNA.slot());
                    check(antenna.typeKey().equals(UpgradeType.ANTENNA.translationKey()), "type: " + antenna.typeKey());
                    check(antenna.installed().isEmpty(), "an empty slot shows " + antenna.installed());
                    check(antenna.lines().get(0).valueKey().equals("upgrade.create_rc.antenna.native"),
                            "the empty slot does not show the native range: " + antenna.lines());

                    // With the brass antenna, the card holds it and its range from the server's config.
                    useOn(level, pos, owner, new ItemStack(ModContent.BRASS_ANTENNA.get()));
                    antenna = RcuAccessService.upgradeCards(unit).get(UpgradeType.ANTENNA.slot());
                    check(antenna.installed().is(ModContent.BRASS_ANTENNA.get()), "card item: " + antenna.installed());
                    check(antenna.lines().get(0).valueKey().equals("upgrade.create_rc.antenna.blocks")
                                    && antenna.lines().get(0).args().equals(
                                    List.of(String.valueOf(LoadingConfig.rangeSettings().tier2Blocks()))),
                            "the card does not show the brass range: " + antenna.lines());
                })
                .thenExecute(() -> RcuScene.releaseAll())
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "upgrade_menu",
            timeoutTicks = 300)
    public static void theMenuMovesAntennasBothWaysAndOnlyTakesAntennas(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        BlockPos pos = new BlockPos(7520, 100, 3000);
        RcuScene.force(level, pos, 1);
        ServerPlayer owner = RcuScene.placer(level);
        UUID[] id = new UUID[1];

        helper.startSequence()
                .thenExecute(() -> RcuScene.placeBareUnit(level, pos, owner))
                .thenWaitUntil(() -> {
                    id[0] = RcuScene.unitId(level, pos);
                    check(id[0] != null, "identity not assigned yet");
                })
                .thenExecute(() -> {
                    RemoteControlUnitBlockEntity unit = RcuScene.unit(level, pos);
                    RcuScene.stand(owner, pos);
                    owner.getInventory().clearContent();
                    RcuMenu menu = new RcuMenu(1, owner.getInventory(), unit);

                    check(menu.slots.size() == 2 + 36, "the menu has " + menu.slots.size() + " slots");
                    for (UpgradeType type : UpgradeType.values()) {
                        check(menu.getSlot(type.slot()).x == RcuScreenLayout.UPGRADE_X
                                        && menu.getSlot(type.slot()).y == RcuScreenLayout.upgradeY(type.slot()),
                                "the slot of " + type + " is not where the screen draws it");
                    }
                    check(menu.getSlot(1).mayPlace(new ItemStack(ModContent.GPS_MODULE.get())), "a GPS is refused");
                    check(!menu.getSlot(1).mayPlace(new ItemStack(ModContent.DISH_ANTENNA.get())),
                            "an antenna fits the GPS slot");
                    check(!menu.getSlot(0).mayPlace(new ItemStack(ModContent.GPS_MODULE.get())),
                            "a GPS fits the antenna slot");
                    check(menu.getSlot(0).mayPlace(new ItemStack(ModContent.DISH_ANTENNA.get())), "an antenna is refused");
                    check(!menu.getSlot(0).mayPlace(new ItemStack(Items.STONE)), "stone fits the antenna slot");
                    check(menu.getSlot(0).getMaxStackSize() == 1, "the antenna slot takes more than one");
                    check(menu.stillValid(owner), "the menu is not valid beside the block");

                    // Shift-click from the inventory: the antenna goes to its slot, stone stays in the player's slots.
                    owner.getInventory().setItem(10, new ItemStack(ModContent.DISH_ANTENNA.get()));
                    owner.getInventory().setItem(11, new ItemStack(Items.STONE));
                    menu.quickMoveStack(owner, 2 + 1);
                    check(unit.antennaTier() == 3, "the antenna did not reach its slot");
                    check(owner.getInventory().getItem(10).isEmpty(), "the antenna was copied, not moved");
                    check(stateTier(level, pos) == 3 && RcuScene.entry(level, id[0]).antennaTier() == 3,
                            "the block and the index did not follow the menu");
                    menu.quickMoveStack(owner, 2 + 2);
                    check(unit.antennaTier() == 3, "stone replaced the antenna");
                    check(owner.getInventory().getItem(11).isEmpty()
                            && owner.getInventory().countItem(Items.STONE) == 1, "the stone was lost or duplicated");

                    // A second antenna cannot go into the taken slot.
                    owner.getInventory().setItem(12, new ItemStack(ModContent.COPPER_ANTENNA.get()));
                    menu.quickMoveStack(owner, 2 + 3);
                    check(unit.antennaTier() == 3, "a second antenna replaced the first");
                    check(owner.getInventory().countItem(ModContent.COPPER_ANTENNA.get()) == 1, "the second antenna was lost");

                    // Shift-click from the antenna slot: back to the inventory, and the RCU has none.
                    menu.quickMoveStack(owner, UpgradeType.ANTENNA.slot());
                    check(unit.antennaTier() == 0 && stateTier(level, pos) == 0
                            && RcuScene.entry(level, id[0]).antennaTier() == 0, "taking the antenna out left it in place");
                    check(owner.getInventory().countItem(ModContent.DISH_ANTENNA.get()) == 1, "the antenna was lost");

                    // The GPS goes to its own slot and back.
                    owner.getInventory().setItem(13, new ItemStack(ModContent.GPS_MODULE.get()));
                    menu.quickMoveStack(owner, 2 + 4);
                    check(unit.upgradeMirror().gps() && RcuScene.entry(level, id[0]).gps(), "the GPS did not reach its slot");
                    menu.quickMoveStack(owner, UpgradeType.GPS.slot());
                    check(!unit.upgradeMirror().gps()
                            && owner.getInventory().countItem(ModContent.GPS_MODULE.get()) == 1, "the GPS was lost");

                    // Away from the block, the menu closes.
                    owner.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 40);
                    check(!menu.stillValid(owner), "the menu stays valid from 40 blocks away");
                })
                .thenExecute(() -> RcuScene.releaseAll())
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "upgrade_open",
            timeoutTicks = 300)
    public static void theScreenOpensForAnyoneNearTheBlock(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        BlockPos pos = new BlockPos(7540, 100, 3000);
        RcuScene.force(level, pos, 1);
        ServerPlayer owner = RcuScene.placer(level);
        ServerPlayer stranger = RcuScene.placer(level);
        UUID[] id = new UUID[1];

        helper.startSequence()
                .thenExecute(() -> RcuScene.placeBareUnit(level, pos, owner))
                .thenWaitUntil(() -> {
                    id[0] = RcuScene.unitId(level, pos);
                    check(id[0] != null, "identity not assigned yet");
                })
                .thenExecute(() -> {
                    // Anyone beside the block sees its screen; what a stranger may do in it is the next test's.
                    RcuScene.stand(stranger, pos);
                    check(RcuAccessService.openScreen(stranger, level, pos), "a stranger could not look at the RCU");

                    owner.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 50);
                    check(!RcuAccessService.openScreen(owner, level, pos), "the screen opened from 50 blocks away");

                    RcuScene.stand(owner, pos);
                    check(RcuAccessService.openScreen(owner, level, pos), "the owner could not open the screen");
                    // A fake player has no connection and keeps no menu, so the menu itself is covered by the tests around.
                })
                .thenExecute(() -> RcuScene.releaseAll())
                .thenSucceed();
    }

    /** Every way a click moves an item between the RCU's slots, the inventory, the hotbar and the ground. */
    private static void tryEverything(RcuMenu menu, ServerPlayer player) {
        int antenna = UpgradeType.ANTENNA.slot();
        int gps = UpgradeType.GPS.slot();
        menu.clicked(antenna, 0, ClickType.PICKUP, player);
        menu.clicked(antenna, 1, ClickType.PICKUP, player);
        menu.clicked(antenna, 0, ClickType.QUICK_MOVE, player);
        menu.clicked(antenna, 3, ClickType.SWAP, player);
        menu.clicked(antenna, 40, ClickType.SWAP, player);
        menu.clicked(antenna, 0, ClickType.THROW, player);
        menu.clicked(antenna, 1, ClickType.THROW, player);
        // A copper antenna on the pointer gathers its likes on a double click, and must not enter by click or drag.
        menu.setCarried(new ItemStack(ModContent.COPPER_ANTENNA.get()));
        menu.clicked(menu.slots.size() - 1, 0, ClickType.PICKUP_ALL, player);
        menu.clicked(antenna, 0, ClickType.PICKUP, player);
        menu.setCarried(new ItemStack(ModContent.GPS_MODULE.get()));
        menu.clicked(gps, 0, ClickType.PICKUP, player);
        menu.clicked(-999, 0, ClickType.QUICK_CRAFT, player);
        menu.clicked(gps, 1, ClickType.QUICK_CRAFT, player);
        menu.clicked(-999, 2, ClickType.QUICK_CRAFT, player);
        menu.setCarried(ItemStack.EMPTY);
        // From the inventory: a shift-click on an upgrade must not fill the empty slot.
        player.getInventory().setItem(9, new ItemStack(ModContent.GPS_MODULE.get()));
        menu.quickMoveStack(player, UpgradeType.values().length);
        player.getInventory().setItem(3, new ItemStack(ModContent.GPS_MODULE.get()));
        menu.clicked(gps, 3, ClickType.SWAP, player);
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "upgrade_guard",
            timeoutTicks = 300)
    public static void onlyWhoMayChangeTheRcuMovesItsUpgrades(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        BlockPos pos = new BlockPos(7560, 100, 3000);
        RcuScene.force(level, pos, 1);
        ServerPlayer owner = RcuScene.placer(level);
        ServerPlayer stranger = RcuScene.placer(level);
        UUID[] id = new UUID[1];

        helper.startSequence()
                .thenExecute(() -> RcuScene.placeBareUnit(level, pos, owner))
                .thenWaitUntil(() -> {
                    id[0] = RcuScene.unitId(level, pos);
                    check(id[0] != null, "identity not assigned yet");
                })
                .thenExecute(() -> {
                    RemoteControlUnitBlockEntity unit = RcuScene.unit(level, pos);
                    PilotScene.installAntenna(unit, 1);
                    RcuScene.stand(stranger, pos);
                    stranger.getInventory().clearContent();
                    RcuMenu guarded = new RcuMenu(1, stranger.getInventory(), unit);
                    check(guarded.stillValid(stranger), "a stranger cannot look at the RCU");
                    tryEverything(guarded, stranger);
                    check(unit.antennaTier() == 1 && !unit.upgradeMirror().gps(),
                            "a stranger changed the upgrades: " + unit.upgradeMirror());
                    check(stranger.getInventory().countItem(ModContent.COPPER_ANTENNA.get()) == 0,
                            "a stranger walked away with the antenna");

                    // The owner's menu, still open when the RCU changes hands, stops working at once.
                    RcuScene.stand(owner, pos);
                    owner.getInventory().clearContent();
                    RcuMenu open = new RcuMenu(2, owner.getInventory(), unit);
                    open.clicked(UpgradeType.ANTENNA.slot(), 0, ClickType.PICKUP, owner);
                    check(unit.antennaTier() == 0 && open.getCarried().is(ModContent.COPPER_ANTENNA.get()),
                            "the owner could not take the antenna out");
                    open.clicked(UpgradeType.ANTENNA.slot(), 0, ClickType.PICKUP, owner);
                    check(unit.antennaTier() == 1 && open.getCarried().isEmpty(), "the owner could not put it back");
                    unit.setOwner(stranger.getUUID());
                    tryEverything(open, owner);
                    check(unit.antennaTier() == 1 && !unit.upgradeMirror().gps(),
                            "the former owner changed the upgrades: " + unit.upgradeMirror());
                })
                .thenExecute(() -> RcuScene.releaseAll())
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "upgrade_persist",
            timeoutTicks = 300)
    public static void theAntennaIsSavedAndDroppedWhenTheBlockBreaks(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        // Inside the test's own structure, where entities are tracked from the first tick: a drop is an entity.
        BlockPos pos = helper.absolutePos(new BlockPos(1, 2, 1));
        ServerPlayer owner = RcuScene.placer(level);
        UUID[] id = new UUID[1];

        helper.startSequence()
                .thenExecute(() -> RcuScene.placeBareUnit(level, pos, owner))
                .thenWaitUntil(() -> {
                    id[0] = RcuScene.unitId(level, pos);
                    check(id[0] != null, "identity not assigned yet");
                })
                .thenExecute(() -> {
                    RemoteControlUnitBlockEntity unit = RcuScene.unit(level, pos);
                    PilotScene.installAntenna(unit, 4);
                    unit.upgrades().setItem(UpgradeType.GPS.slot(), new ItemStack(ModContent.GPS_MODULE.get()));
                    CompoundTag saved = unit.saveWithFullMetadata(level.registryAccess());
                    RemoteControlUnitBlockEntity loaded = new RemoteControlUnitBlockEntity(pos, level.getBlockState(pos));
                    loaded.loadWithComponents(saved, level.registryAccess());
                    check(loaded.antennaTier() == 4, "the antenna did not survive a save and load");
                    check(ItemStack.CODEC.parse(NbtOps.INSTANCE, formerAntenna()).getOrThrow()
                            .is(ModContent.ENDER_ANTENNA.get()), "an antenna saved under its former name was lost");
                    check(loaded.rcuId().equals(id[0]), "the identity did not survive");

                    level.removeBlock(pos, false);
                    List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(3));
                    check(drops.stream().anyMatch(drop -> drop.getItem().is(ModContent.ENDER_ANTENNA.get())),
                            "breaking the RCU lost its antenna: " + drops);
                    check(drops.stream().noneMatch(drop -> drop.getItem().is(ModContent.REMOTE_CONTROL_UNIT_ITEM.get())
                            && !drop.getItem().getComponentsPatch().isEmpty()), "the antenna went into the RCU item");
                    check(RcuScene.entry(level, id[0]) == null, "the identity outlived the block");
                    check(drops.stream().anyMatch(drop -> drop.getItem().is(ModContent.GPS_MODULE.get())),
                            "breaking the RCU lost its GPS: " + drops);
                    check(UpgradeType.values().length == 2, "a new upgrade type needs its own tests");
                })
                .thenExecute(() -> RcuScene.releaseAll())
                .thenSucceed();
    }
}
