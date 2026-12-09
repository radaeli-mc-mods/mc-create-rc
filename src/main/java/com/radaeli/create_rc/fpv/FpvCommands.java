package com.radaeli.create_rc.fpv;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.radaeli.create_rc.fpv.camera.CameraRegistry;
import com.radaeli.create_rc.fpv.stream.RemoteViewTracker;
import com.radaeli.create_rc.session.Session;
import com.radaeli.create_rc.session.SessionRegistry;
import com.radaeli.create_rc.session.SessionService;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/**
 * {@code /create_rc fpv}: the diagnostic path of phase 5, for operators. {@code view} opens an FPV session
 * without goggles (they arrive in phase 6), {@code stop} ends it, {@code status} shows what is being streamed,
 * {@code transition [seconds]} shows or changes the minimum time of the transition screen, until the server stops.
 */
public final class FpvCommands {
    private static final int MAX_TRANSITION_SECONDS = 60;

    private FpvCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(literal("create_rc")
                .then(literal("fpv")
                        .requires(source -> source.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(literal("view")
                                .then(argument("rcu", StringArgumentType.word())
                                        .executes(context -> view(context, null))
                                        .then(argument("index", IntegerArgumentType.integer(0))
                                                .executes(context -> view(context,
                                                        IntegerArgumentType.getInteger(context, "index"))))))
                        .then(literal("stop").executes(FpvCommands::stop))
                        .then(literal("status").executes(FpvCommands::status))
                        .then(literal("transition")
                                .executes(FpvCommands::transition)
                                .then(argument("seconds", DoubleArgumentType.doubleArg(0, MAX_TRANSITION_SECONDS))
                                        .executes(FpvCommands::setTransition)))));
    }

    private static int transition(CommandContext<CommandSourceStack> context) {
        double seconds = FpvService.transitionMillis() / 1000.0;
        context.getSource().sendSuccess(
                () -> Component.translatable("command.create_rc.fpv.transition", seconds), false);
        return 1;
    }

    private static int setTransition(CommandContext<CommandSourceStack> context) {
        FpvService.setTransitionMillis(
                (int) Math.round(DoubleArgumentType.getDouble(context, "seconds") * 1000.0));
        double seconds = FpvService.transitionMillis() / 1000.0;
        context.getSource().sendSuccess(
                () -> Component.translatable("command.create_rc.fpv.transition", seconds), true);
        return 1;
    }

    private static int view(CommandContext<CommandSourceStack> context, Integer index) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayerOrException();
        String raw = StringArgumentType.getString(context, "rcu");
        UUID rcu;
        try {
            rcu = UUID.fromString(raw);
        } catch (IllegalArgumentException invalid) {
            source.sendFailure(Component.translatable("command.create_rc.rcu.invalid_id", raw));
            return 0;
        }
        SessionService.Outcome outcome = FpvService.start(source.getServer(), player, rcu, index, true);
        Component message = Component.translatable(outcome.translationKey());
        if (outcome == SessionService.Outcome.OPENED) {
            source.sendSuccess(() -> message, false);
            return 1;
        }
        source.sendFailure(message);
        return 0;
    }

    private static int stop(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        FpvService.stop(player);
        context.getSource().sendSuccess(() -> Component.translatable("command.create_rc.fpv.stopped"), false);
        return 1;
    }

    private static int status(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        RemoteViewTracker tracker = RemoteViewTracker.INSTANCE;
        source.sendSuccess(() -> Component.translatable("command.create_rc.fpv.totals",
                SessionRegistry.fpv().size(), tracker.viewerCount(), CameraRegistry.all(source.getServer()).size()),
                false);
        for (Session session : SessionRegistry.fpv().sessions()) {
            UUID id = session.id();
            String camera = FpvService.selectedCamera(id).map(value -> value.toString().substring(0, 8)).orElse("-");
            source.sendSuccess(() -> Component.translatable("command.create_rc.fpv.entry",
                    id.toString().substring(0, 8), session.state().name(), camera,
                    tracker.sentChunks(id), tracker.trackedSublevels(id), tracker.pairedEntities(id)), false);
        }
        return SessionRegistry.fpv().size();
    }
}
