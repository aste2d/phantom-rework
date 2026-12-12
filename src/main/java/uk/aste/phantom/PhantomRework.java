package uk.aste.phantom;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.permissions.Permissions;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class PhantomRework implements ModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger("phantom-rework");
    @Override public void onInitialize() {
        Settings.load();
        ServerTickEvents.END_SERVER_TICK.register(server -> { Settings.sync(server.overworld()); Display.tick(server); });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> Display.clear());
        CommandRegistrationCallback.EVENT.register((dispatcher, context, environment) -> {
            var mod = Commands.literal("phantom").executes(ctx -> Menu.open(ctx.getSource().getPlayerOrException(), 0))
                    .then(Commands.literal("page").then(Commands.argument("page", IntegerArgumentType.integer(1))
                            .executes(ctx -> Menu.open(ctx.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(ctx, "page")))))
                    .then(Commands.literal("set").requires(source -> source.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
                            .then(Commands.argument("key", StringArgumentType.word())
                                    .suggests((ctx, builder) -> { for (String key : Settings.OPTIONS.keySet()) builder.suggest(key); return builder.buildFuture(); })
                                    .then(Commands.argument("value", DoubleArgumentType.doubleArg()).executes(ctx -> {
                                        try {
                                            Settings.set(StringArgumentType.getString(ctx, "key"), DoubleArgumentType.getDouble(ctx, "value"));
                                            if (!(ctx.getSource().getEntity() instanceof net.minecraft.server.level.ServerPlayer))
                                                ctx.getSource().sendSuccess(() -> Component.literal("Phantom settings saved."), false);
                                            if (ctx.getSource().getEntity() instanceof net.minecraft.server.level.ServerPlayer player) {
                                                String key = StringArgumentType.getString(ctx, "key");
                                                Menu.open(player, Menu.pageFor(key));
                                            }
                                            return 1;
                                        } catch (Exception error) {
                                            ctx.getSource().sendFailure(Component.literal(error.getMessage()));
                                            return 0;
                                        }
                                    }))))
                    .then(Commands.literal("inspect").requires(source -> source.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
                            .then(Commands.argument("target", EntityArgument.entity()).executes(ctx -> {
                                var entity = EntityArgument.getEntity(ctx, "target");
                                String report;
                                if (entity instanceof net.minecraft.world.entity.monster.Phantom phantom) {
                                    var state = PhantomState.of(phantom);
                                    report = "large=" + state.large + " pack=" + state.pack + " action=" + state.action
                                            + " enemies=" + state.enemies.keySet() + " quarry=" + state.quarry
                                            + " subject=" + state.subject + " food=" + state.food;
                                } else if (entity instanceof net.minecraft.server.level.ServerPlayer player) {
                                    var meter = ThrowMeter.of(player);
                                    report = "progress=" + meter.progress + " active=" + meter.active + " carrier=" + meter.carrier
                                            + " threat=" + PackLogic.hasThreat(player) + " passive/s=" + ThrowMeter.passiveGain(player)
                                            + " coverDrain/s=" + Settings.get("cover_drain") * meter.coveredSeconds;
                                } else report = "No phantom state";
                                String message = report;
                                ctx.getSource().sendSuccess(() -> Component.literal(message), false);
                                return 1;
                            })));
            mod.then(DebugMenu.command());
            mod.then(TargetMenu.command());
            dispatcher.register(Commands.literal("aste").then(mod));
            if (!FabricLoader.getInstance().isModLoaded("kqc")) {
                dispatcher.register(Commands.literal("aste")
                        .then(Commands.literal("settings").executes(ctx -> Menu.open(ctx.getSource().getPlayerOrException(), 0)))
                        .then(Commands.literal("accessibility").executes(ctx -> {
                            var player = ctx.getSource().getPlayerOrException();
                            if (!player.removeTag(Display.HEARING_TAG)) player.addTag(Display.HEARING_TAG);
                            return Menu.open(player, 0);
                        })));
            }
        });
        LOG.info("Phantom Rework 0.1.0-alpha.14 initialized for Minecraft 26.3");
    }
}
