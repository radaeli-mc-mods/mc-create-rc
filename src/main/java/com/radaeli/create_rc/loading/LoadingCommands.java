package com.radaeli.create_rc.loading;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import static net.minecraft.commands.Commands.literal;

/**
 * {@code /create_rc loading} is a read-only diagnostic for operators: which sublevels are requested, in which
 * state, and how many tickets that costs. It changes nothing.
 */
public final class LoadingCommands {
    private static final int MAX_LISTED = 20;

    private LoadingCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(literal("create_rc")
                .then(literal("loading")
                        .requires(source -> source.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .executes(LoadingCommands::show)));
    }

    private static int show(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        LoadReferences references = LoadingService.references();
        SublevelLoader loader = LoadingService.loader();
        List<UUID> requested = references.sublevels().stream()
                .sorted(Comparator.comparing(UUID::toString))
                .toList();
        source.sendSuccess(() -> Component.translatable("command.create_rc.loading.totals",
                loader.requestCount(), loader.chunkTicketCount(), loader.forceTicketCount(),
                references.holderTotal()), false);
        for (UUID sublevel : requested.subList(0, Math.min(requested.size(), MAX_LISTED))) {
            SublevelLoader.State state = loader.state(sublevel);
            source.sendSuccess(() -> Component.translatable("command.create_rc.loading.entry",
                    sublevel.toString().substring(0, 8),
                    state == null ? "-" : state.name(),
                    loader.source(sublevel).name(),
                    references.holderCount(sublevel),
                    Component.translatable(references.inGrace(sublevel)
                            ? "command.create_rc.loading.grace" : "command.create_rc.loading.held"),
                    loader.anchorsOf(sublevel).size()), false);
        }
        if (requested.size() > MAX_LISTED) {
            source.sendSuccess(() -> Component.translatable("command.create_rc.loading.truncated",
                    requested.size() - MAX_LISTED), false);
        }
        return requested.size();
    }
}
