package com.radaeli.create_rc.poc.gametest;

import com.radaeli.create_rc.poc.CreateRcPocMod;
import com.radaeli.create_rc.poc.TickTimer;
import com.radaeli.create_rc.poc.loading.SubLevelLoader;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static com.radaeli.create_rc.poc.gametest.PocScene.check;
import static com.radaeli.create_rc.poc.gametest.PocScene.report;

/**
 * POC 02: Dynamic Sublevel Loading, in the Nether so that no player keeps the dimension
 * ticking and so that movement forces real terrain generation.
 */
@PrefixGameTestTemplate(false)
public final class SubLevelLoadingTests {
    private static final double SPEED = 40.0;
    private static final int FLIGHT_TICKS = 800;
    private static final UUID HOLDER_A = UUID.randomUUID();
    private static final UUID HOLDER_B = UUID.randomUUID();

    /** Mutable state shared between the steps of one test. */
    private static final class Run {
        private PocScene.Vehicle vehicle;
        private SubLevelLoader.Reference reference;
        private BlockPos hopper;
        private double velocity;
        private double startX;
        private long stepStarted;
        private int itemsAtMark;
        private boolean flying;
        private int ticksNotLoaded;
        private final List<Double> tickMillis = new ArrayList<>();
        private final List<Long> crossedChunks = new ArrayList<>();
    }

    /** A hopper feeding a chest: its progress proves that block entities are ticking. */
    private static Run build(PocScene scene, ServerLevel level, BlockPos origin) {
        Run run = new Run();
        run.hopper = origin.above(2);
        scene.force(level, origin, 2);
        PocScene.platform(level, origin);
        PocScene.place(level, origin.above(), Blocks.CHEST.defaultBlockState());
        PocScene.place(level, run.hopper, Blocks.HOPPER.defaultBlockState()
                .setValue(HopperBlock.FACING, Direction.DOWN));
        Container hopper = (Container) level.getBlockEntity(run.hopper);
        for (int slot = 0; slot < hopper.getContainerSize(); slot++) {
            hopper.setItem(slot, new ItemStack(Items.COBBLESTONE, 64));
        }
        return run;
    }

    private static int moved(Run run) {
        Container chest = (Container) run.vehicle.level()
                .getBlockEntity(run.vehicle.inPlot(run.hopper.below()));
        check(chest != null, "chest missing from the sublevel");
        int total = 0;
        for (int slot = 0; slot < chest.getContainerSize(); slot++) {
            total += chest.getItem(slot).getCount();
        }
        return total;
    }

    @GameTest(templateNamespace = CreateRcPocMod.MOD_ID, template = "empty", batch = "loading_lifecycle",
            timeoutTicks = 4000)
    public static void unloadedStructureIsRecoveredMovedAndReleased(GameTestHelper helper) {
        PocScene scene = new PocScene(helper);
        MinecraftServer server = helper.getLevel().getServer();
        ServerLevel nether = server.getLevel(Level.NETHER);
        ServerSubLevelContainer container = SubLevelContainer.getContainer(nether);
        SubLevelLoader loader = SubLevelLoader.INSTANCE;
        BlockPos origin = new BlockPos(4000, 180, 4000);
        Run run = build(scene, nether, origin);

        helper.onEachTick(() -> {
            if (run.vehicle == null) {
                return;
            }
            run.vehicle.drive(run.velocity, origin.getY());
            if (!run.flying) {
                return;
            }
            run.tickMillis.add(TickTimer.lastTickMillis());
            ServerSubLevel subLevel = run.vehicle.loaded();
            if (subLevel == null) {
                run.ticksNotLoaded++;
            } else {
                long chunk = new ChunkPos(BlockPos.containing(subLevel.logicalPose().position().x(), 0,
                        subLevel.logicalPose().position().z())).toLong();
                if (!run.crossedChunks.contains(chunk)) {
                    run.crossedChunks.add(chunk);
                }
            }
        });

        helper.startSequence()
                .thenExecuteAfter(5, () -> run.vehicle = PocScene.assemble(nether, origin))
                .thenExecuteAfter(10, () -> {
                    ServerSubLevel subLevel = run.vehicle.require();
                    run.reference = loader.register(subLevel,
                            run.vehicle.inPlot(origin).getCenter());
                    // Unload before Sable ever saved the structure: no storage pointer exists yet.
                    scene.unforceAll();
                    run.stepStarted = helper.getTick();
                })
                .thenWaitUntil(() -> check(run.vehicle.loaded() == null, "waiting for the first unload"))
                .thenExecuteAfter(40, () -> {
                    report("POC02", "unloaded " + (helper.getTick() - run.stepStarted - 40)
                            + " ticks after the forced chunks were released");
                    nether.save(null, true, false);
                })
                .thenExecuteAfter(40, () -> {
                    nether.save(null, true, false);
                    check(run.vehicle.loaded() == null, "must still be unloaded");
                    check(container.getAllTickets().isEmpty(), "no force ticket expected yet");
                    run.stepStarted = helper.getTick();
                    loader.acquire(server, run.reference, HOLDER_A);
                    loader.acquire(server, run.reference, HOLDER_B);
                })
                .thenWaitUntil(() -> check(
                        loader.state(run.reference.subLevelId()) == SubLevelLoader.State.LOADED,
                        "waiting for the stored structure to load"))
                .thenExecute(() -> {
                    report("POC02", "recovered from storage in " + (helper.getTick() - run.stepStarted)
                            + " ticks, first located by " + loader.firstSource(run.reference.subLevelId()));
                    run.itemsAtMark = moved(run);
                })
                // Past the 300 ticks after which an empty dimension stops block entities.
                .thenExecuteAfter(360, () -> run.itemsAtMark = moved(run))
                .thenExecuteAfter(80, () -> {
                    check(moved(run) > run.itemsAtMark,
                            "hopper stopped in a dimension without players: " + run.itemsAtMark);
                    report("POC02", "block entities still ticking after 440 ticks without players, items "
                            + run.itemsAtMark + " -> " + moved(run));
                    loader.release(server, run.reference.subLevelId(), HOLDER_B);
                    run.startX = run.vehicle.require().logicalPose().position().x();
                    run.velocity = SPEED;
                    run.flying = true;
                })
                .thenExecuteAfter(FLIGHT_TICKS, () -> {
                    run.flying = false;
                    run.velocity = 0;
                    double distance = run.vehicle.require().logicalPose().position().x() - run.startX;
                    List<Double> sorted = run.tickMillis.stream().sorted().toList();
                    report("POC02", String.format(java.util.Locale.ROOT,
                            "flew %.0f blocks at %.0f m/s, %d chunks crossed, %d ticks not loaded, "
                                    + "server tick ms median %.1f p95 %.1f max %.1f",
                            distance, SPEED, run.crossedChunks.size(), run.ticksNotLoaded,
                            sorted.get(sorted.size() / 2), sorted.get(sorted.size() * 95 / 100),
                            sorted.get(sorted.size() - 1)));
                    check(distance > SPEED * FLIGHT_TICKS / 20.0 * 0.9, "flew only " + distance);
                    check(run.ticksNotLoaded == 0, "structure was lost during flight");
                    check(loader.chunkTicketCount() <= 2, "tickets accumulate: " + loader.chunkTicketCount());
                })
                .thenExecuteAfter(40, () -> {
                    run.startX = run.vehicle.require().logicalPose().position().x();
                    nether.save(null, true, false);
                    loader.release(server, run.reference.subLevelId(), HOLDER_A);
                })
                .thenExecuteAfter(SubLevelLoader.GRACE_TICKS - 10, () -> check(
                        run.vehicle.loaded() != null && loader.requestCount() == 1,
                        "grace period must keep the structure loaded"))
                .thenExecuteAfter(20, () -> {
                    checkNothingHeld(container, loader);
                    run.stepStarted = helper.getTick();
                })
                .thenWaitUntil(() -> check(run.vehicle.loaded() == null, "waiting for unload after release"))
                .thenExecute(() -> {
                    ChunkPos chunk = new ChunkPos(BlockPos.containing(run.startX, 0, origin.getZ()));
                    report("POC02", "after release: no tickets, unloaded again after "
                            + (helper.getTick() - run.stepStarted) + " further ticks; destination chunk "
                            + (nether.getChunkSource().hasChunk(chunk.x, chunk.z) ? "still" : "no longer")
                            + " ticking");
                })
                .thenExecuteAfter(40, () -> {
                    nether.save(null, true, false);
                    run.stepStarted = helper.getTick();
                    loader.acquire(server, run.reference, HOLDER_A);
                })
                .thenWaitUntil(() -> check(run.vehicle.loaded() != null, "waiting for the second recovery"))
                .thenExecute(() -> {
                    double x = run.vehicle.require().logicalPose().position().x();
                    check(Math.abs(x - run.startX) < 16, "restored at " + x + ", expected near " + run.startX);
                    report("POC02", "recovered at its new position (x=" + Math.round(x) + ") in "
                            + (helper.getTick() - run.stepStarted) + " ticks, first located by "
                            + loader.firstSource(run.reference.subLevelId()));
                })
                .thenExecuteAfter(20, () -> container.removeSubLevel(run.vehicle.require(),
                        SubLevelRemovalReason.REMOVED))
                .thenExecuteAfter(5, () -> {
                    check(loader.state(run.reference.subLevelId()) == SubLevelLoader.State.FAILED,
                            "a destroyed structure must fail the request");
                    checkNothingHeld(container, loader, 1);
                    loader.release(server, run.reference.subLevelId(), HOLDER_A);
                })
                .thenExecuteAfter(SubLevelLoader.GRACE_TICKS + 5, () -> {
                    checkNothingHeld(container, loader);
                    loader.unregister(server, run.reference);
                    report("POC02", "destroyed structure failed cleanly; requests, chunk tickets and "
                            + "force tickets all back to zero");
                })
                .thenSucceed();
    }

    private static String legStats(String leg, int radius, Run run) {
        List<Double> sorted = run.tickMillis.stream().sorted().toList();
        return String.format(java.util.Locale.ROOT,
                "radius %d, %s: %d ticks not loaded, server tick ms median %.1f p95 %.1f max %.1f",
                radius, leg, run.ticksNotLoaded, sorted.get(sorted.size() / 2),
                sorted.get(sorted.size() * 95 / 100), sorted.get(sorted.size() - 1));
    }

    private static void checkNothingHeld(ServerSubLevelContainer container, SubLevelLoader loader) {
        checkNothingHeld(container, loader, 0);
    }

    private static void checkNothingHeld(ServerSubLevelContainer container, SubLevelLoader loader, int requests) {
        PocScene.checkEquals(requests, loader.requestCount(), "loader requests");
        PocScene.checkEquals(0, loader.chunkTicketCount(), "chunk tickets");
        check(container.getAllTickets().isEmpty(), "force tickets left: " + container.getAllTickets().keySet());
    }

    /** Profiling data for the proposed simulation radius: the same flight with smaller radii. */
    @GameTest(templateNamespace = CreateRcPocMod.MOD_ID, template = "empty", batch = "loading_radius_2",
            timeoutTicks = 3000)
    public static void flightWithRadiusTwo(GameTestHelper helper) {
        flight(helper, new BlockPos(8000, 180, 8000), 2);
    }

    @GameTest(templateNamespace = CreateRcPocMod.MOD_ID, template = "empty", batch = "loading_radius_1",
            timeoutTicks = 3000)
    public static void flightWithRadiusOne(GameTestHelper helper) {
        flight(helper, new BlockPos(-8000, 180, 8000), 1);
    }

    private static void flight(GameTestHelper helper, BlockPos origin, int radius) {
        PocScene scene = new PocScene(helper);
        MinecraftServer server = helper.getLevel().getServer();
        ServerLevel nether = server.getLevel(Level.NETHER);
        SubLevelLoader loader = SubLevelLoader.INSTANCE;
        Run run = build(scene, nether, origin);
        loader.setSimulationRadius(radius);
        helper.onEachTick(() -> {
            if (run.vehicle == null) {
                return;
            }
            run.vehicle.drive(run.velocity, origin.getY());
            if (run.flying) {
                run.tickMillis.add(TickTimer.lastTickMillis());
                if (run.vehicle.loaded() == null) {
                    run.ticksNotLoaded++;
                }
            }
        });
        helper.startSequence()
                .thenExecuteAfter(5, () -> run.vehicle = PocScene.assemble(nether, origin))
                .thenExecuteAfter(10, () -> {
                    run.reference = loader.register(run.vehicle.require(), run.vehicle.inPlot(origin).getCenter());
                    loader.acquire(server, run.reference, HOLDER_A);
                    scene.unforceAll();
                })
                // Let the surroundings settle so that only movement is measured.
                .thenExecuteAfter(200, () -> {
                    run.velocity = SPEED;
                    run.startX = run.vehicle.require().logicalPose().position().x();
                    run.flying = true;
                })
                .thenExecuteAfter(FLIGHT_TICKS / 2, () -> {
                    report("POC02", legStats("outbound, new terrain", radius, run));
                    run.tickMillis.clear();
                    run.ticksNotLoaded = 0;
                    run.velocity = -SPEED;
                })
                .thenExecuteAfter(FLIGHT_TICKS / 2, () -> {
                    report("POC02", legStats("return, terrain already generated", radius, run));
                    run.flying = false;
                    run.velocity = 0;
                    loader.release(server, run.reference.subLevelId(), HOLDER_A);
                })
                .thenExecuteAfter(SubLevelLoader.GRACE_TICKS + 5, () -> {
                    checkNothingHeld(SubLevelContainer.getContainer(nether), loader);
                    loader.unregister(server, run.reference);
                    loader.setSimulationRadius(SubLevelLoader.SIMULATION_RADIUS);
                })
                .thenSucceed();
    }

    /** Control for the previous test: without resetting the empty-dimension timer. */
    @GameTest(templateNamespace = CreateRcPocMod.MOD_ID, template = "empty", batch = "loading_control",
            timeoutTicks = 1500)
    public static void emptyDimensionStopsBlockEntitiesWithoutTheReset(GameTestHelper helper) {
        PocScene scene = new PocScene(helper);
        MinecraftServer server = helper.getLevel().getServer();
        ServerLevel nether = server.getLevel(Level.NETHER);
        SubLevelLoader loader = SubLevelLoader.INSTANCE;
        BlockPos origin = new BlockPos(-4000, 180, -4000);
        Run run = build(scene, nether, origin);
        helper.onEachTick(() -> {
            if (run.vehicle != null) {
                run.vehicle.drive(0, origin.getY());
            }
        });

        helper.startSequence()
                .thenExecuteAfter(5, () -> run.vehicle = PocScene.assemble(nether, origin))
                .thenExecuteAfter(10, () -> {
                    run.reference = loader.register(run.vehicle.require(), run.vehicle.inPlot(origin).getCenter());
                    loader.setKeepDimensionAwake(false);
                    loader.acquire(server, run.reference, HOLDER_A);
                    scene.unforceAll();
                })
                .thenExecuteAfter(400, () -> run.itemsAtMark = moved(run))
                .thenExecuteAfter(80, () -> {
                    PocScene.checkEquals(run.itemsAtMark, moved(run),
                            "block entities were expected to stop without the reset");
                    report("POC02", "control: without resetEmptyTime the hopper froze at "
                            + run.itemsAtMark + " items while the structure stayed loaded");
                    loader.setKeepDimensionAwake(true);
                })
                .thenExecuteAfter(80, () -> {
                    check(moved(run) > run.itemsAtMark, "hopper did not resume after the reset");
                    loader.release(server, run.reference.subLevelId(), HOLDER_A);
                })
                .thenExecuteAfter(SubLevelLoader.GRACE_TICKS + 5, () -> {
                    checkNothingHeld(SubLevelContainer.getContainer(nether), loader);
                    loader.unregister(server, run.reference);
                })
                .thenSucceed();
    }
}
