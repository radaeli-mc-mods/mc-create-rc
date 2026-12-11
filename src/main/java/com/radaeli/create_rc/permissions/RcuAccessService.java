package com.radaeli.create_rc.permissions;

import com.mojang.authlib.GameProfile;
import com.radaeli.create_rc.rcu.AccessMode;
import com.radaeli.create_rc.rcu.RcuEntry;
import com.radaeli.create_rc.rcu.RcuRegistry;
import com.radaeli.create_rc.rcu.RemoteControlUnitBlockEntity;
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
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Server-authoritative logic for the RCU permissions screen. Mirrors {@link AccessCommands} so the GUI and
 * commands enforce the exact same ownership, reach, and revocation rules.
 */
public final class RcuAccessService {
    private static final double SUBLEVEL_REACH_MARGIN = 2.0;

    private RcuAccessService() {
    }

    public static void openScreen(ServerPlayer player, ServerLevel level, BlockPos pos) {
        RemoteControlUnitBlockEntity unit = RcuRegistry.unitAt(level, pos);
        if (unit == null || unit.rcuId() == null) {
            player.displayClientMessage(Component.translatable("command.create_rc.access.not_indexed", pos.toShortString()), true);
            return;
        }
        MinecraftServer server = level.getServer();
        if (RcuRegistry.isRetired(server, unit.rcuId())) {
            player.displayClientMessage(Component.translatable("message.create_rc.rcu.retired"), true);
            return;
        }
        Optional<RcuEntry> entry = PermissionService.entry(server, unit.rcuId());
        if (entry.isEmpty()) {
            player.displayClientMessage(Component.translatable("command.create_rc.access.not_indexed", pos.toShortString()), true);
            return;
        }
        PacketDistributor.sendToPlayer(player, snapshot(server, player, entry.get(), "", "", false));
    }

    public static RcuAccessPayloads.Snapshot setMode(ServerPlayer player, UUID rcuId, int modeOrdinal) {
        MinecraftServer server = player.server;
        Resolved target = resolveForEdit(server, player, rcuId);
        if (target.error() != null) {
            return target.error();
        }
        AccessMode[] modes = AccessMode.values();
        if (modeOrdinal < 0 || modeOrdinal >= modes.length) {
            return snapshot(server, player, target.entry(), "command.create_rc.access.no_permission", "", true);
        }
        AccessMode mode = modes[modeOrdinal];
        RcuRegistry.applyAccess(server, target.unit(), mode, target.entry().allowedPlayers());
        int closed = PermissionService.reevaluate(server, target.entry().id());
        RcuEntry updated = PermissionService.entry(server, rcuId).orElse(target.entry());
        String key = closed > 0 ? "screen.create_rc.rcu_access.feedback.mode_closed" : "command.create_rc.access.mode_set";
        String arg = closed > 0 ? String.valueOf(closed) : mode.name().toLowerCase(Locale.ROOT);
        RcuAccessPayloads.Snapshot snap = snapshot(server, player, updated, key, arg, false);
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
            RcuAccessPayloads.Snapshot snap = snapshot(server, player, target.entry(),
                    "command.create_rc.access.unknown_player", name, true);
            PacketDistributor.sendToPlayer(player, snap);
            return snap;
        }
        Optional<GameProfile> profile = AccessCommands.findProfile(server, name);
        if (profile.isEmpty()) {
            RcuAccessPayloads.Snapshot snap = snapshot(server, player, target.entry(),
                    "command.create_rc.access.unknown_player", name, true);
            PacketDistributor.sendToPlayer(player, snap);
            return snap;
        }
        UUID addedId = profile.get().getId();
        String resolvedName = profile.get().getName();
        Set<UUID> allowed = new LinkedHashSet<>(target.entry().allowedPlayers());
        if (allowed.contains(addedId)) {
            RcuAccessPayloads.Snapshot snap = snapshot(server, player, target.entry(),
                    "command.create_rc.access.already_allowed", resolvedName, true);
            PacketDistributor.sendToPlayer(player, snap);
            return snap;
        }
        if (allowed.size() >= RcuAccess.MAX_ALLOWED_PLAYERS) {
            RcuAccessPayloads.Snapshot snap = snapshot(server, player, target.entry(),
                    "command.create_rc.access.list_full", String.valueOf(RcuAccess.MAX_ALLOWED_PLAYERS), true);
            PacketDistributor.sendToPlayer(player, snap);
            return snap;
        }
        allowed.add(addedId);
        RcuRegistry.applyAccess(server, target.unit(), target.entry().accessMode(), allowed);
        RcuEntry updated = PermissionService.entry(server, rcuId).orElse(target.entry());
        RcuAccessPayloads.Snapshot snap = snapshot(server, player, updated,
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
            RcuAccessPayloads.Snapshot snap = snapshot(server, player, target.entry(),
                    "command.create_rc.access.not_allowed", name, true);
            PacketDistributor.sendToPlayer(player, snap);
            return snap;
        }
        RcuRegistry.applyAccess(server, target.unit(), target.entry().accessMode(), allowed);
        int closed = PermissionService.reevaluate(server, rcuId);
        RcuEntry updated = PermissionService.entry(server, rcuId).orElse(target.entry());
        String key = closed > 0 ? "screen.create_rc.rcu_access.feedback.revoked_closed" : "command.create_rc.access.allowed_removed";
        String arg = closed > 0 ? name + " (" + closed + ")" : name;
        RcuAccessPayloads.Snapshot snap = snapshot(server, player, updated, key, arg, false);
        PacketDistributor.sendToPlayer(player, snap);
        return snap;
    }

    static RcuAccessPayloads.Snapshot snapshot(MinecraftServer server, ServerPlayer viewer, RcuEntry entry,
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
                entry.id().toString().substring(0, 8),
                AccessCommands.ownerName(server, entry.owner()),
                entry.sublevelId() != null,
                pilots,
                observers,
                entry.accessMode().ordinal(),
                canEdit,
                allowed,
                feedbackKey,
                feedbackArg,
                feedbackError
        );
    }

    private record Resolved(@Nullable RcuEntry entry, @Nullable RemoteControlUnitBlockEntity unit,
                            @Nullable RcuAccessPayloads.Snapshot error) {
    }

    private static Resolved resolveForEdit(MinecraftServer server, ServerPlayer player, UUID rcuId) {
        Optional<RcuEntry> found = PermissionService.entry(server, rcuId);
        if (found.isEmpty()) {
            RcuAccessPayloads.Snapshot err = new RcuAccessPayloads.Snapshot(
                    rcuId, rcuId.toString().substring(0, 8), "-", false, 0, 0, 0, false,
                    List.of(), "message.create_rc.session.unknown_rcu", "", true);
            PacketDistributor.sendToPlayer(player, err);
            return new Resolved(null, null, err);
        }
        RcuEntry entry = found.get();
        ServerLevel level = RcuRegistry.levelOf(server, entry);
        BlockPos pos = RcuRegistry.blockPosOf(entry);
        RemoteControlUnitBlockEntity unit = level == null ? null : RcuRegistry.unitAt(level, pos);
        if (unit == null) {
            RcuAccessPayloads.Snapshot err = snapshot(server, player, entry,
                    "command.create_rc.access.no_unit", pos.toShortString(), true);
            PacketDistributor.sendToPlayer(player, err);
            return new Resolved(null, null, err);
        }
        if (!withinReach(player, level, pos, entry.sublevelId())) {
            RcuAccessPayloads.Snapshot err = snapshot(server, player, entry,
                    "command.create_rc.access.out_of_reach", pos.toShortString(), true);
            PacketDistributor.sendToPlayer(player, err);
            return new Resolved(null, null, err);
        }
        if (!RcuAccess.mayConfigure(entry.owner(), player.getUUID(),
                player.hasPermissions(Commands.LEVEL_GAMEMASTERS))) {
            RcuAccessPayloads.Snapshot err = snapshot(server, player, entry,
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
        Vec3 center = Vec3.atCenterOf(pos);
        double maxReach = AccessCommands.REACH;
        if (sublevelId != null) {
            SubLevelContainer container = SubLevelContainer.getContainer(level);
            if (container != null && container.getSubLevel(sublevelId) instanceof SubLevel subLevel) {
                center = subLevel.logicalPose().transformPosition(center);
                maxReach += SUBLEVEL_REACH_MARGIN;
            }
        }
        return player.position().distanceToSqr(center) <= maxReach * maxReach;
    }
}
