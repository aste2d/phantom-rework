package uk.aste.phantom;

import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;

/** Uses the same component construction, row splitting and navigation as KQC. */
public final class Menu {
    private record Page(String zh, String en, List<List<String>> groups) {}
    private static final List<Page> PAGES = List.of(
        page("幻翼重做", "Phantom Rework", "difficulty,death_rest_policy,large_chance,bat_membrane|throw_height,shield_blocks,shield_cost"),
        page("捕猎与搬运", "Hunting & transport", "hunt_zombie,hunt_drowned,hunt_husk,hunt_zombie_villager,hunt_zombified_piglin|transport_range,transport_min_distance"),
        page("其他腐肉猎物", "Other rotten-flesh prey", "hunt_zombie_horse,hunt_zoglin,hunt_zombie_nautilus,hunt_camel_husk"),
        page("投技进度", "Throw meter", "hit_gain,passive_gain,insomnia_multiplier,gain_cap|cover_drain,disengage_drain,warning"),
        page("招式与护甲", "Moves & armor", "transport_weight,swoop_weight,throw_weight|player_transport_weight,player_swoop_weight|armor_body,helmet_compensation")
    );
    private static Page page(String zh, String en, String groups) {
        return new Page(zh, en, Arrays.stream(groups.split("\\|")).map(group -> List.of(group.split(","))).toList());
    }
    public static int pageFor(String key) {
        for (int i = 0; i < PAGES.size(); i++) for (var group : PAGES.get(i).groups)
            if (group.contains(key)) return i + 1;
        return 1;
    }
    public static void clear(ServerPlayer player) { player.sendSystemMessage(Component.literal("\n".repeat(20))); }
    private static MutableComponent action(String label, String command, ChatFormatting color) {
        return Component.literal("[" + label + "]").withStyle(style -> style.withColor(color).withUnderlined(true)
                .withClickEvent(new ClickEvent.RunCommand(command)));
    }
    private static void option(MutableComponent menu, String label, String command, boolean selected) {
        var button = action(selected ? "✓ " + label : label, command, selected ? ChatFormatting.AQUA : ChatFormatting.WHITE);
        if (selected) button.withStyle(ChatFormatting.BOLD);
        menu.append(button).append(" ");
    }
    private static void number(MutableComponent menu, String key, String command, boolean disabled) {
        var option = Settings.OPTIONS.get(key);
        double current = disabled ? 0 : Settings.get(key);
        menu.append(current > option.min() && !disabled ? action("−", command + Math.max(option.min(), current - option.step()), ChatFormatting.AQUA)
                : Component.literal("[−]"));
        String value = key.equals("large_chance") ? String.format(Locale.ROOT, "%.0f%%", current * 100)
                : java.math.BigDecimal.valueOf(current).stripTrailingZeros().toPlainString();
        menu.append(" ");
        if (disabled) menu.append(Component.literal("[" + value + "]").withStyle(ChatFormatting.GRAY));
        else menu.append(Component.literal("[" + value + " ✎]").withStyle(style -> style.withColor(ChatFormatting.AQUA).withUnderlined(true)
                .withClickEvent(new ClickEvent.SuggestCommand(command))));
        menu.append(" ").append(current < option.max() && !disabled ? action("+", command + Math.min(option.max(), current + option.step()), ChatFormatting.AQUA)
                : Component.literal("[+]"));
    }
    private static MutableComponent nav(String label, boolean available, int page) {
        return available ? action(label, "/aste phantom page " + page, ChatFormatting.AQUA)
                : Component.literal("[" + label + "]").withStyle(ChatFormatting.GRAY);
    }
    private static void sendMenu(ServerPlayer player, Component menu) {
        clear(player);
        var row = Component.empty();
        menu.visitWithoutResult((style, span) -> {
            String[] fragments = span.split("\\n", -1);
            for (int i = 0; i < fragments.length; i++) {
                if (i > 0) { player.sendSystemMessage(row.copy()); row.getSiblings().clear(); }
                if (!fragments[i].isEmpty()) row.append(Component.literal(fragments[i]).setStyle(style));
            }
            return Optional.empty();
        }, Style.EMPTY);
        player.sendSystemMessage(row);
    }
    public static int open(ServerPlayer player, int requested) {
        Settings.sync(player.level());
        boolean zh = player.clientInformation().language().startsWith("zh");
        int page = Math.clamp(requested, 1, PAGES.size());
        var data = PAGES.get(page - 1);
        var menu = Component.empty().withStyle(style -> style.withShadowColor(0xFF181818));
        menu.append(Component.literal(zh ? data.zh : data.en).withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
        if (!player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) {
            menu.append("\n\n").append(Component.literal(zh ? "此模组的设置由 OP 管理。" : "These settings are managed by server operators."));
        } else {
            menu.append("  ").append(action(zh ? "调试设置" : "Debug settings", "/aste phantom debug", ChatFormatting.AQUA));
            for (var group : data.groups) {
                menu.append("\n");
                for (String key : group) {
                    var option = Settings.OPTIONS.get(key);
                    String command = "/aste phantom set " + key + " ";
                    boolean indented = key.equals("shield_cost") || key.equals("transport_min_distance") || key.equals("insomnia_multiplier") || key.equals("gain_cap");
                    menu.append(indented ? "\n  " : "\n");
                    menu.append(Component.literal(zh ? option.chinese() : option.english()).withStyle(style -> style.withColor(0x96C7FF)
                        .withHoverEvent(new HoverEvent.ShowText(Component.literal(hint(key, zh) + "\n" + (zh ? "范围：" : "Range: ") + option.min() + "–" + option.max()))))).append("  ");
                    double value = Settings.get(key);
                    if (key.equals("difficulty")) {
                        String[] names = zh ? new String[]{"跟随游戏难度", "被动生物", "简单", "普通", "困难"} : new String[]{"Follow game difficulty", "Passive mob", "Easy", "Normal", "Hard"};
                        for (int i = 0; i < names.length; i++) option(menu, names[i], command + (i - 1), value == i - 1);
                    } else if (key.equals("death_rest_policy")) {
                        String[] names = zh ? new String[]{"重置", "减半", "不变"} : new String[]{"Reset", "Halve", "Keep"};
                        for (int i = 0; i < names.length; i++) option(menu, names[i], command + i, value == i);
                    } else if (option.min() == 0 && option.max() == 1 && option.step() == 1) {
                        option(menu, zh ? "开启" : "On", command + 1, value != 0);
                        option(menu, zh ? "关闭" : "Off", command + 0, value == 0);
                    } else number(menu, key, command, key.equals("large_chance") && Settings.difficulty(player.level()) <= 1);
                }
            }
        }
        if (data.groups.stream().flatMap(java.util.Collection::stream).anyMatch(key -> key.startsWith("hunt_")))
            menu.append("\n\n").append(action(zh ? "自定义攻击目标" : "Custom hunting targets", "/aste phantom targets", ChatFormatting.AQUA));
        menu.append("\n\n\n").append(nav("◀", page > 1, page - 1)).append("  " + page + " / " + PAGES.size() + "  ")
                .append(nav("▶", page < PAGES.size(), page + 1)).append("  ")
                .append(action(zh ? "目录" : "Directory", "/aste settings", ChatFormatting.AQUA));
        sendMenu(player, menu);
        return 1;
    }
    private static String hint(String key, boolean zh) {
        String a, b;
        if (key.startsWith("large_chance")) { a="每只自然生成幻翼独立判定，同批数量不限。输入范围 0–1。"; b="Independent chance per natural spawn; no pack cap. Enter 0–1."; }
        else if (key.startsWith("hunt_")) { a="允许主动捕猎此生物；防晒头饰或顶棚仍会保护猎物。"; b="Allow hunting this mob; sun-protecting headwear or shelter still protects prey."; }
        else if (key.startsWith("throw_height")) { a="单位：格。困难下按最大生命值、摔落减伤提高高度；完全免伤仍用基础高度。"; b="Blocks above landing surface; Hard scales by max health and fall protection, except complete immunity."; }
        else if (key.startsWith("hit_gain")) { a="玩家每次有效攻击幻翼增加的进度；持续伤害不重复计入。"; b="Meter points per successful player attack; damage over time does not repeat."; }
        else if (key.startsWith("shield_cost")) { a="成功正面格挡抓取时扣除的进度点数。"; b="Meter points removed when a frontal shield block prevents capture."; }
        else if (key.endsWith("weight")) { a="相对抽选权重，0 表示禁用；玩家投技单独由进度触发。"; b="Relative selection weight; 0 disables this move. Player throws use the meter."; }
        else { String[] pair = switch (key) {
            case "death_rest_policy" -> new String[]{"控制原版 time_since_rest；同时影响幻翼生成和投技增长。", "Changes vanilla time_since_rest on death, affecting both spawning and throw gain."};
            case "difficulty" -> new String[]{"切换预设会重置预设相关参数；自然生成仍遵循世界规则。", "Selecting a preset resets tier parameters; natural spawning follows world rules."};
            case "bat_membrane" -> new String[]{"开启后蝙蝠死亡掉落幻翼皮膜。", "Bats drop phantom membranes when enabled."};
            case "passive_gain" -> new String[]{"每秒基础增长点数；与失眠增长相加。", "Base meter points per second, added to insomnia gain."};
            case "insomnia_multiplier" -> new String[]{"额外每秒增长＝倍率 × max(0, 未睡觉整数天数−3)。", "Extra gain/sec = multiplier × max(0, whole days without sleep − 3)."};
            case "gain_cap" -> new String[]{"自然增长每秒最多增加的进度点数。", "Maximum passive meter points per second."};
            case "cover_drain" -> new String[]{"每秒扣减＝系数 × 连续遮挡秒数；自然增长仍继续。", "Drain/sec = coefficient × continuous covered seconds; passive gain continues."};
            case "disengage_drain" -> new String[]{"附近没有仇恨幻翼时，每秒扣减的进度点数。", "Meter points drained per second without nearby hostile phantoms."};
            case "warning" -> new String[]{"进度达到此点数时吼叫预警，每轮一次。", "Roar warning at this many meter points, once per cycle."};
            case "armor_body" -> new String[]{"胸甲、护腿、靴子护甲值的保留比例；不影响坠落伤害。", "Armor contribution retained from chest, legs and feet; excludes fall damage."};
            case "helmet_compensation" -> new String[]{"头盔补足同品级其他部位被削减护甲值的倍率；不影响坠落。", "Multiplier for helmet compensation of reduced same-tier body armor; excludes falls."};
            case "shield_blocks" -> new String[]{"允许正面盾牌格挡阻止本次抓取。", "Allow frontal shield blocks to prevent this capture."};
            case "transport_range" -> new String[]{"单位：格。大幻翼寻找搬运对象的范围。", "Blocks within which large phantoms search for transport candidates."};
            default -> new String[]{"单位：格。搬运对象必须距离当前敌人超过此距离。", "Blocks: transport candidates must be farther than this from the enemy."};
        }; a=pair[0]; b=pair[1]; }
        return zh ? a : b;
    }
}
