package com.radaeli.create_rc.permissions;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.radaeli.create_rc.rcu.AccessMode;
import com.radaeli.create_rc.rcu.RcuEntry;
import com.radaeli.create_rc.rcu.RcuRegistry;
import com.radaeli.create_rc.rcu.RemoteControlUnitBlockEntity;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.GameProfileCache;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/**
 * {@code /create_rc rcu access <pos> show|mode|allow|revoke}. These are the player-facing settings for an
 * RCU. The target is a block position within reach, so the player must actually be next to the unit.
 * Changes are made only by the owner, or by an operator, and every check runs on the server.
 *
 * <p>Command input is interpreted here. The interface is a placeholder until the permission screen is
 * decided (D07 in {@code docs/ARQUITETURA.md}).
 */
public final class AccessCommands {
    /** Reach, in blocks, between the player and the RCU for any access command. */
    public static final double REACH = 6.0;
    private static final int MAX_LISTED = 20;

    private AccessCommands() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> build() {
        return literal("access")
                .then(argument("pos", BlockPosArgument.blockPos())
                        .then(literal("show").executes(AccessCommands::show))
                        .then(literal("mode")
                                .then(literal("public").executes(context -> setMode(context, AccessMode.PUBLIC)))
                                .then(literal("private").executes(context -> setMode(context, AccessMode.PRIVATE)))
                                .then(literal("shared").executes(context -> setMode(context, AccessMode.SHARED))))
                        .then(literal("allow")
                                .then(argument("player", StringArgumentType.word())
                                        .executes(context -> changeList(context, true))))
                        .then(literal("revoke")
                                .then(argument("player", StringArgumentType.word())
                                        .executes(context -> changeList(context, false)))));
    }

    /** An RCU that the player may reach, is indexed, and whose block is loaded. */
    private record Target(ServerPlayer player, ServerLevel level, BlockPos pos,
                          RemoteControlUnitBlockEntity unit, RcuEntry entry) {
        MinecraftServer server() {
            return level.getServer();
        }
    }

    @Nullable
    private static Target resolve(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        if (!(source.getEntity() instanceof ServerPlayer player)) {
            source.sendFailure(Component.translatable("command.create_rc.access.players_only"));
            return null;
        }
        BlockPos pos = BlockPosArgument.getLoadedBlockPos(context, "pos");
        if (player.distanceToSqr(Vec3.atCenterOf(pos)) > REACH * REACH) {
            source.sendFailure(Component.translatable("command.create_rc.access.out_of_reach", pos.toShortString()));
            return null;
        }
        ServerLevel level = source.getLevel();
        RemoteControlUnitBlockEntity unit = RcuRegistry.unitAt(level, pos);
        if (unit == null) {
            source.sendFailure(Component.translatable("command.create_rc.access.no_unit", pos.toShortString()));
            return null;
        }
        Optional<RcuEntry> entry = unit.rcuId() == null ? Optional.empty()
                : PermissionService.entry(source.getServer(), unit.rcuId());
        if (entry.isEmpty()) {
            source.sendFailure(Component.translatable("command.create_rc.access.not_indexed", pos.toShortString()));
            return null;
        }
        return new Target(player, level, pos, unit, entry.get());
    }

    private static boolean mayConfigure(CommandSourceStack source, Target target) {
        return RcuAccess.mayConfigure(
                target.entry().owner(), target.player().getUUID(), source.hasPermission(Commands.LEVEL_GAMEMASTERS));
    }

    private static int show(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        Target target = resolve(context);
        if (target == null) {
            return 0;
        }
        CommandSourceStack source = context.getSource();
        MinecraftServer server = target.server();
        RcuEntry entry = target.entry();
        source.sendSuccess(() -> Component.translatable("command.create_rc.access.show",
                shortId(entry.id()), ownerName(server, entry.owner()), modeName(entry.accessMode())), false);
        if (!entry.allowedPlayers().isEmpty()) {
            source.sendSuccess(() -> Component.translatable("command.create_rc.access.allowed",
                    namesOf(server, entry.allowedPlayers())), false);
        }
        return 1;
    }

    private static int setMode(CommandContext<CommandSourceStack> context, AccessMode mode) throws CommandSyntaxException {
        Target target = resolve(context);
        if (target == null) {
            return 0;
        }
        CommandSourceStack source = context.getSource();
        if (!mayConfigure(source, target)) {
            source.sendFailure(Component.translatable("command.create_rc.access.no_permission"));
            return 0;
        }
        MinecraftServer server = target.server();
        RcuRegistry.applyAccess(server, target.unit(), mode, target.entry().allowedPlayers());
        int closed = PermissionService.reevaluate(server, target.entry().id());
        source.sendSuccess(() -> Component.translatable("command.create_rc.access.mode_set", modeName(mode)), false);
        reportClosed(source, closed);
        return 1;
    }

    private static int changeList(CommandContext<CommandSourceStack> context, boolean add) throws CommandSyntaxException {
        Target target = resolve(context);
        if (target == null) {
            return 0;
        }
        CommandSourceStack source = context.getSource();
        if (!mayConfigure(source, target)) {
            source.sendFailure(Component.translatable("command.create_rc.access.no_permission"));
            return 0;
        }
        MinecraftServer server = target.server();
        String name = StringArgumentType.getString(context, "player");
        Optional<GameProfile> profile = profileCache(server).flatMap(cache -> cache.get(name));
        if (profile.isEmpty()) {
            source.sendFailure(Component.translatable("command.create_rc.access.unknown_player", name));
            return 0;
        }
        UUID player = profile.get().getId();
        RcuEntry entry = target.entry();
        Set<UUID> allowed = new LinkedHashSet<>(entry.allowedPlayers());
        if (add) {
            if (allowed.contains(player)) {
                source.sendFailure(Component.translatable("command.create_rc.access.already_allowed", name));
                return 0;
            }
            if (allowed.size() >= RcuAccess.MAX_ALLOWED_PLAYERS) {
                source.sendFailure(Component.translatable("command.create_rc.access.list_full",
                        RcuAccess.MAX_ALLOWED_PLAYERS));
                return 0;
            }
            allowed.add(player);
        } else if (!allowed.remove(player)) {
            source.sendFailure(Component.translatable("command.create_rc.access.not_allowed", name));
            return 0;
        }
        RcuRegistry.applyAccess(server, target.unit(), entry.accessMode(), allowed);
        int closed = PermissionService.reevaluate(server, entry.id());
        source.sendSuccess(() -> Component.translatable(add
                ? "command.create_rc.access.allowed_added" : "command.create_rc.access.allowed_removed", name), false);
        reportClosed(source, closed);
        return 1;
    }

    private static void reportClosed(CommandSourceStack source, int closed) {
        if (closed > 0) {
            source.sendSuccess(() -> Component.translatable("command.create_rc.access.sessions_closed", closed), false);
        }
    }

    private static Component modeName(AccessMode mode) {
        return Component.translatable("access.create_rc.mode." + mode.name().toLowerCase(Locale.ROOT));
    }

    static String ownerName(MinecraftServer server, @Nullable UUID owner) {
        return owner == null ? "-" : nameOf(server, owner);
    }

    private static String namesOf(MinecraftServer server, Set<UUID> ids) {
        return ids.stream()
                .limit(MAX_LISTED)
                .map(id -> nameOf(server, id))
                .sorted()
                .collect(Collectors.joining(", "))
                + (ids.size() > MAX_LISTED ? " (+" + (ids.size() - MAX_LISTED) + ")" : "");
    }

    static String nameOf(MinecraftServer server, UUID id) {
        ServerPlayer online = server.getPlayerList().getPlayer(id);
        if (online != null) {
            return online.getGameProfile().getName();
        }
        return profileCache(server).flatMap(cache -> cache.get(id)).map(GameProfile::getName).orElse(shortId(id));
    }

    static Optional<GameProfile> findProfile(MinecraftServer server, String name) {
        ServerPlayer online = server.getPlayerList().getPlayerByName(name);
        if (online != null) {
            return Optional.of(online.getGameProfile());
        }
        return profileCache(server).flatMap(cache -> cache.get(name));
    }

    /**
     * The server's name cache, which also knows offline players. The game-test server runs without one: there
     * names fall back to ids, and a name cannot be resolved.
     */
    private static Optional<GameProfileCache> profileCache(MinecraftServer server) {
        return Optional.ofNullable(server.getProfileCache());
    }

    private static String shortId(UUID id) {
        return id.toString().substring(0, 8);
    }
}
