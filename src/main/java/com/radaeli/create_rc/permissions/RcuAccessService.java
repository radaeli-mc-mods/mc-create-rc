package com.radaeli.create_rc.permissions;

import com.mojang.authlib.GameProfile;
import com.radaeli.create_rc.loading.LoadingConfig;
import com.radaeli.create_rc.pilot.PilotOutput;
import com.radaeli.create_rc.range.RangeSettings;
import com.radaeli.create_rc.range.RemoteReach;
import com.radaeli.create_rc.rcu.AccessMode;
import com.radaeli.create_rc.rcu.RcuEntry;
import com.radaeli.create_rc.rcu.RcuMenu;
import com.radaeli.create_rc.rcu.RcuRegistry;
import com.radaeli.create_rc.rcu.RemoteControlUnitBlockEntity;
import com.radaeli.create_rc.rcu.UpgradeImpact;
import com.radaeli.create_rc.rcu.UpgradeType;
import com.radaeli.create_rc.session.Session;
import com.radaeli.create_rc.session.SessionRegistry;
import com.radaeli.create_rc.session.SessionState;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Server-authoritative logic for the RCU's screen. Mirrors
 * {@link AccessCommands} so the GUI and commands enforce the exact same ownership, reach, and revocation rules.
 *
 * <p>The screen reads one {@link RcuAccessPayloads.Snapshot}. Right-clicking the RCU opens its {@link RcuMenu} with the
 * first; edits answer with refreshes, and an upgrade that enters or leaves pushes a refresh, at the end of the tick, to
 * the players near the RCU, so a screen open there follows it.
 */
public final class RcuAccessService {
    private static final double SUBLEVEL_REACH_MARGIN = 2.0;
    /** How far from the RCU a player with its screen open still gets refreshes. */
    private static final double REFRESH_RADIUS = 16.0;
    private static final Set<UUID> UPGRADES_CHANGED = new HashSet<>();

    private RcuAccessService() {
    }

    /** Opens the screen of the RCU at {@code pos}, whoever the player is; the screen itself says what they may change. */
    public static boolean openScreen(ServerPlayer player, ServerLevel level, BlockPos pos) {
        RemoteControlUnitBlockEntity unit = RcuRegistry.unitAt(level, pos);
        MinecraftServer server = level.getServer();
        if (unit != null && unit.rcuId() != null && RcuRegistry.isRetired(server, unit.rcuId())) {
            player.displayClientMessage(Component.translatable("message.create_rc.rcu.retired"), true);
            return false;
        }
        Optional<RcuEntry> entry = unit == null || unit.rcuId() == null ? Optional.empty()
                : PermissionService.entry(server, unit.rcuId());
        if (entry.isEmpty()) {
            player.displayClientMessage(Component.translatable("command.create_rc.access.not_indexed", pos.toShortString()), true);
            return false;
        }
        if (!withinReach(player, level, pos, entry.get().sublevelId())) {
            player.displayClientMessage(Component.translatable("command.create_rc.access.out_of_reach", pos.toShortString()), true);
            return false;
        }
        RcuAccessPayloads.Snapshot first = snapshot(server, player, entry.get(), unit, "", "", false);
        player.openMenu(new SimpleMenuProvider((id, inventory, ignored) -> new RcuMenu(id, inventory, unit),
                Component.translatable("block.create_rc.remote_control_unit")), buffer -> {
            buffer.writeBlockPos(pos);
            RcuAccessPayloads.Snapshot.STREAM_CODEC.encode(buffer, first);
        });
        return true;
    }

    /** Sends {@code player} a refresh of {@code entry}, for a screen of it that is open. */
    public static void sendRefresh(ServerPlayer player, RcuEntry entry, @Nullable RemoteControlUnitBlockEntity unit) {
        PacketDistributor.sendToPlayer(player, snapshot(player.server, player, entry, unit, "", "", false));
    }

    /** Notes that the upgrades of {@code rcuId} changed; the refresh goes out at the end of the tick. */
    public static void upgradesChanged(UUID rcuId) {
        UPGRADES_CHANGED.add(rcuId);
    }

    public static void onServerTickPost(ServerTickEvent.Post event) {
        if (UPGRADES_CHANGED.isEmpty()) {
            return;
        }
        MinecraftServer server = event.getServer();
        List<UUID> changed = List.copyOf(UPGRADES_CHANGED);
        UPGRADES_CHANGED.clear();
        for (UUID rcuId : changed) {
            Optional<RcuEntry> entry = PermissionService.entry(server, rcuId);
            ServerLevel level = entry.map(found -> RcuRegistry.levelOf(server, found)).orElse(null);
            if (level == null) {
                continue;
            }
            BlockPos pos = RcuRegistry.blockPosOf(entry.get());
            RemoteControlUnitBlockEntity unit = RcuRegistry.unitAt(level, pos);
            Vec3 center = centerOf(level, pos, entry.get().sublevelId());
            for (ServerPlayer player : level.players()) {
                if (player.position().distanceToSqr(center) <= REFRESH_RADIUS * REFRESH_RADIUS) {
                    sendRefresh(player, entry.get(), unit);
                }
            }
        }
    }

    public static RcuAccessPayloads.Snapshot setMode(ServerPlayer player, UUID rcuId, int modeOrdinal) {
        MinecraftServer server = player.server;
        Resolved target = resolveForEdit(server, player, rcuId);
        if (target.error() != null) {
            return target.error();
        }
        AccessMode[] modes = AccessMode.values();
        if (modeOrdinal < 0 || modeOrdinal >= modes.length) {
            return snapshot(server, player, target.entry(), target.unit(), "command.create_rc.access.no_permission", "", true);
        }
        AccessMode mode = modes[modeOrdinal];
        RcuRegistry.applyAccess(server, target.unit(), mode, target.entry().allowedPlayers());
        int closed = PermissionService.reevaluate(server, target.entry().id());
        RcuEntry updated = PermissionService.entry(server, rcuId).orElse(target.entry());
        String key = closed > 0 ? "screen.create_rc.rcu.disconnected" : "command.create_rc.access.mode_set";
        String arg = closed > 0 ? String.valueOf(closed) : mode.name().toLowerCase(Locale.ROOT);
        RcuAccessPayloads.Snapshot snap = snapshot(server, player, updated, target.unit(), key, arg, false);
        PacketDistributor.sendToPlayer(player, snap);
        return snap;
    }

    public static RcuAccessPayloads.Snapshot addAllowed(ServerPlayer player, UUID rcuId, String rawName) {
        MinecraftServer server = player.server;
        Resolved target = resolveForEdit(server, player, rcuId);
        if (target.error() != null) {
            return target.error();
        }
        String name = rawName == null ? "" : rawName.trim();
        if (name.isEmpty()) {
            RcuAccessPayloads.Snapshot snap = snapshot(server, player, target.entry(), target.unit(),
                    "command.create_rc.access.unknown_player", name, true);
            PacketDistributor.sendToPlayer(player, snap);
            return snap;
        }
        Optional<GameProfile> profile = AccessCommands.findProfile(server, name);
        if (profile.isEmpty()) {
            RcuAccessPayloads.Snapshot snap = snapshot(server, player, target.entry(), target.unit(),
                    "command.create_rc.access.unknown_player", name, true);
            PacketDistributor.sendToPlayer(player, snap);
            return snap;
        }
        UUID addedId = profile.get().getId();
        String resolvedName = profile.get().getName();
        Set<UUID> allowed = new LinkedHashSet<>(target.entry().allowedPlayers());
        if (allowed.contains(addedId)) {
            RcuAccessPayloads.Snapshot snap = snapshot(server, player, target.entry(), target.unit(),
                    "command.create_rc.access.already_allowed", resolvedName, true);
            PacketDistributor.sendToPlayer(player, snap);
            return snap;
        }
        if (allowed.size() >= RcuAccess.MAX_ALLOWED_PLAYERS) {
            RcuAccessPayloads.Snapshot snap = snapshot(server, player, target.entry(), target.unit(),
                    "command.create_rc.access.list_full", String.valueOf(RcuAccess.MAX_ALLOWED_PLAYERS), true);
            PacketDistributor.sendToPlayer(player, snap);
            return snap;
        }
        allowed.add(addedId);
        RcuRegistry.applyAccess(server, target.unit(), target.entry().accessMode(), allowed);
        RcuEntry updated = PermissionService.entry(server, rcuId).orElse(target.entry());
        RcuAccessPayloads.Snapshot snap = snapshot(server, player, updated, target.unit(),
                "command.create_rc.access.allowed_added", resolvedName, false);
        PacketDistributor.sendToPlayer(player, snap);
        return snap;
    }

    public static RcuAccessPayloads.Snapshot revokeAllowed(ServerPlayer player, UUID rcuId, UUID targetPlayer) {
        MinecraftServer server = player.server;
        Resolved target = resolveForEdit(server, player, rcuId);
        if (target.error() != null) {
            return target.error();
        }
        Set<UUID> allowed = new LinkedHashSet<>(target.entry().allowedPlayers());
        String name = AccessCommands.nameOf(server, targetPlayer);
        if (!allowed.remove(targetPlayer)) {
            RcuAccessPayloads.Snapshot snap = snapshot(server, player, target.entry(), target.unit(),
                    "command.create_rc.access.not_allowed", name, true);
            PacketDistributor.sendToPlayer(player, snap);
            return snap;
        }
        RcuRegistry.applyAccess(server, target.unit(), target.entry().accessMode(), allowed);
        int closed = PermissionService.reevaluate(server, rcuId);
        RcuEntry updated = PermissionService.entry(server, rcuId).orElse(target.entry());
        String key = closed > 0 ? "screen.create_rc.rcu.disconnected.player" : "command.create_rc.access.allowed_removed";
        String arg = closed > 0 ? name + " (" + closed + ")" : name;
        RcuAccessPayloads.Snapshot snap = snapshot(server, player, updated, target.unit(), key, arg, false);
        PacketDistributor.sendToPlayer(player, snap);
        return snap;
    }

    /** Names {@code rcuId}, or takes its name away with an empty one, with the same checks as the access settings. */
    public static RcuAccessPayloads.Snapshot rename(ServerPlayer player, UUID rcuId, String typed) {
        MinecraftServer server = player.server;
        Resolved target = resolveForEdit(server, player, rcuId);
        if (target.error() != null) {
            return target.error();
        }
        RcuRegistry.rename(server, target.unit(), typed);
        RcuEntry updated = PermissionService.entry(server, rcuId).orElse(target.entry());
        RcuAccessPayloads.Snapshot snap = snapshot(server, player, updated, target.unit(), "", "", false);
        PacketDistributor.sendToPlayer(player, snap);
        return snap;
    }

    /**
     * Turns the redstone output of {@code rcuId} on or off, with the same reach and ownership checks as the access
     * settings, and updates the block's neighbours at once, so a pilot already flying sees the change.
     */
    public static RcuAccessPayloads.Snapshot setRedstoneOutput(ServerPlayer player, UUID rcuId, boolean enabled) {
        MinecraftServer server = player.server;
        Resolved target = resolveForEdit(server, player, rcuId);
        if (target.error() != null) {
            return target.error();
        }
        RemoteControlUnitBlockEntity unit = target.unit();
        unit.setRedstoneOutput(enabled);
        if (unit.getLevel() instanceof ServerLevel level) {
            PilotOutput.refresh(level, unit.getBlockPos());
        }
        RcuAccessPayloads.Snapshot snap = snapshot(server, player, target.entry(), unit,
                enabled ? "screen.create_rc.rcu.output.feedback.on" : "screen.create_rc.rcu.output.feedback.off",
                "", false);
        PacketDistributor.sendToPlayer(player, snap);
        return snap;
    }

    static RcuAccessPayloads.Snapshot snapshot(MinecraftServer server, ServerPlayer viewer, RcuEntry entry,
                                               @Nullable RemoteControlUnitBlockEntity unit,
                                               String feedbackKey, String feedbackArg, boolean feedbackError) {
        boolean canEdit = RcuAccess.mayConfigure(entry.owner(), viewer.getUUID(),
                viewer.hasPermissions(Commands.LEVEL_GAMEMASTERS));
        int pilots = 0;
        int observers = 0;
        Set<UUID> activePlayers = new LinkedHashSet<>();
        for (Session s : SessionRegistry.pilot().sessions()) {
            if (s.state() == SessionState.ACTIVE && entry.id().equals(s.intent().rcuId())) {
                pilots++;
                activePlayers.add(s.intent().playerId());
            }
        }
        for (Session s : SessionRegistry.fpv().sessions()) {
            if (s.state() == SessionState.ACTIVE && entry.id().equals(s.intent().rcuId())) {
                observers++;
                activePlayers.add(s.intent().playerId());
            }
        }
        List<RcuAccessPayloads.AllowedPlayer> allowed = entry.allowedPlayers().stream()
                .map(id -> new RcuAccessPayloads.AllowedPlayer(id, AccessCommands.nameOf(server, id), activePlayers.contains(id)))
                .sorted(Comparator.comparing(RcuAccessPayloads.AllowedPlayer::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
        return new RcuAccessPayloads.Snapshot(
                entry.id(),
                entry.name(),
                AccessCommands.ownerName(server, entry.owner()),
                entry.sublevelId() != null,
                pilots,
                observers,
                entry.accessMode().ordinal(),
                canEdit,
                allowed,
                upgradeCards(unit),
                unit != null && unit.redstoneOutput(),
                feedbackKey,
                feedbackArg,
                feedbackError
        );
    }

    /**
     * One card per {@link UpgradeType}, in slot order, with what the installed item, or the empty slot, does. Without
     * the block entity (an error answer for an unloaded RCU) every slot reads as empty.
     */
    public static List<RcuAccessPayloads.UpgradeCard> upgradeCards(@Nullable RemoteControlUnitBlockEntity unit) {
        RangeSettings range = LoadingConfig.rangeSettings();
        int nativeRange = RemoteReach.nativeRange();
        List<RcuAccessPayloads.UpgradeCard> cards = new ArrayList<>(UpgradeType.values().length);
        for (UpgradeType type : UpgradeType.values()) {
            ItemStack installed = unit == null ? ItemStack.EMPTY : unit.upgrades().getItem(type.slot()).copy();
            List<RcuAccessPayloads.ImpactLine> lines = type.impact(installed, range, nativeRange).stream()
                    .map(RcuAccessService::toNetwork)
                    .toList();
            cards.add(new RcuAccessPayloads.UpgradeCard(type.translationKey(), installed, lines));
        }
        return cards;
    }

    private static RcuAccessPayloads.ImpactLine toNetwork(UpgradeImpact.Line line) {
        return new RcuAccessPayloads.ImpactLine(line.labelKey(), line.valueKey(), line.args(), line.emphasis().ordinal());
    }

    private record Resolved(@Nullable RcuEntry entry, @Nullable RemoteControlUnitBlockEntity unit,
                            @Nullable RcuAccessPayloads.Snapshot error) {
    }

    private static Resolved resolveForEdit(MinecraftServer server, ServerPlayer player, UUID rcuId) {
        Optional<RcuEntry> found = PermissionService.entry(server, rcuId);
        if (found.isEmpty()) {
            RcuAccessPayloads.Snapshot err = new RcuAccessPayloads.Snapshot(
                    rcuId, "", "-", false, 0, 0, 0, false,
                    List.of(), upgradeCards(null), false, "message.create_rc.session.unknown_rcu", "", true);
            PacketDistributor.sendToPlayer(player, err);
            return new Resolved(null, null, err);
        }
        RcuEntry entry = found.get();
        ServerLevel level = RcuRegistry.levelOf(server, entry);
        BlockPos pos = RcuRegistry.blockPosOf(entry);
        RemoteControlUnitBlockEntity unit = level == null ? null : RcuRegistry.unitAt(level, pos);
        if (unit == null) {
            RcuAccessPayloads.Snapshot err = snapshot(server, player, entry, null,
                    "command.create_rc.access.no_unit", pos.toShortString(), true);
            PacketDistributor.sendToPlayer(player, err);
            return new Resolved(null, null, err);
        }
        if (!withinReach(player, level, pos, entry.sublevelId())) {
            RcuAccessPayloads.Snapshot err = snapshot(server, player, entry, unit,
                    "command.create_rc.access.out_of_reach", pos.toShortString(), true);
            PacketDistributor.sendToPlayer(player, err);
            return new Resolved(null, null, err);
        }
        if (!RcuAccess.mayConfigure(entry.owner(), player.getUUID(),
                player.hasPermissions(Commands.LEVEL_GAMEMASTERS))) {
            RcuAccessPayloads.Snapshot err = snapshot(server, player, entry, unit,
                    "command.create_rc.access.no_permission", "", true);
            PacketDistributor.sendToPlayer(player, err);
            return new Resolved(null, null, err);
        }
        return new Resolved(entry, unit, null);
    }

    /** Whether the player stands within reach of the RCU block at {@code pos}, on a sublevel or not. */
    public static boolean withinReach(ServerPlayer player, ServerLevel level, BlockPos pos) {
        SubLevel containing = Sable.HELPER.getContaining(level, pos);
        return withinReach(player, level, pos, containing == null ? null : containing.getUniqueId());
    }

    private static boolean withinReach(ServerPlayer player, ServerLevel level, BlockPos pos, @Nullable UUID sublevelId) {
        if (player.level() != level) {
            return false;
        }
        double maxReach = AccessCommands.REACH + (sublevelId != null ? SUBLEVEL_REACH_MARGIN : 0);
        return player.position().distanceToSqr(centerOf(level, pos, sublevelId)) <= maxReach * maxReach;
    }

    /** The centre of the RCU block at {@code pos} in world space, following its sublevel when it is on one. */
    private static Vec3 centerOf(ServerLevel level, BlockPos pos, @Nullable UUID sublevelId) {
        Vec3 center = Vec3.atCenterOf(pos);
        if (sublevelId != null) {
            SubLevelContainer container = SubLevelContainer.getContainer(level);
            if (container != null && container.getSubLevel(sublevelId) instanceof SubLevel subLevel) {
                return subLevel.logicalPose().transformPosition(center);
            }
        }
        return center;
    }
}
