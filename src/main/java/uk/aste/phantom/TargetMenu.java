package uk.aste.phantom;

import net.minecraft.commands.arguments.IntegerArgument;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.*;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.*;
import net.minecraft.ChatFormatting;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;

public final class TargetMenu {
    public static LiteralArgumentBuilder<CommandSourceStack> command() {
        var root = Commands.literal("targets").requires(net.minecraft.commands.Commands.hasPermission(new net.minecraft.server.permissions.PermissionCheck.Require(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)))
                .executes(ctx -> open(ctx.getSource().getPlayerOrException(), 1))
                .then(Commands.literal("page").then(Commands.argument("page", IntegerArgument.integer(1))
                    .executes(ctx -> open(ctx.getSource().getPlayerOrException(), IntegerArgument.getInteger(ctx, "page")))));
        for (boolean add : new boolean[]{true, false}) root.then(Commands.literal(add ? "add" : "remove")
                .then(Commands.argument("id", IdentifierArgument.id()).suggests(net.minecraft.commands.suggestions.SuggestionProviders.serverOnly((server, ctx, builder) -> {
                    if (add) for (var id : BuiltInRegistries.ENTITY_TYPE.keySet()) {
                        String text = id.toString();
                        if (text.startsWith(builder.getRemainingLowerCase())) builder.suggest(text);
                    } else for (String id : Settings.additionalTargets()) if (id.startsWith(builder.getRemainingLowerCase())) builder.suggest(id);
                    return builder.buildFuture();
                })).executes(ctx -> {
                    String id = IdentifierArgument.getId(ctx, "id").toString();
                    try { Settings.target(id, add, ctx.getSource().getLevel()); }
                    catch (IllegalArgumentException | java.io.IOException error) {
                        boolean zh = ctx.getSource().getEntity() instanceof ServerPlayer player && zh(player);
                        ctx.getSource().sendFailure(Component.literal(zh ? "无法修改目标：请使用已注册的生物 ID；内置猎物请用各自开关，不能添加玩家或幻翼。 " + id : error.getMessage()));
                        return 0;
                    }
                    if (ctx.getSource().getEntity() instanceof ServerPlayer player) return open(player, 1);
                    ctx.getSource().sendSuccess(() -> Component.literal("Custom hunting targets saved."), false);
                    return 1;
                })));
        return root;
    }
    private static boolean zh(ServerPlayer player) { return player.clientInformation().language().startsWith("zh"); }
    private static MutableComponent action(String label, String command) {
        return Component.literal("[" + label + "]").withStyle(style -> style.withColor(ChatFormatting.AQUA).withUnderlined(true)
                .withClickEvent(new ClickEvent.RunCommand(command)));
    }
    public static int open(ServerPlayer player, int requested) {
        Menu.clear(player);
        boolean zh = zh(player);
        player.sendSystemMessage(Component.literal(zh ? "自定义攻击目标" : "Custom hunting targets").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
        player.sendSystemMessage(Component.empty());
        player.sendSystemMessage(Component.literal(zh ? "同样受帽子和顶棚保护；内置猎物使用原有开关。" : "Headwear and shelter protection still apply; use built-in prey switches separately.").withStyle(ChatFormatting.GRAY));
        player.sendSystemMessage(Component.literal(zh ? "[添加生物 ID ✎]" : "[Add entity ID ✎]").withStyle(style -> style.withColor(ChatFormatting.AQUA).withUnderlined(true)
                .withClickEvent(new ClickEvent.SuggestCommand("/aste phantom targets add "))));
        var entries = Settings.additionalTargets().stream().sorted().toList();
        int pages = Math.max(1, (entries.size() + 5) / 6);
        int page = Math.clamp(requested, 1, pages);
        if (entries.isEmpty()) player.sendSystemMessage(Component.literal(zh ? "尚未添加自定义目标。" : "No custom targets added.").withStyle(ChatFormatting.GRAY));
        for (String id : entries.subList((page - 1) * 6, Math.min(page * 6, entries.size()))) {
            var type = BuiltInRegistries.ENTITY_TYPE.getOptional(net.minecraft.resources.Identifier.parse(id));
            var label = type.map(value -> Component.translatableWithFallback(value.getDescriptionId(), id)).orElse(Component.literal(id));
            player.sendSystemMessage(label.withStyle(style -> style.withColor(0x96C7FF)).append("  ")
                    .append(Component.literal(id + " ").withStyle(ChatFormatting.GRAY))
                    .append(action(zh ? "移除" : "Remove", "/aste phantom targets remove " + id)));
        }
        player.sendSystemMessage(Component.literal("\n\n"));
        var nav = Component.empty();
        nav.append(page > 1 ? action("◀", "/aste phantom targets page " + (page - 1)) : Component.literal("[◀]").withStyle(ChatFormatting.GRAY));
        nav.append("  " + page + " / " + pages + "  ");
        nav.append(page < pages ? action("▶", "/aste phantom targets page " + (page + 1)) : Component.literal("[▶]").withStyle(ChatFormatting.GRAY));
        nav.append("  ").append(action(zh ? "返回捕猎设置" : "Hunting settings", "/aste phantom page " + Menu.pageFor("hunt_zombie")));
        player.sendSystemMessage(nav);
        return 1;
    }
}
