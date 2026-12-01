package com.radaeli.create_rc.poc.gametest;

import com.getitemfromblock.create_tweaked_controllers.item.ModDataComponents;
import com.getitemfromblock.create_tweaked_controllers.item.ModItems;
import com.getitemfromblock.create_tweaked_controllers.packet.TweakedLinkedControllerAxisPacket;
import com.getitemfromblock.create_tweaked_controllers.packet.TweakedLinkedControllerButtonPacket;
import com.getitemfromblock.create_tweaked_controllers.packet.TweakedLinkedControllerPacketBase;
import com.radaeli.create_rc.poc.CreateRcPocMod;
import com.radaeli.create_rc.poc.control.RemoteSignalRouter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import static com.radaeli.create_rc.poc.gametest.PocScene.checkEquals;

/**
 * POC 06 (server half): Create: Tweaked Controllers input, buttons and analog axes, routed
 * through the same single entry point. Registered only when the mod is installed.
 */
@PrefixGameTestTemplate(false)
public final class TweakedControllerTests {
    private static final BlockPos TARGET = new BlockPos(2400, 100, 2400);
    private static final BlockPos NEIGHBOUR = TARGET.offset(8, 0, 0);
    private static final BlockPos PILOT = new BlockPos(0, 100, 600);

    /** Button 0, first stick axis (positive) and the first trigger, from the mod's slot layout. */
    private static final int BUTTON_SLOT = 0;
    private static final int STICK_SLOT = 15;
    private static final int TRIGGER_SLOT = 23;
    private static final Item[] BUTTON_FREQUENCY = {Items.STICK, Items.IRON_INGOT};
    private static final Item[] STICK_FREQUENCY = {Items.STICK, Items.GOLD_INGOT};
    private static final Item[] TRIGGER_FREQUENCY = {Items.STICK, Items.COPPER_INGOT};
    private static final Item[][] FREQUENCIES = {BUTTON_FREQUENCY, STICK_FREQUENCY, TRIGGER_FREQUENCY};

    private static ItemStack controller(ServerPlayer player) {
        NonNullList<ItemStack> slots = NonNullList.withSize(50 * 2, ItemStack.EMPTY);
        int[] used = {BUTTON_SLOT, STICK_SLOT, TRIGGER_SLOT};
        for (int i = 0; i < used.length; i++) {
            slots.set(used[i] * 2, new ItemStack(FREQUENCIES[i][0]));
            slots.set(used[i] * 2 + 1, new ItemStack(FREQUENCIES[i][1]));
        }
        ItemStack stack = new ItemStack(ModItems.TWEAKED_LINKED_CONTROLLER.get());
        stack.set(ModDataComponents.TWEAKED_CONTROLLER_ITEMS, ItemContainerContents.fromItems(slots));
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        return stack;
    }

    /** The packet's own handler, minus the network context that a test does not have. */
    private static void send(TweakedLinkedControllerPacketBase packet, ServerPlayer player, ItemStack stack) {
        try {
            Method handle = TweakedLinkedControllerPacketBase.class
                    .getDeclaredMethod("handleItem", ServerPlayer.class, ItemStack.class);
            handle.setAccessible(true);
            handle.invoke(packet, player, stack);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException(failure);
        }
    }

    @GameTest(templateNamespace = CreateRcPocMod.MOD_ID, template = "empty", batch = "tweaked",
            timeoutTicks = 800)
    public static void analogInputKeepsItsPrecision(GameTestHelper helper) {
        PocScene scene = new PocScene(helper);
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        RemoteSignalRouter router = RemoteSignalRouter.INSTANCE;

        scene.force(level, TARGET, 2);
        scene.force(level, PILOT, 1);
        List<BlockPos> links = new ArrayList<>();
        for (BlockPos origin : List.of(TARGET, NEIGHBOUR, PILOT)) {
            PocScene.platform(level, origin);
            for (int i = 0; i < FREQUENCIES.length; i++) {
                BlockPos link = origin.offset(i - 1, 1, 0);
                PocScene.link(level, link, true);
                links.add(link);
            }
        }

        List<PocScene.Vehicle> vehicles = new ArrayList<>();
        // Packets of the held controller, repeated like the original client does.
        int[] axis = {0};
        short[] buttons = {0};
        ServerPlayer[] pilot = new ServerPlayer[1];
        ItemStack[] stack = new ItemStack[1];
        boolean[] sending = {false};
        helper.onEachTick(() -> {
            vehicles.forEach(vehicle -> vehicle.drive(0, vehicle.origin().getY()));
            if (sending[0] && helper.getTick() % 5 == 0) {
                send(new TweakedLinkedControllerButtonPacket(buttons[0]), pilot[0], stack[0]);
                send(new TweakedLinkedControllerAxisPacket(axis[0]), pilot[0], stack[0]);
            }
        });

        helper.startSequence()
                .thenWaitUntil(() -> links.forEach(pos -> PocScene.awaitLink(level, pos)))
                .thenExecute(() -> {
                    for (int i = 0; i < links.size(); i++) {
                        Item[] frequency = FREQUENCIES[i % FREQUENCIES.length];
                        PocScene.tune(level, links.get(i), frequency[0], frequency[1]);
                    }
                })
                .thenExecuteAfter(5, () -> {
                    vehicles.add(PocScene.assemble(level, TARGET));
                    vehicles.add(PocScene.assemble(level, NEIGHBOUR));
                })
                .thenExecuteAfter(20, () -> {
                    pilot[0] = scene.pilot(PILOT);
                    stack[0] = controller(pilot[0]);
                    router.open(server, pilot[0].getUUID(),
                            new RemoteSignalRouter.Target(level.dimension(), vehicles.get(0).id()));
                    buttons[0] = 1;
                    axis[0] = 7 | (11 << 20);
                    sending[0] = true;
                })
                .thenExecuteAfter(10, () -> {
                    check(level, vehicles, 15, 7, 11, "button 15, stick 7, trigger 11");
                    checkEquals(15, PocScene.received(level, PILOT.offset(-1, 1, 0)), "local button");
                    checkEquals(7, PocScene.received(level, PILOT.offset(0, 1, 0)), "local stick");
                    checkEquals(11, PocScene.received(level, PILOT.offset(1, 1, 0)), "local trigger");
                    axis[0] = 3 | (2 << 20);
                    buttons[0] = 0;
                })
                .thenExecuteAfter(10, () -> {
                    check(level, vehicles, 0, 3, 2, "button released, stick 3, trigger 2");
                    axis[0] = 0;
                })
                .thenExecuteAfter(10, () -> {
                    check(level, vehicles, 0, 0, 0, "axes released");
                    axis[0] = 15 | (15 << 20);
                    buttons[0] = 1;
                })
                .thenExecuteAfter(10, () -> {
                    check(level, vehicles, 15, 15, 15, "full deflection");
                    router.close(server, pilot[0].getUUID());
                    check(level, vehicles, 0, 0, 0, "after the session closed");
                    sending[0] = false;
                    PocScene.report("POC06", "server half passed: tweaked buttons and analog axes keep their "
                            + "strength through the router; neighbour vehicle and local behaviour unaffected");
                    scene.unforceAll();
                })
                .thenSucceed();
    }

    private static void check(ServerLevel level, List<PocScene.Vehicle> vehicles, int button, int stick,
                              int trigger, String when) {
        PocScene.Vehicle target = vehicles.get(0);
        PocScene.Vehicle neighbour = vehicles.get(1);
        checkEquals(button, PocScene.received(level, target.inPlot(TARGET.offset(-1, 1, 0))), "button, " + when);
        checkEquals(stick, PocScene.received(level, target.inPlot(TARGET.offset(0, 1, 0))), "stick, " + when);
        checkEquals(trigger, PocScene.received(level, target.inPlot(TARGET.offset(1, 1, 0))), "trigger, " + when);
        for (int i = 0; i < 3; i++) {
            checkEquals(0, PocScene.received(level, neighbour.inPlot(NEIGHBOUR.offset(i - 1, 1, 0))),
                    "neighbour vehicle slot " + i + ", " + when);
        }
    }
}
