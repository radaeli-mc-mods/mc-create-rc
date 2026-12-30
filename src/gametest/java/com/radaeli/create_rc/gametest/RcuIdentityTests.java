package com.radaeli.create_rc.gametest;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.radaeli.create_rc.rcu.AccessMode;
import com.radaeli.create_rc.rcu.RcuEntry;
import com.radaeli.create_rc.rcu.RcuLocation;
import com.radaeli.create_rc.rcu.RcuSavedData;
import com.radaeli.create_rc.rcu.RemoteControlUnitBlockEntity;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper.AssemblyTransform;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static com.radaeli.create_rc.gametest.RcuScene.check;

/**
 * RCU identity: placement, destruction, copies, persistence, assembly and disassembly.
 * Each test has its own batch: members of one batch run side by side, while {@link RcuScene} keeps
 * forced chunks and sublevel tickets in static lists that {@code releaseAll} clears for everyone.
 */
@PrefixGameTestTemplate(false)
public final class RcuIdentityTests {
    private static final String TEMPLATE = "empty";

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "rcu_placement", timeoutTicks = 200)
    public static void placementAssignsIdentityAndIndexesTheLocation(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = new BlockPos(3000, 100, 3000);
        RcuScene.force(level, pos, 1);
        ServerPlayer owner = RcuScene.placer(level);
        RcuScene.placeUnit(level, pos, owner);

        helper.startSequence()
                .thenWaitUntil(() -> check(RcuScene.unitId(level, pos) != null, "identity not assigned yet"))
                .thenExecute(() -> {
                    UUID id = RcuScene.unitId(level, pos);
                    RcuEntry entry = RcuScene.entry(level, id);
                    check(entry != null, "identity " + id + " is missing from the index");
                    check(entry.location().equals(RcuScene.location(level, pos)),
                            "indexed at " + entry.location() + ", expected " + RcuScene.location(level, pos));
                    check(owner.getUUID().equals(entry.owner()), "owner was not recorded");
                    check(entry.accessMode() == AccessMode.PUBLIC, "a new RCU must start as PUBLIC");
                    check(entry.sublevelId() == null, "a static RCU must not reference a sublevel");
                })
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "rcu_destroy", timeoutTicks = 200)
    public static void destroyingInvalidatesTheIdentityAndANewUnitGetsANewOne(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = new BlockPos(3010, 100, 3000);
        RcuScene.force(level, pos, 1);
        RcuScene.placeUnit(level, pos, null);
        UUID[] first = new UUID[1];

        helper.startSequence()
                .thenWaitUntil(() -> check(RcuScene.unitId(level, pos) != null, "identity not assigned yet"))
                .thenExecute(() -> {
                    first[0] = RcuScene.unitId(level, pos);
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                    check(RcuScene.entry(level, first[0]) == null, "destroyed RCU is still indexed");
                    check(RcuScene.index(level).idAt(RcuScene.location(level, pos)).isEmpty(),
                            "destroyed RCU still owns its location");
                    RcuScene.placeUnit(level, pos, null);
                })
                .thenWaitUntil(() -> {
                    UUID now = RcuScene.unitId(level, pos);
                    check(now != null && !now.equals(first[0]), "the new RCU has no identity of its own yet");
                })
                .thenExecute(() -> check(RcuScene.entry(level, RcuScene.unitId(level, pos)) != null,
                        "the new RCU is not indexed"))
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "rcu_copy", timeoutTicks = 200)
    public static void aCopiedUnitGetsItsOwnIdentityAndTheOriginalKeepsIts(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos original = new BlockPos(3020, 100, 3000);
        BlockPos copy = new BlockPos(3030, 100, 3000);
        RcuScene.force(level, original, 1);
        RcuScene.force(level, copy, 1);
        ServerPlayer owner = RcuScene.placer(level);
        RcuScene.placeUnit(level, original, owner);
        UUID[] originalId = new UUID[1];
        UUID[] copyId = new UUID[1];

        helper.startSequence()
                .thenWaitUntil(() -> check(RcuScene.unitId(level, original) != null, "original not registered"))
                .thenExecute(() -> {
                    originalId[0] = RcuScene.unitId(level, original);
                    CompoundTag saved = RcuScene.unit(level, original).saveWithFullMetadata(level.registryAccess());
                    // Placing a copied block: the block state appears first, then its NBT is applied.
                    level.setBlock(copy, RcuScene.UNIT_STATE, 3);
                    RcuScene.unit(level, copy).loadWithComponents(saved, level.registryAccess());
                })
                .thenWaitUntil(() -> {
                    UUID now = RcuScene.unitId(level, copy);
                    check(now != null && !now.equals(originalId[0]), "the copy still carries the original identity");
                    copyId[0] = now;
                })
                .thenExecute(() -> {
                    check(originalId[0].equals(RcuScene.unitId(level, original)), "the original lost its identity");
                    check(RcuScene.entry(level, originalId[0]).location().equals(RcuScene.location(level, original)),
                            "the original's entry moved away from it");
                    RcuEntry copied = RcuScene.entry(level, copyId[0]);
                    check(copied != null, "the copy is not indexed");
                    check(copied.location().equals(RcuScene.location(level, copy)), "the copy is indexed elsewhere");
                    check(owner.getUUID().equals(copied.owner()), "the copy kept no owner from its NBT");
                })
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "rcu_persistence", timeoutTicks = 100)
    public static void theIndexSurvivesASaveAndReload(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = new BlockPos(3040, 100, 3000);
        RcuScene.force(level, pos, 1);
        RcuScene.placeUnit(level, pos, RcuScene.placer(level));

        // Every field, including the optional ones left empty, in a standalone store.
        UUID fullId = UUID.randomUUID();
        UUID bareId = UUID.randomUUID();
        RcuSavedData standalone = new RcuSavedData();
        standalone.index().put(new RcuEntry(fullId, UUID.randomUUID(), AccessMode.SHARED,
                Set.of(UUID.randomUUID(), UUID.randomUUID()),
                new RcuLocation(Level.NETHER.location().toString(), 5, 70, -9), UUID.randomUUID()).withName("Falcon"));
        standalone.index().put(new RcuEntry(bareId, null, AccessMode.PUBLIC, Set.of(),
                new RcuLocation(Level.OVERWORLD.location().toString(), 0, 0, 0), null));

        helper.startSequence()
                .thenWaitUntil(() -> check(RcuScene.unitId(level, pos) != null, "identity not assigned yet"))
                .thenExecute(() -> {
                    CompoundTag tag = standalone.save(new CompoundTag(), level.registryAccess());
                    RcuSavedData reloaded = RcuSavedData.FACTORY.deserializer().apply(tag, level.registryAccess());
                    check(new HashSet<>(reloaded.index().entries()).equals(new HashSet<>(standalone.index().entries())),
                            "standalone index changed across save and reload");
                    check(reloaded.index().find(fullId).orElseThrow().equals(standalone.index().find(fullId).orElseThrow()),
                            "optional fields were lost");
                    check(reloaded.index().find(bareId).orElseThrow().owner() == null,
                            "an absent owner was read back as a value");

                    // The live index, as the server would write it at save time.
                    RcuSavedData live = level.getServer().overworld().getDataStorage()
                            .computeIfAbsent(RcuSavedData.FACTORY, RcuSavedData.DATA_NAME);
                    CompoundTag liveTag = live.save(new CompoundTag(), level.registryAccess());
                    RcuSavedData liveReloaded = RcuSavedData.FACTORY.deserializer().apply(liveTag,
                            level.registryAccess());
                    check(new HashSet<>(liveReloaded.index().entries()).equals(new HashSet<>(live.index().entries())),
                            "the live index changed across save and reload");
                })
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "rcu_assembly", timeoutTicks = 300)
    public static void assemblyMovesTheIdentityIntoTheSublevelAndDisassemblyBringsItBack(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos origin = new BlockPos(3100, 100, 3000);
        RcuScene.force(level, origin, 3);
        RcuScene.placeUnit(level, origin.above(), RcuScene.placer(level));
        RcuScene.Vehicle[] vehicle = new RcuScene.Vehicle[1];
        UUID[] id = new UUID[1];
        // Clear of the vehicle's own footprint in the world, so the unit does not land inside it.
        BlockPos dropped = origin.offset(20, 1, 0);

        helper.startSequence()
                .thenWaitUntil(() -> {
                    check(RcuScene.unitId(level, origin.above()) != null, "identity not assigned yet");
                    id[0] = RcuScene.unitId(level, origin.above());
                })
                .thenExecute(() -> {
                    vehicle[0] = RcuScene.assemble(level, origin);
                    RcuEntry entry = RcuScene.entry(level, id[0]);
                    check(entry != null, "identity lost during assembly");
                    check(vehicle[0].sublevelId().equals(entry.sublevelId()),
                            "indexed under sublevel " + entry.sublevelId() + ", expected " + vehicle[0].sublevelId());
                    check(entry.location().equals(RcuScene.location(level, vehicle[0].plotUnit())),
                            "indexed at " + entry.location() + ", expected the plot position");
                    check(id[0].equals(RcuScene.unitId(level, vehicle[0].plotUnit())),
                            "the block in the sublevel carries another identity");
                    check(RcuScene.index(level).idAt(RcuScene.location(level, vehicle[0].worldUnit())).isEmpty(),
                            "the world position still owns the identity after assembly");
                })
                .thenExecuteAfter(2, () -> {
                    RcuEntry entry = RcuScene.entry(level, id[0]);
                    check(entry != null && vehicle[0].sublevelId().equals(entry.sublevelId()),
                            "the sublevel link changed after a tick");
                    check(entry.location().equals(RcuScene.location(level, vehicle[0].plotUnit())),
                            "the location changed after a tick");
                })
                .thenExecute(() -> {
                    // The plot must still hold a chunk holder where the unit sits before Sable moves it out.
                    ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
                    ChunkPos plotChunk = new ChunkPos(vehicle[0].plotUnit());
                    check(container.getChunkHolder(plotChunk) != null, "no plot holder at " + plotChunk);
                    // Sable's own move primitive, taking the unit out of the plot to a free spot in the world.
                    AssemblyTransform back = new AssemblyTransform(vehicle[0].plotUnit(), dropped,
                            0, Rotation.NONE, level);
                    RcuScene.move(level, back, vehicle[0].plotUnit());
                    check(level.getBlockState(vehicle[0].plotUnit()).isAir(), "the unit was not removed from the plot");
                    check(id[0].equals(RcuScene.unitId(level, dropped)),
                            "the unit did not keep its identity on disassembly");
                })
                .thenExecuteAfter(2, () -> {
                    RcuEntry entry = RcuScene.entry(level, id[0]);
                    check(entry != null, "identity lost during disassembly");
                    check(entry.sublevelId() == null, "a static unit still references a sublevel");
                    check(entry.location().equals(RcuScene.location(level, dropped)),
                            "indexed at " + entry.location() + " after disassembly");
                    check(RcuScene.index(level).idAt(RcuScene.location(level, vehicle[0].plotUnit())).isEmpty(),
                            "the plot position still owns the identity");
                })
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "rcu_diagnostics", timeoutTicks = 100)
    public static void diagnosticsReportTheIndexAndTheBlockAgree(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = new BlockPos(3050, 100, 3000);
        RcuScene.force(level, pos, 1);
        RcuScene.placeUnit(level, pos, null);
        CommandSourceStack source = level.getServer().createCommandSourceStack();
        String at = "create_rc rcu at " + pos.getX() + " " + pos.getY() + " " + pos.getZ();

        helper.startSequence()
                .thenWaitUntil(() -> check(RcuScene.unitId(level, pos) != null, "identity not assigned yet"))
                .thenExecute(() -> {
                    try {
                        check(level.getServer().getCommands().getDispatcher().execute(at, source) == 1,
                                "the block and the index disagree at " + pos);
                        check(level.getServer().getCommands().getDispatcher()
                                        .execute("create_rc rcu info not-a-uuid", source) == 0,
                                "an invalid id was accepted");
                    } catch (CommandSyntaxException syntax) {
                        throw new GameTestAssertException(syntax.getMessage());
                    }
                })
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }
}
