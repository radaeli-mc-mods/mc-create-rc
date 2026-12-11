package com.radaeli.create_rc.client.transmitter;

import com.radaeli.create_rc.transmitter.net.ConfigPayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import com.simibubi.create.AllBlocks;

/**
 * Learn mode on the client (C9): the player right-clicks a Redstone Link, then presses a button or pushes an axis of
 * the raised transmitter, and the server writes the link's pair there ({@link ConfigPayloads.Learn}). While it is on,
 * the use key reaches the world so the link can be clicked, but clicks never place or open anything, and the
 * controller sends nothing to the receivers (the buttons only choose a slot).
 *
 * <p>Start it with {@link #begin()} (the configuration screen's button; it raises the transmitter if it is down and
 * the screen should close); it ends with {@link #end()}, the configure key, any screen opening after the game was
 * seen without one, or the transmitter being lowered. State for the screen: {@link #active()}, {@link #selectedLink()}.
 * Client thread only.
 */
public final class TransmitterLearnMode {
    private static boolean active;
    /** Asked to begin while the transmitter was down: starts once it is up. */
    private static boolean pending;
    /** The game has been seen without a screen since learn mode was asked for. */
    private static boolean sawNoScreen;
    @Nullable
    private static BlockPos link;

    private TransmitterLearnMode() {
    }

    /** Asks for learn mode: now if the transmitter is raised, otherwise once it is. */
    public static void begin() {
        if (active || pending) {
            return;
        }
        sawNoScreen = Minecraft.getInstance().screen == null;
        if (TransmitterPoses.ownCaptures()) {
            start();
        } else {
            pending = true;
            TransmitterPoses.toggle();
        }
    }

    public static void end() {
        pending = false;
        link = null;
        if (active) {
            active = false;
            PacketDistributor.sendToServer(new ConfigPayloads.LearnMode(false));
        }
    }

    /** Whether learn mode is on (the use key reaches the world, the receivers hear nothing). */
    public static boolean active() {
        return active;
    }

    /** Whether it is on or about to be. */
    public static boolean wanted() {
        return active || pending;
    }

    /** The Redstone Link the player chose, or {@code null}. */
    @Nullable
    public static BlockPos selectedLink() {
        return link;
    }

    private static void start() {
        pending = false;
        active = true;
        link = null;
        PacketDistributor.sendToServer(new ConfigPayloads.LearnMode(true));
    }

    /** Every tick, after the controller. */
    static void tick() {
        if (!wanted()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen == null) {
            sawNoScreen = true;
        } else if (sawNoScreen) {
            end();
            return;
        }
        if (pending && TransmitterPoses.ownCaptures()) {
            start();
        } else if (active && !TransmitterPoses.ownCaptures()) {
            end();
        }
    }

    /** A button or axis direction was chosen: tells the server to write the link's pair to {@code slotRef}. */
    static void learn(String slotRef) {
        if (active && link != null) {
            PacketDistributor.sendToServer(new ConfigPayloads.Learn(link, slotRef));
        }
    }

    static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!active || !event.getLevel().isClientSide()) {
            return;
        }
        BlockPos pos = event.getPos();
        Block block = event.getLevel().getBlockState(pos).getBlock();
        if (block == AllBlocks.REDSTONE_LINK.get()) {
            link = pos.immutable();
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }

    static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (active && event.getLevel().isClientSide()) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
        }
    }

    static void clear() {
        active = false;
        pending = false;
        link = null;
    }
}
