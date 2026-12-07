package uk.aste.phantom;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.level.Level;

public final class Settings {
    public record Option(String chinese, String english, double initial, double min, double max, double step) {}
    public static final Map<String, Option> OPTIONS = new LinkedHashMap<>();
    private static final java.util.Set<String> additionalTargets = new java.util.TreeSet<>();
    private static final Map<String, Double> values = new LinkedHashMap<>();
    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("phantom-rework.json");

    static {
        add("difficulty", "预设", "Preset", -1, -1, 3, 1);
        add("death_rest_policy", "死亡时失眠统计", "Insomnia on death", 1, 0, 2, 1);
        add("large_chance", "大幻翼概率", "Large phantom chance", .15, 0, 1, .05);
        add("throw_height", "基础投技高度（格）", "Base throw height (blocks)", 16, 1, 128, 1);
        add("hit_gain", "命中增加进度", "Meter gain per hit", 12, 0, 100, 1);
        add("shield_cost", "盾挡扣减进度", "Meter reduction on shield block", 50, 0, 100, 1);
        add("passive_gain", "每秒基础进度", "Passive meter gain per second", 1, 0, 100, 1);
        add("insomnia_multiplier", "失眠增长倍率", "Insomnia gain multiplier", 0, 0, 100, .5);
        add("gain_cap", "每秒增长上限", "Passive gain cap", 100, 0, 100, 5);
        add("cover_drain", "持续遮挡扣减系数", "Cover drain coefficient", .5, 0, 100, .5);
        add("disengage_drain", "脱战每秒扣减", "Disengaged drain", 10, 0, 100, 1);
        add("warning", "临界提示进度", "Warning progress", 90, 1, 99, 1);
        add("armor_body", "其他护甲贡献", "Body armor contribution", .5, 0, 1, .1);
        add("helmet_compensation", "头盔补偿倍率", "Helmet compensation", 1, 0, 4, .1);
        add("transport_range", "搬运搜寻范围", "Transport search range", 64, 8, 128, 8);
        add("transport_min_distance", "搬运最小距离", "Transport minimum distance", 20, 0, 128, 1);
        add("transport_weight", "对生物搬运权重", "Transport weight vs mobs", 50, 0, 100, 5);
        add("swoop_weight", "对生物俯冲权重", "Swoop weight vs mobs", 30, 0, 100, 5);
        add("throw_weight", "对生物投技权重", "Throw weight vs mobs", 20, 0, 100, 5);
        add("player_transport_weight", "对玩家搬运权重", "Transport weight vs players", 1, 0, 100, 1);
        add("player_swoop_weight", "对玩家俯冲权重", "Swoop weight vs players", 1, 0, 100, 1);
        add("shield_blocks", "盾牌阻止抓取", "Shields prevent grabbing", 1, 0, 1, 1);
        add("bat_membrane", "蝙蝠掉落幻翼皮膜", "Bats drop phantom membranes", 0, 0, 1, 1);
        for (String prey : new String[]{"zombie", "drowned", "husk", "zombie_villager", "zombified_piglin", "zombie_horse", "zoglin", "zombie_nautilus", "camel_husk"}) {
            add("hunt_" + prey, "捕猎 · " + java.util.Map.of("zombie", "僵尸", "drowned", "溺尸", "husk", "尸壳", "zombie_villager", "僵尸村民", "zombified_piglin", "僵尸猪灵", "zombie_horse", "僵尸马", "zoglin", "僵尸疣猪兽", "zombie_nautilus", "僵尸鹦鹉螺", "camel_husk", "骆驼尸壳").get(prey), "Hunt · " + java.util.Arrays.stream(prey.split("_")).map(word -> Character.toUpperCase(word.charAt(0)) + word.substring(1)).collect(java.util.stream.Collectors.joining(" ")), 1, 0, 1, 1);
        }
    }

    private static void add(String key, String chinese, String english, double initial, double min, double max, double step) {
        OPTIONS.put(key, new Option(chinese, english, initial, min, max, step));
        values.put(key, initial);
    }

    private static int appliedTier = 2;
    private static void defaults(int tier) {
        values.put("death_rest_policy", tier <= 1 ? 0d : tier == 2 ? 1d : 2d);
        values.put("large_chance", tier <= 1 ? 0d : tier == 2 ? .15 : .25);
        values.put("throw_height", tier <= 1 ? 13d : tier == 2 ? 16d : 19d);
        values.put("hit_gain", tier <= 1 ? 8d : tier == 2 ? 12d : 15d);
        values.put("shield_cost", tier <= 1 ? 100d : tier == 2 ? 50d : 33d);
        values.put("passive_gain", tier == 2 ? 1d : 0d);
        values.put("insomnia_multiplier", tier == 3 ? 1d : 0d);
        appliedTier = tier;
    }
    public static void sync(Level level) {
        int tier = difficulty(level);
        if (tier != appliedTier) defaults(tier);
    }
    public static double largeChance(Level level) {
        sync(level);
        return difficulty(level) <= 1 ? 0 : get("large_chance");
    }
    public static double get(String key) { return values.get(key); }
    public static boolean enabled(String key) { return get(key) != 0; }
    public static int difficulty(Level level) {
        int value = (int) get("difficulty");
        return value < 0 ? level.getDifficulty().getId() : value;
    }

    public static void load() {
        if (!Files.exists(FILE)) return;
        try (var reader = Files.newBufferedReader(FILE)) {
            JsonObject object = JSON.fromJson(reader, JsonObject.class);
            if (object == null) throw new IllegalArgumentException("Empty configuration");
            int selected = object.has("difficulty") ? object.get("difficulty").getAsInt() : -1;
            if (selected == -2) selected = 0;
            object.addProperty("difficulty", selected);
            defaults(selected < 0 ? (object.has("_resolved_tier") ? object.get("_resolved_tier").getAsInt() : 2) : selected);
            if (!object.has("large_chance")) {
                int tier = Math.max(1, appliedTier);
                for (String key : new String[]{"large_chance", "throw_height", "hit_gain", "shield_cost"})
                    if (object.has(key + "_" + tier)) object.add(key, object.get(key + "_" + tier));
                if (object.has("normal_gain") && tier == 2) object.add("passive_gain", object.get("normal_gain"));
                if (object.has("hard_gain_multiplier") && tier == 3) object.add("insomnia_multiplier", object.get("hard_gain_multiplier"));
            }
            for (var entry : OPTIONS.entrySet()) {
                if (!object.has(entry.getKey())) continue;
                double number = object.get(entry.getKey()).getAsDouble();
                validate(entry.getKey(), number);
            }
            var loadedTargets = new java.util.TreeSet<String>();
            if (object.has("additional_targets")) for (var entry : object.getAsJsonArray("additional_targets"))
                loadedTargets.add(net.minecraft.resources.Identifier.parse(entry.getAsString()).toString());
            for (String key : OPTIONS.keySet()) if (object.has(key)) values.put(key, object.get(key).getAsDouble());
            additionalTargets.clear(); additionalTargets.addAll(loadedTargets);
        } catch (IOException | RuntimeException error) {
            PhantomRework.LOG.error("Cannot load phantom-rework settings; keeping defaults", error);
        }
    }

    private static void validate(String key, double value) {
        Option option = OPTIONS.get(key);
        if (option == null || !Double.isFinite(value) || value < option.min || value > option.max)
            throw new IllegalArgumentException("Invalid setting " + key);
        if ((key.equals("difficulty") || key.equals("death_rest_policy") || option.max == 1 && option.step == 1) && value != Math.rint(value))
            throw new IllegalArgumentException("Setting must be an integer: " + key);
    }

    public static void set(String key, double value) throws IOException {
        value = Math.rint(value * 1000000) / 1000000;
        validate(key, value);
        var previous = new LinkedHashMap<>(values);
        int previousTier = appliedTier;
        if (key.equals("difficulty")) defaults(value < 0 ? 2 : (int)value);
        var replacement = new LinkedHashMap<>(values);
        replacement.put(key, value);
        Files.createDirectories(FILE.getParent());
        Path temporary = FILE.resolveSibling(FILE.getFileName() + ".tmp");
        try {
            var object = JSON.toJsonTree(replacement).getAsJsonObject();
            object.addProperty("_resolved_tier", appliedTier);
            object.add("additional_targets", JSON.toJsonTree(additionalTargets));
            Files.writeString(temporary, JSON.toJson(object) + "\n");
            Files.move(temporary, FILE, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException error) { values.clear(); values.putAll(previous); appliedTier = previousTier; throw error; }
        values.put(key, value);
    }
    public static boolean customTarget(String id) { return additionalTargets.contains(id); }
    public static java.util.Set<String> additionalTargets() { return java.util.Set.copyOf(additionalTargets); }
    public static void target(String id, boolean add, Level level) throws IOException {
        var parsed = net.minecraft.resources.Identifier.parse(id);
        id = parsed.toString();
        if (add) {
            var type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(parsed)
                    .orElseThrow(() -> new IllegalArgumentException("Unknown entity ID: " + parsed));
            if (parsed.getNamespace().equals("minecraft") && OPTIONS.containsKey("hunt_" + parsed.getPath()))
                throw new IllegalArgumentException("Use the built-in hunting switch: " + parsed);
            if (type == net.minecraft.world.entity.EntityTypes.PLAYER || type == net.minecraft.world.entity.EntityTypes.PHANTOM)
                throw new IllegalArgumentException("Players and phantoms cannot be hunted: " + parsed);
            // EntityType#getBaseClass is always Entity.class in vanilla 26.3.
            // Construct a preview without adding it to the world or finalizing spawn.
            var preview = type.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            if (!(preview instanceof net.minecraft.world.entity.LivingEntity)
                    || preview instanceof net.minecraft.world.entity.player.Player
                    || preview instanceof net.minecraft.world.entity.monster.Phantom)
                throw new IllegalArgumentException("Only other living creatures can be added: " + parsed);
        }
        var replacement = new java.util.TreeSet<>(additionalTargets);
        if (add) replacement.add(id); else replacement.remove(id);
        var object = JSON.toJsonTree(values).getAsJsonObject();
        object.addProperty("_resolved_tier", appliedTier);
        object.add("additional_targets", JSON.toJsonTree(replacement));
        Files.createDirectories(FILE.getParent());
        Path temporary = FILE.resolveSibling(FILE.getFileName() + ".tmp");
        Files.writeString(temporary, JSON.toJson(object) + "\n");
        Files.move(temporary, FILE, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        additionalTargets.clear(); additionalTargets.addAll(replacement);
    }

}
