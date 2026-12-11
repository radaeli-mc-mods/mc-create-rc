package com.radaeli.create_rc.gametest;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.radaeli.create_rc.control.RemoteSignalRouter;
import com.radaeli.create_rc.loading.LoadingConfig;
import com.radaeli.create_rc.pairing.PairableItems;
import com.radaeli.create_rc.pairing.RcuBinding;
import com.radaeli.create_rc.registry.ModContent;
import com.radaeli.create_rc.rcu.RcuEntry;
import com.radaeli.create_rc.rcu.RcuIndex;
import com.radaeli.create_rc.rcu.RcuLocation;
import com.radaeli.create_rc.rcu.RcuRegistry;
import com.radaeli.create_rc.rcu.RemoteControlUnitBlock;
import com.radaeli.create_rc.rcu.RemoteControlUnitBlockEntity;
import com.radaeli.create_rc.rcu.UpgradeType;
import com.radaeli.create_rc.session.SessionRegistry;
import com.simibubi.create.AllItems;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper.AssemblyTransform;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.ticket.SubLevelLoadingTicketType;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Unit;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Fixtures shared by the RCU GameTests. Each test works in its own area of the test world. */
final class RcuScene {
    static final BlockState UNIT_STATE = ModContent.REMOTE_CONTROL_UNIT.get().defaultBlockState();

    private static final List<ForcedChunk> FORCED = new ArrayList<>();
    private static final List<HeldSublevel> HELD = new ArrayList<>();

    private record ForcedChunk(ServerLevel level, ChunkPos chunk) {
    }

    private record HeldSublevel(ServerSubLevelContainer container, ServerSubLevel subLevel) {
    }

    /** A sublevel built around an RCU, with the RCU's position before and after assembly. */
    record Vehicle(UUID sublevelId, BlockPos worldUnit, BlockPos plotUnit) {
        /** Where a block that was at {@code worldPos} before the move sits in the plot now. */
        BlockPos inPlot(BlockPos worldPos) {
            return worldPos.offset(plotUnit.subtract(worldUnit));
        }
    }

    private RcuScene() {
    }

    static void check(boolean condition, String message) {
        if (!condition) {
            throw new GameTestAssertException(message);
        }
    }

    /** Vanilla forced chunks keep the fixture loaded for the whole test. */
    static void force(ServerLevel level, BlockPos center, int radius) {
        ChunkPos origin = new ChunkPos(center);
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                ChunkPos chunk = new ChunkPos(origin.x + x, origin.z + z);
                level.setChunkForced(chunk.x, chunk.z, true);
                level.getChunk(chunk.x, chunk.z);
                FORCED.add(new ForcedChunk(level, chunk));
            }
        }
    }

    static void releaseAll() {
        releaseHolds();
        // Closing the sessions first removes their inputs from the receivers; the router then drops anything left over.
        SessionRegistry.clear();
        RemoteSignalRouter.INSTANCE.clear();
        // A failed loading test must not leave its configuration overrides to the next test.
        LoadingConfig.clearOverrides();
    }

    /**
     * Drops only what the fixture itself keeps loaded (forced chunks and sublevel force tickets), leaving sessions
     * in place: from then on, only the mod's own loading keeps an installation alive, as in a real world.
     */
    static void releaseHolds() {
        FORCED.forEach(forced -> forced.level().setChunkForced(forced.chunk().x, forced.chunk().z, false));
        FORCED.clear();
        HELD.forEach(held -> held.container().removeForceLoadTicket(held.subLevel(),
                SubLevelLoadingTicketType.COMMAND_FORCED, Unit.INSTANCE));
        HELD.clear();
    }

    /** The loaded sublevel of a vehicle, or {@code null}. */
    @Nullable
    static ServerSubLevel loaded(ServerLevel level, Vehicle vehicle) {
        return SubLevelContainer.getContainer(level).getSubLevel(vehicle.sublevelId()) instanceof ServerSubLevel sub
                && !sub.isRemoved() ? sub : null;
    }

    /** Drives a vehicle along X at {@code velocityX} blocks per second, holding its altitude and cancelling rotation. */
    static void drive(ServerLevel level, Vehicle vehicle, double velocityX, double altitude) {
        ServerSubLevel subLevel = loaded(level, vehicle);
        if (subLevel == null) {
            return;
        }
        RigidBodyHandle body = RigidBodyHandle.of(subLevel);
        Vector3d wanted = new Vector3d(velocityX, (altitude - subLevel.logicalPose().position().y()) * 4.0, 0);
        Vector3d linear = wanted.sub(body.getLinearVelocity(new Vector3d()), new Vector3d());
        Vector3d angular = body.getAngularVelocity(new Vector3d()).negate();
        body.addLinearAndAngularVelocity(linear, angular);
    }

    static ServerPlayer placer(ServerLevel level) {
        return FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "rcu-tester"));
    }

    /** Moves the player within reach of {@code pos}, as the access commands require. */
    static void stand(ServerPlayer player, BlockPos pos) {
        player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 2.5);
    }

    static ItemStack controller(@Nullable UUID bound) {
        ItemStack stack = AllItems.LINKED_CONTROLLER.asStack();
        if (bound != null) {
            stack.set(ModContent.RCU_BINDING.get(), new RcuBinding(bound));
        }
        return stack;
    }

    static void hold(ServerPlayer player, ItemStack stack) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
    }

    /** The binding of the controller in the player's main hand, read from the server's inventory. */
    @Nullable
    static UUID heldBinding(ServerPlayer player) {
        return PairableItems.boundRcu(player.getMainHandItem());
    }

    /**
     * Fires the block-click event as the game does for the main hand, with the given shift state. Returns
     * the event so a test can read what the handlers claimed.
     */
    static PlayerInteractEvent.RightClickBlock rightClick(ServerPlayer player, BlockPos pos, boolean shift) {
        player.setShiftKeyDown(shift);
        PlayerInteractEvent.RightClickBlock event = new PlayerInteractEvent.RightClickBlock(player,
                InteractionHand.MAIN_HAND, pos, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
        NeoForge.EVENT_BUS.post(event);
        return event;
    }

    /** Runs an access command as {@code player}. Returns the command's result, which is 0 for a refusal. */
    static int command(ServerPlayer player, String command) {
        MinecraftServer server = player.getServer();
        try {
            return server.getCommands().getDispatcher().execute(command, player.createCommandSourceStack());
        } catch (CommandSyntaxException syntax) {
            throw new GameTestAssertException("command rejected: " + command + " (" + syntax.getMessage() + ")");
        }
    }

    /**
     * Places an RCU the way a player would, with the aether antenna installed: most tests stand far from their
     * installation and are about something other than range, which is unlimited with it. The range tests place
     * theirs with {@link #placeBareUnit}.
     */
    static RemoteControlUnitBlockEntity placeUnit(ServerLevel level, BlockPos pos, @Nullable Player placer) {
        RemoteControlUnitBlockEntity unit = placeBareUnit(level, pos, placer);
        unit.upgrades().setItem(UpgradeType.ANTENNA.slot(), new ItemStack(ModContent.AETHER_ANTENNA.get()));
        return unit;
    }

    /** Places an RCU the way a player would: block state, then {@code setPlacedBy}. No antenna. */
    static RemoteControlUnitBlockEntity placeBareUnit(ServerLevel level, BlockPos pos, @Nullable Player placer) {
        level.setBlock(pos, UNIT_STATE, 3);
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof RemoteControlUnitBlock block) {
            block.setPlacedBy(level, pos, state, placer, ItemStack.EMPTY);
        }
        return unit(level, pos);
    }

    static RemoteControlUnitBlockEntity unit(ServerLevel level, BlockPos pos) {
        check(level.getBlockEntity(pos) instanceof RemoteControlUnitBlockEntity, "no RCU block entity at " + pos);
        return (RemoteControlUnitBlockEntity) level.getBlockEntity(pos);
    }

    @Nullable
    static UUID unitId(ServerLevel level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof RemoteControlUnitBlockEntity unit ? unit.rcuId() : null;
    }

    @Nullable
    static RcuEntry entry(ServerLevel level, UUID id) {
        return RcuRegistry.indexOf(level.getServer()).find(id).orElse(null);
    }

    static RcuIndex index(ServerLevel level) {
        return RcuRegistry.indexOf(level.getServer());
    }

    static RcuLocation location(ServerLevel level, BlockPos pos) {
        return new RcuLocation(level.dimension().location().toString(), pos.getX(), pos.getY(), pos.getZ());
    }

    /** Runs Sable's move for one block; a thrown error fails this test instead of stopping the server. */
    static void move(ServerLevel level, AssemblyTransform transform, BlockPos source) {
        try {
            SubLevelAssemblyHelper.moveBlocks(level, transform, List.of(source));
        } catch (RuntimeException error) {
            throw new GameTestAssertException("Sable move failed: " + error);
        }
    }

    /**
     * Builds a 3x3 stone platform centred on {@code origin}, assembles it with the RCU already placed
     * on top, through the same Sable call that Create and the sublevel commands use. The RCU must be
     * registered before this runs; otherwise the move would find an identity that was never assigned.
     */
    static Vehicle assemble(ServerLevel level, BlockPos origin) {
        return assembleWith(level, origin, List.of());
    }

    /** Like {@link #assemble(ServerLevel, BlockPos)}, with more blocks riding in the sublevel, such as receivers. */
    static Vehicle assembleWith(ServerLevel level, BlockPos origin, List<BlockPos> extra) {
        Set<BlockPos> blocks = new HashSet<>();
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                BlockPos floor = origin.offset(x, 0, z);
                level.setBlock(floor, Blocks.STONE.defaultBlockState(), 3);
                blocks.add(floor);
            }
        }
        BlockPos worldUnit = origin.above();
        blocks.add(worldUnit);
        blocks.addAll(extra);
        ServerSubLevel subLevel = SubLevelAssemblyHelper.assembleBlocks(level, origin, blocks,
                new BoundingBox3i(origin.getX() - 1, origin.getY(), origin.getZ() - 1,
                        origin.getX() + 1, origin.getY() + 1, origin.getZ() + 1));
        // Holds the sublevel loaded for the test, the same force-load ticket the POC uses between steps.
        ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
        container.addForceLoadTicket(subLevel, SubLevelLoadingTicketType.COMMAND_FORCED, Unit.INSTANCE);
        HELD.add(new HeldSublevel(container, subLevel));
        BlockPos plotOffset = subLevel.getPlot().getCenterBlock().subtract(origin);
        return new Vehicle(subLevel.getUniqueId(), worldUnit, worldUnit.offset(plotOffset));
    }
}
