package com.radaeli.create_rc.rcu;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.radaeli.create_rc.permissions.AccessCommands;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/**
 * {@code /create_rc rcu list|info|at} are read-only diagnostics for operators. They are not an automation
 * API and change nothing. {@code /create_rc rcu access} is the owner's settings, and checks its own rights.
 */
public final class RcuCommands {
    private static final int MAX_LISTED = 20;

    private RcuCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(literal("create_rc")
                .then(literal("rcu")
                        .then(literal("list").requires(RcuCommands::isOperator).executes(RcuCommands::list))
                        .then(literal("info").requires(RcuCommands::isOperator)
                                .then(argument("id", StringArgumentType.word()).executes(RcuCommands::info)))
                        .then(literal("at").requires(RcuCommands::isOperator)
                                .then(argument("pos", BlockPosArgument.blockPos()).executes(RcuCommands::at)))
                        .then(AccessCommands.build())));
    }

    private static boolean isOperator(CommandSourceStack source) {
        return source.hasPermission(Commands.LEVEL_GAMEMASTERS);
    }

    private static int list(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        List<RcuEntry> entries = RcuRegistry.indexOf(source.getServer()).entries().stream()
                .sorted(Comparator.comparing(entry -> entry.id().toString()))
                .toList();
        source.sendSuccess(() -> Component.translatable("command.create_rc.rcu.list.count", entries.size()), false);
        for (RcuEntry entry : entries.subList(0, Math.min(entries.size(), MAX_LISTED))) {
            source.sendSuccess(() -> describeEntry(entry), false);
        }
        if (entries.size() > MAX_LISTED) {
            source.sendSuccess(() -> Component.translatable("command.create_rc.rcu.list.truncated",
                    entries.size() - MAX_LISTED), false);
        }
        return entries.size();
    }

    private static int info(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        String raw = StringArgumentType.getString(context, "id");
        UUID id;
        try {
            id = UUID.fromString(raw);
        } catch (IllegalArgumentException invalid) {
            source.sendFailure(Component.translatable("command.create_rc.rcu.invalid_id", raw));
            return 0;
        }
        Optional<RcuEntry> entry = RcuRegistry.indexOf(source.getServer()).find(id);
        if (entry.isEmpty()) {
            source.sendFailure(Component.translatable("command.create_rc.rcu.not_found", raw));
            return 0;
        }
        source.sendSuccess(() -> describeEntry(entry.get()), false);
        return 1;
    }

    private static int at(CommandContext<CommandSourceStack> context) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        BlockPos pos = BlockPosArgument.getLoadedBlockPos(context, "pos");
        ServerLevel level = source.getLevel();
        RemoteControlUnitBlockEntity unit = RcuRegistry.unitAt(level, pos);
        if (unit == null) {
            source.sendFailure(Component.translatable("command.create_rc.rcu.no_block", pos.toShortString()));
            return 0;
        }
        MinecraftServer server = source.getServer();
        RcuLocation location = RcuRegistry.locationOf(level, pos);
        Optional<UUID> indexed = RcuRegistry.indexOf(server).idAt(location);
        boolean consistent = unit.rcuId() != null && Objects.equals(indexed.orElse(null), unit.rcuId());
        source.sendSuccess(() -> Component.translatable("command.create_rc.rcu.at",
                String.valueOf(unit.rcuId()), indexed.map(UUID::toString).orElse("-"),
                Component.translatable(consistent ? "command.create_rc.rcu.consistent"
                        : "command.create_rc.rcu.inconsistent")), false);
        return consistent ? 1 : 0;
    }

    private static Component describeEntry(RcuEntry entry) {
        RcuLocation location = entry.location();
        return Component.translatable("command.create_rc.rcu.entry",
                entry.id().toString(),
                location.dimension(), location.x(), location.y(), location.z(),
                entry.sublevelId() == null ? "-" : entry.sublevelId().toString(),
                entry.owner() == null ? "-" : entry.owner().toString(),
                entry.accessMode().name(),
                entry.allowedPlayers().size());
    }
}
