package uk.aste.phantom;

import net.minecraft.commands.arguments.IntegerArgument;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.Comparator;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.Phantom;

/** Operator-only, explicit test actions; never changes the normal spawning schedule. */
public final class DebugMenu {
    private static final String OWNER_TAG = "phantom_rework.debug.";
    public static final int MAX_DAYS = Integer.MAX_VALUE / 24000;

    public static LiteralArgumentBuilder<CommandSourceStack> command() {
        var root = Commands.literal("debug")
                .requires(net.minecraft.commands.Commands.hasPermission(new net.minecraft.server.permissions.PermissionCheck.Require(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)))
                .executes(ctx -> open(ctx.getSource().getPlayerOrException()))
                .then(Commands.literal("days").then(Commands.argument("days", IntegerArgument.integer(0, MAX_DAYS))
                        .executes(ctx -> {
                            var player = ctx.getSource().getPlayerOrException();
                            player.getStats().setValue(player, Stats.CUSTOM.get(Stats.TIME_SINCE_REST),
                                    IntegerArgument.getInteger(ctx, "days") * 24000);
                            return open(player);
                        })))
                .then(Commands.literal("progress").then(Commands.argument("value", IntegerArgument.integer(0, 100))
                        .executes(ctx -> {
                            var player = ctx.getSource().getPlayerOrException();
                            var meter = ThrowMeter.of(player);
                            if (meter.carrier != null) {
                                player.sendSystemMessage(Component.literal(zh(player) ? "投技进行中，请先结束抓取。" : "Finish the active throw first."));
                                return 0;
                            }
                            meter.clear();
                            meter.progress = IntegerArgument.getInteger(ctx, "value");
                            meter.active = meter.progress > 0;
                            return open(player);
                        })))
                .then(Commands.literal("anger").executes(ctx -> {
                    var player = ctx.getSource().getPlayerOrException();
                    var nearest = player.level().getEntitiesOfClass(Phantom.class, player.getBoundingBox().inflate(64),
                                    phantom -> phantom.isAlive() && phantom.distanceToSqr(player) <= 64 * 64)
                            .stream().min(Comparator.comparingDouble(player::distanceToSqr));
                    if (nearest.isEmpty() || !PackLogic.eligible(player) || Settings.difficulty(player.level()) <= 0) {
                        player.sendSystemMessage(Component.literal(zh(player) ? "需处于生存／冒险模式、非和平幻翼难度，且 64 格内有幻翼。" : "Requires Survival/Adventure, combat difficulty, and a phantom within 64 blocks."));
                        return 0;
                    }
                    PackLogic.anger(nearest.get(), player);
                    return open(player);
                }))
                .then(Commands.literal("clear").executes(ctx -> {
                    var player = ctx.getSource().getPlayerOrException();
                    var phantoms = player.level().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, player.getBoundingBox().inflate(128),
                            phantom -> phantom.entityTags().contains(OWNER_TAG + player.getUUID())
                                    && phantom.distanceToSqr(player) <= 128 * 128);
                    for (var phantom : phantoms) {
                        if (phantom instanceof Phantom flying) PhantomState.of(flying).finish(flying);
                        phantom.discard();
                    }
                    player.sendSystemMessage(Component.literal((zh(player) ? "已清除自己在 128 格内生成的调试生物：" : "Removed your debug mobs within 128 blocks: ") + phantoms.size()));
                    return phantoms.size();
                }));
        var spawn = Commands.literal("spawn");
        for (String kind : new String[]{"normal", "large", "pack"})
            spawn.then(Commands.literal(kind).executes(ctx -> spawn(ctx.getSource().getPlayerOrException(), kind)));
        spawn.then(Commands.literal("fall_zombie").executes(ctx -> spawnZombie(ctx.getSource().getPlayerOrException(), false)));
        spawn.then(Commands.literal("max_fall_zombie").executes(ctx -> spawnZombie(ctx.getSource().getPlayerOrException(), true)));
        return root.then(spawn);
    }

    private static boolean zh(ServerPlayer player) { return player.clientInformation().language().startsWith("zh"); }
    private static Component button(String label, String command) {
        return Component.literal(label).withStyle(style -> style.withColor(ChatFormatting.AQUA)
                .withClickEvent(new ClickEvent.RunCommand("/aste phantom debug " + command)));
    }

    public static int open(ServerPlayer player) {
        if (!player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) return 0;
        Menu.clear(player);
        boolean zh = zh(player);
        int days = player.getStats().getValue(Stats.CUSTOM.get(Stats.TIME_SINCE_REST)) / 24000;
        player.sendSystemMessage(Component.literal(zh ? "幻翼 · 调试设置" : "Phantom · Debug settings").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
        player.sendSystemMessage(Component.literal(zh ? "修改当前玩家；幻翼中立生成，测试僵尸保持正常 AI。" : "Edits affect you. Phantoms spawn neutral; test zombies retain normal AI.").withStyle(ChatFormatting.GRAY));
        player.sendSystemMessage(Component.literal((zh ? "未睡觉天数：" : "Days since rest: ") + days + "  ")
                .append(button("[−1] ", "days " + Math.max(0, days - 1)))
                .append(button("[+1] ", "days " + Math.min(MAX_DAYS, days + 1)))
                .append(button("[0] ", "days 0")).append(button("[4] ", "days 4"))
                .append(button("[10] ", "days 10")).append(button("[103] ", "days 103"))
                .append(Component.literal(zh ? "[输入]" : "[Edit]").withStyle(style -> style.withColor(ChatFormatting.AQUA)
                        .withClickEvent(new ClickEvent.SuggestCommand("/aste phantom debug days ")))));
        player.sendSystemMessage(Component.literal(zh ? "立即生成：" : "Spawn now: ")
                .append(button(zh ? "[普通] " : "[Normal] ", "spawn normal"))
                .append(button(zh ? "[大幻翼] " : "[Large] ", "spawn large"))
                .append(button(zh ? "[猎群：2 普通＋1 大]" : "[Pack: 2 normal + 1 large]", "spawn pack")));
        player.sendSystemMessage(Component.literal(zh ? "测试猎物：" : "Test prey: ")
                .append(button(zh ? "[摔落缓冲 IV 僵尸] " : "[Feather Falling IV zombie] ", "spawn fall_zombie"))
                .append(button(zh ? "[满级摔落缓冲＋最高血量僵尸]" : "[Max Feather Falling + max-health zombie]", "spawn max_fall_zombie")));
        player.sendSystemMessage(Component.literal((zh ? "投技进度：" : "Throw progress: ") + Math.round(ThrowMeter.of(player).progress) + "  ")
                .append(button("[0] ", "progress 0")).append(button("[50] ", "progress 50"))
                .append(button("[90] ", "progress 90")).append(button("[100]", "progress 100")));
        player.sendSystemMessage(button(zh ? "[激怒最近幻翼] " : "[Provoke nearest phantom] ", "anger")
                .copy().append(button(zh ? "[清除自己的调试生物]" : "[Clear your debug mobs]", "clear")));
        player.sendSystemMessage(Component.literal(zh ? "[返回幻翼设置]" : "[Back to phantom settings]").withStyle(style -> style.withColor(ChatFormatting.AQUA)
                .withClickEvent(new ClickEvent.RunCommand("/aste phantom"))));
        return 1;
    }

    public static int spawn(ServerPlayer player, String kind) {
        var level = player.level();
        UUID pack = UUID.randomUUID();
        int count = kind.equals("pack") ? 3 : 1;
        int created = 0;
        for (int i = 0; i < count; i++) {
            Phantom phantom = EntityTypes.PHANTOM.create(level, EntitySpawnReason.COMMAND);
            if (phantom == null) continue;
            boolean large = kind.equals("large") || kind.equals("pack") && i == 2;
            phantom.finalizeSpawn(level, level.getCurrentDifficultyAt(player.blockPosition()), EntitySpawnReason.COMMAND, null);
            phantom.setPhantomSize(large ? 7 : 0);
            boolean placed = false;
            for (int attempt = 0; attempt < 16; attempt++) {
                double angle = Math.toRadians(player.getYRot()) + (i + attempt * .25) * Math.PI * 2 / count;
                phantom.setPos(player.getX() - Math.sin(angle) * 8, Math.min(level.getMaxY() - 3, player.getY() + 8 + attempt / 4),
                        player.getZ() + Math.cos(angle) * 8);
                if (level.hasChunkAt(phantom.blockPosition()) && level.noCollision(phantom)) { placed = true; break; }
            }
            if (!placed) continue;
            var state = PhantomState.of(phantom);
            state.large = large;
            LargeHealth.initialize(phantom, player);
            state.pack = pack;
            phantom.addTag(OWNER_TAG + player.getUUID());
            if (level.addFreshEntity(phantom)) created++;
        }
        player.sendSystemMessage(Component.literal((zh(player) ? "已生成中立调试幻翼：" : "Spawned neutral debug phantoms: ") + created));
        return created;
    }
    public static int spawnZombie(ServerPlayer player, boolean maximumHealth) {
        var level = player.level();
        var zombie = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
        if (zombie == null) return 0;
        boolean placed = false;
        for (int attempt = 0; attempt < 16; attempt++) {
            double angle = Math.toRadians(player.getYRot()) + attempt * Math.PI / 8;
            int x = (int)Math.floor(player.getX() - Math.sin(angle) * 4);
            int z = (int)Math.floor(player.getZ() + Math.cos(angle) * 4);
            int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            zombie.setPos(x + .5, y, z + .5);
            if (level.hasChunkAt(zombie.blockPosition()) && level.noCollision(zombie)) { placed = true; break; }
        }
        if (!placed) return 0;
        zombie.finalizeSpawn(level, level.getCurrentDifficultyAt(zombie.blockPosition()), EntitySpawnReason.COMMAND, null);
        zombie.setBaby(false);
        zombie.setPersistenceRequired();
        zombie.setCanPickUpLoot(false);
        zombie.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.item.ItemStack.EMPTY);
        zombie.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, net.minecraft.world.item.ItemStack.EMPTY);
        zombie.setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.item.ItemStack.EMPTY);
        var boots = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_BOOTS);
        var enchantment = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                .getOrThrow(net.minecraft.world.item.enchantment.Enchantments.FEATHER_FALLING);
        boots.enchant(enchantment, enchantment.value().getMaxLevel());
        zombie.setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET, boots);
        if (maximumHealth) zombie.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH)
                .setBaseValue(((net.minecraft.world.entity.ai.attributes.RangedAttribute)net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH.value()).getMaxValue());
        else zombie.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(20);
        zombie.setHealth(zombie.getMaxHealth());
        zombie.addTag(OWNER_TAG + player.getUUID());
        zombie.addTag(maximumHealth ? "phantom_rework.max_fall_zombie" : "phantom_rework.fall_zombie");
        zombie.setCustomName(Component.literal(zh(player) ? (maximumHealth ? "满血量 · 摔落缓冲 IV" : "摔落缓冲 IV") : (maximumHealth ? "Max health · Feather Falling IV" : "Feather Falling IV")));
        if (!level.addFreshEntity(zombie)) return 0;
        player.sendSystemMessage(Component.literal((zh(player) ? "已生成测试僵尸，生命值：" : "Test zombie spawned, health: ") + zombie.getMaxHealth()));
        return 1;
    }
}
