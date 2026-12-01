package com.radaeli.create_rc.poc.gametest;

import com.mojang.authlib.GameProfile;
import com.radaeli.create_rc.poc.CreateRcPocMod;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllDataComponents;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.redstone.link.LinkBehaviour;
import com.simibubi.create.content.redstone.link.RedstoneLinkBlock;
import com.simibubi.create.content.redstone.link.RedstoneLinkBlockEntity;
import com.simibubi.create.content.redstone.link.controller.LinkedControllerInputPacket;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import org.joml.Vector3d;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** World fixtures shared by the server-side proofs of concept. */
final class PocScene {
    private final GameTestHelper helper;
    private final List<ForcedChunk> forced = new ArrayList<>();

    private record ForcedChunk(ServerLevel level, ChunkPos chunk) {
    }

    PocScene(GameTestHelper helper) {
        this.helper = helper;
    }

    GameTestHelper helper() {
        return helper;
    }

    static void check(boolean condition, String message) {
        if (!condition) {
            throw new GameTestAssertException(message);
        }
    }

    static void checkEquals(int expected, int actual, String message) {
        check(expected == actual, message + " (expected " + expected + ", got " + actual + ")");
    }

    static void report(String poc, String message) {
        CreateRcPocMod.LOGGER.info("{} RESULT: {}", poc, message);
    }

    /** Vanilla forced chunks, used only to build fixtures. Always released before measuring. */
    void force(ServerLevel level, BlockPos center, int radius) {
        ChunkPos origin = new ChunkPos(center);
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                ChunkPos chunk = new ChunkPos(origin.x + x, origin.z + z);
                level.setChunkForced(chunk.x, chunk.z, true);
                level.getChunk(chunk.x, chunk.z);
                forced.add(new ForcedChunk(level, chunk));
            }
        }
    }

    void unforceAll() {
        forced.forEach(chunk -> chunk.level().setChunkForced(chunk.chunk().x, chunk.chunk().z, false));
        forced.clear();
    }

    static void place(ServerLevel level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, 3);
    }

    static void platform(ServerLevel level, BlockPos center) {
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                place(level, center.offset(x, 0, z), Blocks.STONE.defaultBlockState());
            }
        }
    }

    static void link(ServerLevel level, BlockPos pos, boolean receiver) {
        place(level, pos, AllBlocks.REDSTONE_LINK.getDefaultState()
                .setValue(RedstoneLinkBlock.RECEIVER, receiver)
                .setValue(RedstoneLinkBlock.FACING, Direction.UP));
        initializeLink(level, pos, receiver);
    }

    /** Create attaches the link behaviour on the block entity's first tick. */
    static void awaitLink(ServerLevel level, BlockPos pos) {
        check(BlockEntityBehaviour.get(level, pos, LinkBehaviour.TYPE) != null,
                "waiting for the link behaviour at " + pos);
    }

    /**
     * Create attaches a link's behaviour when the block entity reads its data, which a bare
     * setBlock never does. Reading an empty tag is what placing the item would have done.
     */
    static void initializeLink(ServerLevel level, BlockPos pos, boolean receiver) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("Transmitter", !receiver);
        level.getBlockEntity(pos).loadWithComponents(tag, level.registryAccess());
    }

    static void tune(ServerLevel level, BlockPos pos, Item first, Item second) {
        LinkBehaviour behaviour = BlockEntityBehaviour.get(level, pos, LinkBehaviour.TYPE);
        check(behaviour != null, "no link behaviour at " + pos);
        behaviour.setFrequency(true, new ItemStack(first));
        behaviour.setFrequency(false, new ItemStack(second));
    }

    static int received(ServerLevel level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof RedstoneLinkBlockEntity link) {
            return link.getReceivedSignal();
        }
        throw new GameTestAssertException("no redstone link at " + pos);
    }

    /** A sublevel assembled from the blocks around {@code origin}, with its plot-space mapping. */
    record Vehicle(ServerLevel level, UUID id, BlockPos origin, BlockPos plotOffset) {
        BlockPos inPlot(BlockPos worldPos) {
            return worldPos.offset(plotOffset);
        }

        @Nullable
        ServerSubLevel loaded() {
            return SubLevelContainer.getContainer(level).getSubLevel(id) instanceof ServerSubLevel subLevel
                    && !subLevel.isRemoved() ? subLevel : null;
        }

        ServerSubLevel require() {
            ServerSubLevel subLevel = loaded();
            check(subLevel != null, "sublevel " + id + " is not loaded");
            return subLevel;
        }

        /** Drives the body to a velocity and altitude, cancelling gravity and rotation. */
        void drive(double velocityX, double altitude) {
            ServerSubLevel subLevel = loaded();
            if (subLevel == null) {
                return;
            }
            RigidBodyHandle body = RigidBodyHandle.of(subLevel);
            Vector3d wanted = new Vector3d(velocityX, (altitude - subLevel.logicalPose().position().y()) * 4.0, 0);
            Vector3d linear = wanted.sub(body.getLinearVelocity(new Vector3d()), new Vector3d());
            Vector3d angular = body.getAngularVelocity(new Vector3d()).negate();
            body.addLinearAndAngularVelocity(linear, angular);
        }
    }

    static Vehicle assemble(ServerLevel level, BlockPos origin) {
        Set<BlockPos> blocks = new HashSet<>();
        BlockPos.betweenClosed(origin.offset(-1, 0, -1), origin.offset(1, 2, 1)).forEach(pos -> {
            if (!level.getBlockState(pos).isAir()) {
                blocks.add(pos.immutable());
            }
        });
        ServerSubLevel subLevel = SubLevelAssemblyHelper.assembleBlocks(level, origin, blocks,
                new BoundingBox3i(origin.getX() - 1, origin.getY(), origin.getZ() - 1,
                        origin.getX() + 1, origin.getY() + 2, origin.getZ() + 1));
        BlockPos offset = subLevel.getPlot().getCenterBlock().subtract(origin);
        return new Vehicle(level, subLevel.getUniqueId(), origin, offset);
    }

    /**
     * A server player that is not joined to the world: enough for Create's packet handling.
     * Joined mock players cannot be used because installed mods send them login payloads
     * that a mock connection rejects.
     */
    ServerPlayer pilot(BlockPos pos) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "poc-pilot"));
        player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        return player;
    }

    /** An original Linked Controller whose first button uses the given frequency. */
    static ItemStack controller(ServerPlayer player, Item first, Item second) {
        ItemStack stack = AllItems.LINKED_CONTROLLER.asStack();
        stack.set(AllDataComponents.LINKED_CONTROLLER_ITEMS,
                ItemContainerContents.fromItems(List.of(new ItemStack(first), new ItemStack(second))));
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        return stack;
    }

    /** What the original client sends, handled by Create's own server entry point. */
    static void button(ServerPlayer player, boolean pressed) {
        new LinkedControllerInputPacket(List.of(0), pressed).handle(player);
    }

    static final Item[] FREQUENCY = {Items.STICK, Items.IRON_INGOT};
}
