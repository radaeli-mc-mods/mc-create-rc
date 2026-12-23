package com.radaeli.create_rc.gametest;

import com.radaeli.create_rc.pairing.PairableItems;
import com.radaeli.create_rc.permissions.PermissionService;
import com.radaeli.create_rc.rcu.AccessMode;
import com.radaeli.create_rc.rcu.RcuRegistry;
import com.radaeli.create_rc.rcu.RemoteControlUnitBlock;
import com.radaeli.create_rc.rcu.RemoteControlUnitBlockEntity;
import com.radaeli.create_rc.rcu.UpgradeType;
import com.radaeli.create_rc.registry.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Set;
import java.util.UUID;

import static com.radaeli.create_rc.gametest.RcuScene.check;

/**
 * Pairing through Shift + right-click: creation, replacement, refusal, and what the item keeps.
 * Each test has its own batch because {@link RcuScene} keeps shared state (see {@code RcuIdentityTests}).
 */
@PrefixGameTestTemplate(false)
public final class RcuPairingTests {
    private static final String TEMPLATE = "empty";

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "pairing_shift_click", timeoutTicks = 200)
    public static void shiftClickBindsAControllerReplacesTheBindingAndKeepsTheRestOfTheItem(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos first = new BlockPos(3200, 100, 3000);
        BlockPos second = new BlockPos(3210, 100, 3000);
        RcuScene.force(level, first, 1);
        RcuScene.force(level, second, 1);
        ServerPlayer owner = RcuScene.placer(level);
        RcuScene.placeUnit(level, first, owner);
        RcuScene.placeUnit(level, second, owner);
        ItemStack controller = RcuScene.controller(null);
        controller.set(DataComponents.CUSTOM_NAME, Component.literal("bench"));
        RcuScene.hold(owner, controller);
        UUID[] ids = new UUID[2];

        helper.startSequence()
                .thenWaitUntil(() -> {
                    check(RcuScene.unitId(level, first) != null && RcuScene.unitId(level, second) != null,
                            "identity not assigned yet");
                    ids[0] = RcuScene.unitId(level, first);
                    ids[1] = RcuScene.unitId(level, second);
                })
                .thenExecute(() -> {
                    RcuScene.stand(owner, first);
                    var plain = RcuScene.rightClick(owner, first, false);
                    check(plain.getUseBlock() == TriState.DEFAULT && plain.getUseItem() == TriState.DEFAULT,
                            "a click without Shift must not be claimed by pairing");
                    check(RcuScene.heldBinding(owner) == null, "a click without Shift bound the controller");
                })
                .thenExecute(() -> {
                    var shifted = RcuScene.rightClick(owner, first, true);
                    check(shifted.getUseBlock() == TriState.FALSE && shifted.getUseItem() == TriState.FALSE,
                            "Shift + right-click on an RCU must be claimed by pairing");
                    // Only a cancel with SUCCESS keeps the client from going on to Item.use (A2, item 5).
                    check(shifted.isCanceled() && shifted.getCancellationResult() == InteractionResult.SUCCESS,
                            "pairing must cancel the click with SUCCESS");
                    check(ids[0].equals(RcuScene.heldBinding(owner)), "the controller is not bound to the RCU");
                    check(controller == owner.getMainHandItem(), "pairing must change the same item, not a copy");
                    check(Component.literal("bench").equals(owner.getMainHandItem().get(DataComponents.CUSTOM_NAME)),
                            "pairing removed another component of the item");
                })
                .thenExecute(() -> {
                    RcuScene.rightClick(owner, first, true);
                    check(ids[0].equals(RcuScene.heldBinding(owner)), "pairing the same RCU again changed the binding");
                })
                .thenExecute(() -> {
                    RcuScene.stand(owner, second);
                    RcuScene.rightClick(owner, second, true);
                    check(ids[1].equals(RcuScene.heldBinding(owner)),
                            "pairing with another RCU did not replace the binding");
                    check(Component.literal("bench").equals(owner.getMainHandItem().get(DataComponents.CUSTOM_NAME)),
                            "replacing the binding removed another component");
                })
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    /** The remodel under review is the same RCU with another look (docs/PLANO-REMODELAGEM-VISUAL.md). */
    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "pairing_preview_block", timeoutTicks = 200)
    public static void thePreviewBlockIsAnRcuThatPairsTakesUpgradesAndDropsItself(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = new BlockPos(3220, 100, 3000);
        RcuScene.force(level, pos, 1);
        ServerPlayer owner = RcuScene.placer(level);
        BlockState preview = ModContent.NEW_REMOTE_CONTROL_UNIT.get().defaultBlockState();
        level.setBlock(pos, preview, 3);
        ModContent.NEW_REMOTE_CONTROL_UNIT.get().setPlacedBy(level, pos, preview, owner, ItemStack.EMPTY);
        RcuScene.hold(owner, RcuScene.controller(null));

        helper.startSequence()
                .thenWaitUntil(() -> check(RcuScene.unitId(level, pos) != null, "identity not assigned yet"))
                .thenExecute(() -> {
                    RcuScene.stand(owner, pos);
                    RcuScene.rightClick(owner, pos, true);
                    check(RcuScene.unitId(level, pos).equals(RcuScene.heldBinding(owner)),
                            "the controller is not bound to the preview RCU");
                    check(aimedAt(level, pos, 3, 15) && !aimedAt(level, pos, 8, 27), "without an antenna the dipoles stand");
                    RcuScene.unit(level, pos).upgrades().setItem(UpgradeType.ANTENNA.slot(),
                            new ItemStack(ModContent.COPPER_ANTENNA.get()));
                    check(!aimedAt(level, pos, 3, 15), "the outline still has the sunk dipoles");
                    check(aimedAt(level, pos, 8, 27), "the outline misses the antenna");
                    check(level.getBlockState(pos).getCollisionShape(level, pos).max(Direction.Axis.Y) == 14 / 16.0,
                            "an antenna must not collide, nor must sunk dipoles");
                    BlockState original = ModContent.REMOTE_CONTROL_UNIT.get().defaultBlockState();
                    check(original.getShape(level, pos).max(Direction.Axis.Y) == 1.0, "the original's dipoles stand");
                    check(original.setValue(RemoteControlUnitBlock.ANTENNA, 1).getShape(level, pos).max(Direction.Axis.Y) == 14 / 16.0,
                            "the original's outline still has the sunk dipoles");
                    check(level.getBlockState(pos).getValue(RemoteControlUnitBlock.ANTENNA) == 1,
                            "the block state does not show the antenna");
                    var drops = Block.getDrops(level.getBlockState(pos), level, pos, level.getBlockEntity(pos));
                    check(drops.size() == 1 && drops.getFirst().is(ModContent.NEW_REMOTE_CONTROL_UNIT_ITEM.get()),
                            "the preview RCU must drop itself: " + drops);
                })
                .thenExecute(() -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3))
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    /** Whether a look along z meets the block's outline {@code x}, {@code y} model pixels from its corner. */
    private static boolean aimedAt(ServerLevel level, BlockPos pos, double x, double y) {
        Vec3 from = Vec3.atLowerCornerOf(pos).add(x / 16, y / 16, -1);
        return level.getBlockState(pos).getShape(level, pos).clip(from, from.add(0, 0, 3), pos) != null;
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "pairing_private", timeoutTicks = 200)
    public static void aStrangerCannotPairWithAPrivateInstallationAndTheBindingSurvivesSaving(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = new BlockPos(3220, 100, 3000);
        RcuScene.force(level, pos, 1);
        ServerPlayer owner = RcuScene.placer(level);
        ServerPlayer stranger = RcuScene.placer(level);
        RcuScene.placeUnit(level, pos, owner);
        RcuScene.hold(stranger, RcuScene.controller(null));
        RcuScene.hold(owner, RcuScene.controller(null));
        UUID[] id = new UUID[1];

        helper.startSequence()
                .thenWaitUntil(() -> {
                    check(RcuScene.unitId(level, pos) != null, "identity not assigned yet");
                    id[0] = RcuScene.unitId(level, pos);
                })
                .thenExecute(() -> {
                    RemoteControlUnitBlockEntity unit = RcuScene.unit(level, pos);
                    RcuRegistry.applyAccess(level.getServer(), unit, AccessMode.PRIVATE, Set.of());
                    RcuScene.stand(stranger, pos);
                    RcuScene.rightClick(stranger, pos, true);
                    check(RcuScene.heldBinding(stranger) == null, "a stranger bound a controller to a private RCU");

                    RcuScene.stand(owner, pos);
                    RcuScene.rightClick(owner, pos, true);
                    check(id[0].equals(RcuScene.heldBinding(owner)), "the owner could not pair with their own RCU");
                })
                .thenExecute(() -> {
                    RegistryOps<Tag> ops = RegistryOps.create(NbtOps.INSTANCE, level.registryAccess());
                    ItemStack held = owner.getMainHandItem();
                    Tag saved = ItemStack.CODEC.encodeStart(ops, held).getOrThrow();
                    ItemStack loaded = ItemStack.CODEC.parse(ops, saved).getOrThrow();
                    check(id[0].equals(PairableItems.boundRcu(loaded)),
                            "the binding did not survive a save and load of the item");
                    check(PairableItems.isPairable(loaded), "the item lost its kind across save and load");
                })
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }
}
