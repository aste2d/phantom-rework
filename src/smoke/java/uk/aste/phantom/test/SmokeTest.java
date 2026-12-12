package uk.aste.phantom.test;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.server.network.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import uk.aste.phantom.*;
import uk.aste.phantom.Display;

public final class SmokeTest implements ModInitializer {
    private com.mojang.brigadier.CommandDispatcher<net.minecraft.commands.CommandSourceStack> dispatcher;
    private boolean done;
    private Phantom waterNormal, waterLarge;
    private int waterStart;
    private int waterPhase;
    private boolean waterCheck(MinecraftServer server) {
        if (waterPhase >= 2) return true;
        var level = server.overworld();
        if (waterNormal == null) {
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) level.setChunkForced(x, z, true);
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), waterPhase == 0 ? "time set noon" : "time set midnight");
            for (int x = -8; x <= 8; x++) for (int z = -8; z <= 8; z++) {
                level.setBlockAndUpdate(new BlockPos(x, 70, z), Blocks.STONE.defaultBlockState());
                for (int y = 71; y <= 80; y++) level.setBlockAndUpdate(new BlockPos(x, y, z),
                        (y <= 76 ? Blocks.WATER : Blocks.AIR).defaultBlockState());
            }
            waterNormal = spawn(level, EntityTypes.PHANTOM, -3, 72, 0);
            waterLarge = spawn(level, EntityTypes.PHANTOM, 3, 72, 0);
            waterLarge.setPhantomSize(7);
            PhantomState.of(waterLarge).large = true;
            // Reproduce summon initialization before final placement: origin/low anchor.
            waterNormal.anchorPoint = new BlockPos(0, 5, 0);
            waterLarge.anchorPoint = new BlockPos(0, 5, 0);
            waterStart = server.getTickCount();
            return false;
        }
        if (server.getTickCount() - waterStart < 160) return false;
        System.out.println("WATER_POS " + waterNormal.position() + " " + waterLarge.position());
        require(waterNormal.anchorPoint.getY() >= 92 && waterLarge.anchorPoint.getY() >= 92, "Bad origin anchors are repaired above the actual water surface");
        require(waterNormal.getY() > 76 && !waterNormal.isInWater(), "Normal phantom escapes deep water, phase " + waterPhase);
        require(waterLarge.getY() > 76 && !waterLarge.isInWater(), "Large phantom escapes deep water, phase " + waterPhase);
        waterNormal.discard(); waterLarge.discard(); waterNormal = null; waterLarge = null;
        waterPhase++;
        if (waterPhase == 2) for (BlockPos pos : BlockPos.betweenClosed(-10, 70, -10, 10, 85, 10)) level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        return false;
    }
    private Phantom flightPhantom;
    private net.minecraft.world.entity.LivingEntity flightTarget;
    private int flightStart;
    private boolean carried;
    private boolean flightStarted;
    private boolean transportStage;
    private net.minecraft.world.entity.LivingEntity transportEnemy;
    @Override public void onInitialize() {
        net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback.EVENT.register(
                (commands, context, environment) -> dispatcher = commands);
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (Boolean.getBoolean("phantom.combatOnly") && server.getTickCount() < 3) server.overworld().setChunkForced(0, 0, true);
            if (done || server.getTickCount() < 20) return;
            if (Boolean.getBoolean("phantom.combatOnly") && !server.overworld().isPositionEntityTicking(new BlockPos(8, 200, 8))) return;
            try {
                if (Boolean.getBoolean("phantom.combatOnly")) {
                    done = true;
                    checkCombat(server);
                    server.halt(false);
                    return;
                }
                if (!waterCheck(server)) return;
                if (!flightStarted) {
                    require(server.getAdvancements().get(net.minecraft.resources.Identifier.parse("aste:loaded/phantom_rework")) != null, "Phantom appears in the shared advancement tree");
                    run(server);
                    startFlight(server);
                    flightStarted = true;
                } else checkFlight(server);
            } catch (Throwable failure) {
                done = true;
                System.out.println("PHANTOM_SMOKE_FAIL");
                failure.printStackTrace();
                server.halt(false);
            }
        });
    }
    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        System.out.println("PHANTOM_CHECK " + message);
    }
    private static <T extends Entity> T spawn(ServerLevel level, EntityType<T> type, double x, double y, double z) {
        T entity = type.create(level, EntitySpawnReason.COMMAND);
        entity.setPos(x, y, z);
        level.addFreshEntity(entity);
        return entity;
    }
    private void startFlight(MinecraftServer server) throws Exception {
        var level = server.overworld();
        for (Entity old : java.util.stream.StreamSupport.stream(level.getAllEntities().spliterator(), false).toList()) old.discard();
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) level.setChunkForced(x, z, true);
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "time set midnight");
        Settings.set("difficulty", 2);
        Settings.set("transport_weight", 0);
        Settings.set("swoop_weight", 0);
        Settings.set("throw_weight", 100);
        flightTarget = spawn(level, EntityTypes.ZOMBIE, 3, 64, 3);
        ((net.minecraft.world.entity.Mob)flightTarget).setNoAi(true);
        flightPhantom = spawn(level, EntityTypes.PHANTOM, 3, 68, 3);
        flightPhantom.finalizeSpawn(level, level.getCurrentDifficultyAt(flightPhantom.blockPosition()), EntitySpawnReason.COMMAND, null);
        flightPhantom.setPhantomSize(7);
        PhantomState.of(flightPhantom).large = true;
        flightStart = server.getTickCount();
    }
    private void checkFlight(MinecraftServer server) throws Exception {
        var state = PhantomState.of(flightPhantom);
        if (flightTarget.getVehicle() == flightPhantom) carried = true;
        if (server.getTickCount() % 40 == 0) System.out.println("PHANTOM_FLIGHT tick=" + (server.getTickCount()-flightStart)
                + " action=" + state.action + " pos=" + flightPhantom.position() + " rider=" + flightTarget.getVehicle());
        if (carried && flightTarget.getVehicle() != flightPhantom && state.action == PhantomState.Action.NONE) {
            if (!transportStage) {
                require(flightTarget.getY() > 80, "Live AI captures, climbs and releases above configured height");
                startTransport(server);
                return;
            }
            require(flightTarget.position().multiply(1, 0, 1).distanceToSqr(transportEnemy.position().multiply(1, 0, 1)) <= 4,
                    "Live AI delivers natural enemy within two blocks");
            require(((net.minecraft.world.entity.Mob)flightTarget).getTarget() == transportEnemy,
                    "Transported mob targets enemy, not phantom");
            Settings.set("difficulty", -1);
            Settings.set("transport_weight", 50);
            Settings.set("swoop_weight", 30);
            Settings.set("throw_weight", 20);
            done = true;
            System.out.println("PHANTOM_SMOKE_PASS");
            server.halt(false);
        }
        if (server.getTickCount() - flightStart > 600) throw new AssertionError("Live " + (transportStage ? "transport" : "throw") + " did not finish within 30 seconds");
    }
    private void startTransport(MinecraftServer server) throws Exception {
        var level = server.overworld();
        flightPhantom.discard();
        flightTarget.discard();
        for (BlockPos pos : BlockPos.betweenClosed(-20, 63, -10, 20, 63, 10)) level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        Settings.set("transport_weight", 100);
        Settings.set("throw_weight", 0);
        transportEnemy = spawn(level, EntityTypes.SKELETON, 12, 64, 3);
        ((net.minecraft.world.entity.Mob)transportEnemy).setNoAi(true);
        flightTarget = spawn(level, EntityTypes.WOLF, -12, 64, 3);
        ((net.minecraft.world.entity.Mob)flightTarget).setNoAi(true);
        flightPhantom = spawn(level, EntityTypes.PHANTOM, 0, 68, 3);
        flightPhantom.finalizeSpawn(level, level.getCurrentDifficultyAt(flightPhantom.blockPosition()), EntitySpawnReason.COMMAND, null);
        flightPhantom.setPhantomSize(7);
        PhantomState.of(flightPhantom).large = true;
        PackLogic.anger(flightPhantom, transportEnemy);
        // Start with the wolf in the native scan box; do not depend on random circling bringing it back into range.
        flightPhantom.setTarget(transportEnemy);
        PhantomState.of(flightPhantom).choose(flightPhantom);
        flightStart = server.getTickCount();
        carried = false;
        transportStage = true;
    }
    private static void flushLight(MinecraftServer server, ServerLevel level) {
        var engine = level.getChunkSource().getLightEngine();
        engine.tryScheduleUpdate();
        var future = engine.waitForPendingTasks(0, 0);
        server.managedBlock(future::isDone);
    }
    private static void checkAdaptiveHeight(MinecraftServer server) throws Exception {
        var level = server.overworld();
        Settings.set("difficulty", 3);
        var mob = spawn(level, EntityTypes.ZOMBIE, 0, 66, 0);
        ((net.minecraft.world.entity.Mob)mob).setNoAi(true);
        require(ThrowHeight.forTarget(mob) == 19, "Normal unprotected target keeps base throw height");
        mob.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(100);
        require(ThrowHeight.forTarget(mob) == 83, "High-health enemy scales to equal health fraction, beyond 64 blocks");
        mob.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.NETHERITE_CHESTPLATE));
        require(ThrowHeight.forTarget(mob) == 83, "Unenchanted armor does not compensate fall damage");
        var boots = new ItemStack(Items.DIAMOND_BOOTS);
        boots.enchant(level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                .getOrThrow(net.minecraft.world.item.enchantment.Enchantments.FEATHER_FALLING), 4);
        mob.setItemSlot(EquipmentSlot.FEET, boots);
        double protectedHeight = ThrowHeight.forTarget(mob);
        require(protectedHeight > 83, "Feather Falling increases required throw height");
        float health = mob.getHealth();
        ThrowHeight.forTarget(mob);
        require(mob.getHealth() == health, "Height estimation does not damage the target");
        mob.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.RESISTANCE, 200, 4));
        require(ThrowHeight.forTarget(mob) == 19, "Complete fall immunity uses the base height");
        mob.removeAllEffects();
        mob.setHealth(100);
        mob.causeFallDamage(protectedHeight + .01, 1f, mob.damageSources().fall());
        require(Math.abs(mob.getHealth() - 20) < 1, "Actual protected mob fall damage preserves the baseline health fraction");
        Settings.set("difficulty", 2);
        require(ThrowHeight.forTarget(mob) == 16, "Adaptive height is disabled outside Hard");
        Settings.set("difficulty", 3);
        var profile = new GameProfile(UUID.randomUUID(), "HeightProbe");
        var player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
        player.connection = new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), player, CommonListenerCookie.createInitial(profile, false)) {
            @Override public boolean hasClientLoaded() { return true; }
        };
        player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(100);
        require(ThrowHeight.forTarget(player) == 83, "Players and mobs use the same adaptive height rule");
        player.setHealth(100);
        player.causeFallDamage(83.01, 1f, player.damageSources().fall());
        require(Math.abs(player.getHealth() - 20) < 1, "Actual player fall damage preserves the baseline health fraction");
        var phantom = spawn(level, EntityTypes.PHANTOM, 0, 340, 0);
        Vec3 waypoint = new FlightRoute().waypoint(phantom, new Vec3(0, 360, 0));
        require(waypoint.y > 340, "Flight route can ascend above building height without an artificial cap");
        phantom.discard(); mob.discard();
        Settings.set("difficulty", 2);
    }
    private static void checkDeathRest(MinecraftServer server) {
        var level = server.overworld();
        for (int policy = 0; policy < 3; policy++) {
            var profile = new GameProfile(UUID.randomUUID(), "RestProbe" + policy);
            var player = new ServerPlayer(server, level, profile, ClientInformation.createDefault());
            player.connection = new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), player, CommonListenerCookie.createInitial(profile, false));
            try { Settings.set("death_rest_policy", policy); } catch (Exception error) { throw new RuntimeException(error); }
            var rest = net.minecraft.stats.Stats.CUSTOM.get(net.minecraft.stats.Stats.TIME_SINCE_REST);
            var death = net.minecraft.stats.Stats.CUSTOM.get(net.minecraft.stats.Stats.TIME_SINCE_DEATH);
            player.getStats().setValue(player, rest, 240001);
            player.getStats().setValue(player, death, 999);
            player.die(level.damageSources().generic());
            int expected = policy == 0 ? 0 : policy == 1 ? 120000 : 240001;
            require(player.getStats().getValue(rest) == expected, "Actual player death applies rest policy " + policy);
            require(player.getStats().getValue(death) == 0, "Other vanilla death statistics still reset");
        }
    }
    private static int execute(String command, net.minecraft.commands.CommandSourceStack source) {
        int[] result = {-1};
        source.getServer().getCommands().performPrefixedCommand(
                source.withCallback((ok, value) -> result[0] = ok ? value : 0), command);
        return result[0];
    }

    private void checkCombat(MinecraftServer server) throws Exception {
        // Compare armor under the same difficulty scaling for both attackers.
        server.setDifficulty(net.minecraft.world.Difficulty.HARD, true);
        var level = server.overworld();
        Settings.set("difficulty", 3);
        var profile = new GameProfile(UUID.randomUUID(), "HelmetProbe");
        var player = new ServerPlayer(server, level, profile, ClientInformation.createDefault()) {
            @Override public net.minecraft.server.permissions.PermissionSet permissions() {
                return net.minecraft.server.permissions.PermissionSet.ALL_PERMISSIONS;
            }
        };
        player.connection = new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), player, CommonListenerCookie.createInitial(profile, false)) {
            @Override public boolean hasClientLoaded() { return true; }
        };
        level.getChunk(0, 0);
        player.setPos(8, 200, 8);
        level.addNewPlayer(player);
        var phantom = spawn(level, EntityTypes.PHANTOM, 8, 201, 8);
        var control = spawn(level, EntityTypes.ZOMBIE, 9, 201, 8);
        var spider = spawn(level, EntityTypes.SPIDER, 10, 200, 8);
        float health = spider.getHealth();
        spider.hurtServer(level, spider.damageSources().fall(), 4);
        require(spider.getHealth() == health - 4, "Spider fall damage without a shield");
        spider.discard();
        var attack = net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE;
        var meter = ThrowMeter.of(player);
        meter.tick(player);
        PackLogic.anger(phantom, player);
        player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
        player.doTick();
        var cooldown = LivingEntity.class.getDeclaredField("damageCooldownTime");
        cooldown.setAccessible(true);
        var vanillaAttack = phantom.getAttributeValue(attack);
        for (int size : new int[]{0, 7, 10}) {
            phantom.setPhantomSize(size);
            require(phantom.getAttributeValue(attack) == vanillaAttack, "Attack at size " + size + " = " + phantom.getAttributeValue(attack));
            for (boolean helmet : new boolean[]{false, true}) {
                player.setItemSlot(EquipmentSlot.HEAD, helmet ? new ItemStack(Items.IRON_HELMET) : ItemStack.EMPTY);
                player.doTick();
                player.setHealth(20);
                player.setInvulnerableTime(0);
                cooldown.setInt(player, 0);
                player.hurtServer(level, control.damageSources().mobAttack(control), 6);
                float baseline = 20 - player.getHealth();
                player.setHealth(20);
                player.setInvulnerableTime(0);
                cooldown.setInt(player, 0);
                double before = meter.progress;
                player.hurtServer(level, phantom.damageSources().mobAttack(phantom), 6);
                require(baseline > 0 && Math.abs(20 - player.getHealth() - baseline * (helmet ? .5 : 1)) < .001,
                        "Vanilla armor then helmet factor, size " + size + ", helmet " + helmet + ", control " + baseline + ", hit " + (20-player.getHealth()));
                require(meter.progress == before + (helmet ? size == 0 ? 5 : 10 : 0), "Helmet meter bonus");
                require(meter.active && PackLogic.hasThreat(player) && level.canSeeSky(player.blockPosition()),
                        "Combat active=" + meter.active + " threat=" + PackLogic.hasThreat(player) + " sky=" + level.canSeeSky(player.blockPosition()));
                meter.tick(player);
                require(meter.active, "New threat invalidates stale scan");
            }
        }
        var rest = net.minecraft.stats.Stats.CUSTOM.get(net.minecraft.stats.Stats.TIME_SINCE_REST);
        player.getStats().setValue(player, rest, 3 * 24000);
        meter.progress = 0;
        for (int i = 0; i < 20; i++) meter.tick(player);
        require(meter.active && meter.progress == 0, "Hard day three has no passive gain");
        meter.hit(player);
        require(meter.progress == 15, "Hard counterattack adds 15");
        player.getStats().setValue(player, rest, 103 * 24000);
        for (int i = 0; i < 17; i++) meter.tick(player);
        require(meter.progress == 100, "Hard day 103 gains five points per tick");
        var state = PhantomState.of(phantom);
        state.large = true;
        meter.clear();
        meter.attacked();
        meter.progress = 50;
        meter.tick(player);
        require(meter.warned && meter.progress == 55, "Nearby large phantom warns at threshold");
        phantom.setTarget(player);
        meter.progress = 100;
        state.tick(phantom);
        require(!state.special(), "An idle tick cannot start a throw even at full meter");
        meter.progress = 75;
        phantom.getRandom().setSeed(314159L);
        state.choose(phantom);
        require(state.isThrowing(player) && state.warningTicks == 30 && meter.progress == 75,
                "Attack selects a throw at 75 without inflating the meter");
        var height = PhantomState.class.getDeclaredField("throwHeight");
        height.setAccessible(true);
        require(height.getDouble(state) == 14.25, "75 percent of 19 blocks");
        state.tick(phantom);
        require(state.warningTicks == 29, "Early throw continues below 100");
        state.finish(phantom);
        meter.clear();
        meter.attacked();
        var random = net.minecraft.util.RandomSource.create(51L);
        meter.progress = 49.99;
        require(!Display.playerMarked(player) && !meter.tryThrow(random), "Below threshold");
        for (int percent : new int[]{50, 75, 100}) {
            meter.progress = percent;
            int successes = 0;
            for (int i = 0; i < 10000; i++) if (meter.tryThrow(random)) successes++;
            require(Display.playerMarked(player) && Math.abs(successes - percent * 100) <= (percent == 100 ? 0 : 200),
                    "Independent attack rolls at " + percent + "%: " + successes + "/10000");
            player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(100);
            phantom.getRandom().setSeed(314159L);
            state.choose(phantom);
            require(state.isThrowing(player) && height.getDouble(state) == 83 * (percent / 100.0),
                    "Progress scales adaptive height at " + percent + "%");
            require(!meter.tryThrow(random), "An existing grab reserves its player");
            state.finish(phantom);
            meter.attacked();
        }
        meter.clear();
        phantom.setTarget(null);
        phantom.setPos(8, 201, 8);
        player.setPos(8, 200, 8);
        control.setPos(9, 200, 8);
        var source = player.createCommandSourceStack();
        require(execute("aste phantom debug throw 8 @s", source) == 0, "Natural phantom cannot be commandeered");
        phantom.addTag("phantom_rework.debug." + player.getUUID());
        require(execute("aste phantom debug throw 8 @s", source) == 1, "Debug command selects player");
        meter.tick(player);
        require(meter.debugLocked(player) && Display.playerMarked(player) && state.warningTicks == 30
                && Math.abs(meter.progress - 800.0 / 83) < .001 && height.getDouble(state) == 8,
                "Low throw has ring, height-based meter and full windup");
        require(execute("aste phantom debug throw 19", source) == 0, "Busy carrier cannot restart");
        for (int tick = 0; tick < 30; tick++) state.tick(phantom);
        require(state.warningTicks == 0 && !player.isPassenger(), "Complete warning before pickup");
        phantom.setPos(player.position());
        state.tick(phantom);
        require(player.getVehicle() == phantom && !Display.playerMarked(player) && meter.debugLocked(player),
                "Real pickup hides ring and retains meter");
        state.finish(phantom);
        require(!player.isPassenger() && meter.progress == 0 && !meter.debugLocked(player), "Release clears HUD and lock");
        phantom.setPos(8, 201, 8);
        var bat = spawn(level, EntityTypes.BAT, 8, 201, 8);
        var debugZombie = spawn(level, EntityTypes.ZOMBIE, 13, 200, 8);
        debugZombie.addTag("phantom_rework.debug." + player.getUUID());
        require(execute("aste phantom debug throw 32", source) == 1 && Display.mobMarked(phantom, debugZombie)
                && !Display.mobMarked(phantom, control), "Owned debug zombie beats closer natural zombie");
        state.finish(phantom);
        debugZombie.discard();
        require(execute("aste phantom debug throw 19", source) == 1 && Display.mobMarked(phantom, control)
                && !Display.mobMarked(phantom, bat) && height.getDouble(state) == 19, "Ground mob marked, flying target skipped");
        state.finish(phantom);
        require(!Display.mobMarked(phantom, control), "Mob marker clears after release");
        for (String kind : new String[]{"fall_zombie", "max_fall_zombie"}) {
            require(execute("aste phantom debug spawn " + kind, source) == 1, "Spawn " + kind);
            var owned = level.getEntitiesOfClass(net.minecraft.world.entity.monster.zombie.Zombie.class,
                    player.getBoundingBox().inflate(300), mob -> mob.entityTags().contains("phantom_rework.debug." + player.getUUID())).getFirst();
            owned.setPos(13, 200, 8);
            require(execute("aste phantom debug throw 8", source) == 1 && Display.mobMarked(phantom, owned), "Throw " + kind);
            state.finish(phantom);
            require(!Display.mobMarked(phantom, owned), "Clear marker for " + kind);
            owned.discard();
        }
        execute("aste phantom debug clear", source);
        require(phantom.isRemoved() && !control.isRemoved(), "Debug cleanup preserves natural mobs");
        bat.discard();
        phantom.discard();
        control.discard();
        System.out.println("PHANTOM_COMBAT_OK");
    }
    private void run(MinecraftServer server) throws Exception {
        var level = server.overworld();
        level.getChunk(0, 0);
        for (Entity old : java.util.stream.StreamSupport.stream(level.getAllEntities().spliterator(), false).toList()) old.discard();
        for (BlockPos clear : BlockPos.betweenClosed(-20, 64, -20, 20, 100, 20)) level.setBlockAndUpdate(clear, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(new BlockPos(4, 67, 0), Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(new BlockPos(0, 67, 0), Blocks.AIR.defaultBlockState());
        flushLight(server, level);
        for (BlockPos pos : BlockPos.betweenClosed(-8, 63, -8, 8, 63, 8)) level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        Settings.set("difficulty", 2);
        checkDeathRest(server);
        checkAdaptiveHeight(server);
        Settings.set("difficulty", 0);
        require(Settings.largeChance(level) == 0, "Passive preset never generates large phantoms");
        Settings.set("difficulty", 1);
        Settings.set("large_chance", 1);
        require(Settings.largeChance(level) == 0, "Easy preset forbids large phantoms even with custom chance");
        Settings.set("difficulty", 3);
        require(Settings.get("throw_height") == 19 && Settings.get("insomnia_multiplier") == 1, "Hard preset applies one set of editable parameters");
        Settings.set("difficulty", 2);
        var profile = new GameProfile(UUID.randomUUID(), "PhantomTest");
        var player = new ServerPlayer(server, level, profile, ClientInformation.createDefault()) {
            @Override public net.minecraft.server.permissions.PermissionSet permissions() {
                return net.minecraft.server.permissions.PermissionSet.ALL_PERMISSIONS;
            }
        };
        var connection = new Connection(PacketFlow.SERVERBOUND);
        player.connection = new ServerGamePacketListenerImpl(server, connection, player, CommonListenerCookie.createInitial(profile, false)) {
            @Override public boolean hasClientLoaded() { return true; }
        };
        player.setPos(0, 64, 0);
        level.addNewPlayer(player);
        var grown = spawn(level, EntityTypes.PHANTOM, 20, 90, 20);
        PhantomState.of(grown).large = true;
        var rest = net.minecraft.stats.Stats.CUSTOM.get(net.minecraft.stats.Stats.TIME_SINCE_REST);
        int originalRest = player.getStats().getValue(rest);
        player.getStats().setValue(player, rest, 72 * 24000);
        LargeHealth.initialize(grown, player);
        require(grown.getMaxHealth() == 72 && grown.getHealth() == 72, "72 insomnia days produces a full-health 72-HP large phantom");
        grown.setHealth(18);
        player.getStats().setValue(player, rest, 100 * 24000);
        LargeHealth.initialize(grown, player);
        require(grown.getMaxHealth() == 72 && grown.getHealth() == 18, "Large phantom health initializes once without continuous healing");
        player.getStats().setValue(player, rest, originalRest);
        var captive = spawn(level, EntityTypes.ZOMBIE, 20, 90, 20);
        var carrierState = PhantomState.of(grown);
        carrierState.action = PhantomState.Action.THROW;
        carrierState.subject = captive.getUUID();
        require(Display.mobMarked(grown, captive), "Throw-locked mob has a ring before capture");
        captive.startRiding(grown, true, true);
        require(!Display.mobMarked(grown, captive), "Captured mob loses its throw ring");
        boolean passengerHit = grown.hurtServer(level, captive.damageSources().mobAttack(captive), 3);
        require(!passengerHit && grown.getHealth() == 18, "Carried zombie cannot directly melee its carrier");
        var outsider = spawn(level, EntityTypes.ZOMBIE, 21, 90, 20);
        require(grown.hurtServer(level, outsider.damageSources().mobAttack(outsider), 3), "Other mobs can still damage a carrying phantom");
        require(grown.hurtServer(level, captive.damageSources().thorns(captive), 4), "Passive retaliation is not suppressed as captive melee");
        carrierState.finish(grown);
        var point = Display.ringPoint(captive, 0).subtract(captive.position());
        require(Math.abs(point.y - .06) < .00001 && Math.abs(Math.atan2(point.z, point.x) - Math.PI / 12) < .00001,
                "Blue ring shares KQC ground plane and offsets points by 15 degrees");
        var playerMeter = ThrowMeter.of(player);
        playerMeter.progress = 49.99;
        require(!Display.playerMarked(player), "Player ring is hidden below 50 progress");
        playerMeter.progress = 50;
        require(Display.playerMarked(player), "Player ring appears at 50 progress");
        carrierState.action = PhantomState.Action.THROW;
        carrierState.subject = player.getUUID();
        player.startRiding(grown, true, true);
        require(!Display.playerMarked(player), "Captured player's ring is hidden while progress remains full");
        carrierState.finish(grown); playerMeter.clear();
        grown.discard(); captive.discard(); outsider.discard();
        var phantom = spawn(level, EntityTypes.PHANTOM, 2, 65, 0);
        phantom.finalizeSpawn(level, level.getCurrentDifficultyAt(phantom.blockPosition()), EntitySpawnReason.COMMAND, null);
        var state = PhantomState.of(phantom);
        require(state.target(phantom) != player, "Neutral phantom does not target a player");
        var zombie = spawn(level, EntityTypes.ZOMBIE, 4, 64, 0);
        require(PackLogic.prey(zombie), "Uncovered zombie is eligible prey");
        for (String name : new String[]{"zombie_horse", "zoglin", "zombie_nautilus", "camel_husk"}) {
            var type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(name));
            var candidate = (net.minecraft.world.entity.LivingEntity)spawn(level, type, 8, 64, 8);
            level.setBlockAndUpdate(candidate.blockPosition().above(5), Blocks.AIR.defaultBlockState());
            flushLight(server, level);
            require(PackLogic.prey(candidate), "Expanded rotten-flesh prey enabled: " + name);
            candidate.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            require(!PackLogic.prey(candidate), "Headwear protects expanded prey: " + name);
            candidate.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            level.setBlockAndUpdate(candidate.blockPosition().above(5), Blocks.STONE.defaultBlockState());
            flushLight(server, level);
            require(!PackLogic.prey(candidate), "Shelter protects expanded prey: " + name);
            level.setBlockAndUpdate(candidate.blockPosition().above(5), Blocks.AIR.defaultBlockState());
            flushLight(server, level);
            candidate.discard();
        }
        var cow = spawn(level, EntityTypes.COW, 10, 64, 10);
        require(!PackLogic.prey(cow), "Unlisted livestock remains protected by default");
        Settings.target("minecraft:cow", true, level);
        require(PackLogic.prey(cow), "Custom entity ID enables hunting");
        cow.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        require(!PackLogic.prey(cow), "Custom targets retain headwear protection");
        cow.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        Settings.load();
        require(Settings.additionalTargets().contains("minecraft:cow"), "Custom list survives a configuration reload");
        Settings.set("gain_cap", Settings.get("gain_cap"));
        Settings.load();
        require(Settings.additionalTargets().contains("minecraft:cow"), "Numeric settings preserve the custom list");
        Settings.target("minecraft:cow", false, level);
        require(!PackLogic.prey(cow), "Removing a custom ID disables hunting");
        boolean invalidTarget = false;
        try { Settings.target("minecraft:not_a_mob", true, level); } catch (IllegalArgumentException expected) { invalidTarget = true; }
        require(invalidTarget, "Unknown custom IDs are rejected");
        cow.discard();
        zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
        require(!PackLogic.prey(zombie), "Helmet protects prey");
        zombie.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        level.setBlockAndUpdate(zombie.blockPosition().above(3), Blocks.STONE.defaultBlockState());
        flushLight(server, level);
        require(!PackLogic.prey(zombie), "Roof protects prey");
        level.setBlockAndUpdate(zombie.blockPosition().above(3), Blocks.AIR.defaultBlockState());
        flushLight(server, level);
        require(state.target(phantom) == zombie, "Hunting selects eligible zombie");
        var skeleton = spawn(level, EntityTypes.SKELETON, 6, 64, 0);
        phantom.setTarget(zombie);
        PackLogic.attacked(zombie, skeleton);
        require(state.enemies.containsKey(skeleton.getUUID()), "Interfering skeleton becomes hostile");
        state.enemies.clear();
        PackLogic.anger(phantom, player);
        var meter = ThrowMeter.of(player);
        require(!meter.active, "Acquiring hostility alone does not start the meter");
        player.hurtServer(level, phantom.damageSources().mobAttack(phantom), 1);
        require(meter.active, "Real phantom damage starts the meter");
        Settings.set("difficulty", 2);
        meter.progress = 10;
        meter.hit(player);
        meter.hit(player);
        require(meter.progress == 22, "Same-tick multi-hit is counted once");
        meter.blocked(2);
        require(meter.progress == 0 && !meter.active, "Shield deduction clamps and waits");
        meter.progress = 100;
        Settings.set("difficulty", 3);
        meter.blocked(3);
        require(meter.progress == 67 && !meter.active, "Hard shield retains 67 progress");
        meter.attacked();
        require(meter.active && meter.progress == 67, "Next hit resumes retained progress");
        Settings.set("difficulty", 2);
        meter.progress = 10;
        meter.tick(player);
        require(meter.progress > 10, "Normal difficulty gains progress while threatened");
        level.setBlockAndUpdate(player.blockPosition().above(3), Blocks.STONE.defaultBlockState());
        flushLight(server, level);
        meter.coveredSeconds = 20;
        meter.progress = .1;
        meter.tick(player);
        require(meter.progress == 0 && !meter.active, "Cover reaching zero ends the cycle");
        level.setBlockAndUpdate(player.blockPosition().above(3), Blocks.AIR.defaultBlockState());
        state.large = true;
        phantom.setPhantomSize(7);
        meter.active = true;
        meter.progress = 100;
        phantom.setTarget(player);
        state.choose(phantom);
        require(state.action == PhantomState.Action.THROW && state.warningTicks == 30, "Full meter starts 1.5-second throw warning");
        require(meter.progress == 100, "Throw warning retains the full meter");
        var competitor = spawn(level, EntityTypes.PHANTOM, 2, 65, 1);
        var competingState = PhantomState.of(competitor);
        competingState.large = true;
        PackLogic.anger(competitor, player);
        competitor.setTarget(player);
        competingState.choose(competitor);
        require(!competingState.isThrowing(player), "A second phantom cannot reserve the same player");
        state.warningTicks = 0;
        phantom.setPos(player.position());
        state.tick(phantom);
        require(player.getVehicle() == phantom, "Throw attaches player to phantom");
        competitor.discard();
        player.stopRiding();
        require(player.getVehicle() == phantom, "Sneaking cannot escape a live grab");
        state.finish(phantom);
        require(!player.isPassenger() && meter.progress == 0 && !meter.active, "Release clears meter and frees player");
        require(player.fallDistance == 0, "Release resets fall distance");
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
        player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
        player.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.DIAMOND_LEGGINGS));
        player.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.DIAMOND_BOOTS));
        player.doTick();
        require(player.getArmorValue() > 0, "Armor attributes are applied before verification");
        require(ArmorRules.helmet(player), "Diamond helmet counts for phantom protection");
        player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        player.doTick();
        require(!ArmorRules.helmet(player), "Body armor alone does not count as a helmet");
        // Actual shield use goes through the grab path, not just the meter helper.
        player.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
        player.startUsingItem(net.minecraft.world.InteractionHand.OFF_HAND);
        for (int i = 0; i < 6; i++) player.doTick();
        player.setPos(0, 64, 0);
        player.setYRot(0);
        phantom.setPos(0, 64, 1);
        meter.progress = 100;
        meter.active = true;
        state.retryAt = 0;
        phantom.setTarget(player);
        state.choose(phantom);
        state.warningTicks = 0;
        state.tick(phantom);
        require(!player.isPassenger() && meter.progress == 50 && !meter.active, "Front shield blocks real grab and retains Normal progress");
        player.stopUsingItem();
        player.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        var bat = spawn(level, EntityTypes.BAT, 6, 66, 0);
        require(!PackLogic.canGrab(bat), "Flying mobs are excluded from grabbing");
        // One item stack can be eaten by two phantoms without duplicating its last item.
        phantom.setTarget(null);
        state.enemies.clear();
        var meal = new net.minecraft.world.entity.item.ItemEntity(level, 2, 64, 2, new ItemStack(Items.ROTTEN_FLESH, 1));
        level.addFreshEntity(meal);
        phantom.setPos(2, 64.5, 2);
        state.action = PhantomState.Action.FEED;
        state.food = meal.getUUID();
        state.eatingTicks = 99;
        state.tick(phantom);
        require(!meal.isAlive() && meal.getItem().isEmpty(), "Feeding consumes the final rotten flesh exactly once");
        var crashPhantom = spawn(level, EntityTypes.PHANTOM, 4, 66, 4);
        var crashVictim = spawn(level, EntityTypes.ZOMBIE, 4, 66, 4);
        crashVictim.startRiding(crashPhantom, true, true);
        var crashState = PhantomState.of(crashPhantom);
        crashState.action = PhantomState.Action.THROW;
        crashState.subject = crashVictim.getUUID();
        crashState.opponent = crashVictim.getUUID();
        crashPhantom.setDeltaMovement(0, .35, 0);
        crashState.tick(crashPhantom);
        crashPhantom.verticalCollision = true;
        float crashHealth = crashVictim.getHealth();
        crashState.afterMovement(crashPhantom);
        require(crashVictim.getHealth() < crashHealth && crashPhantom.getHealth() < 20, "Fast collision damages carrier and passenger");
        float afterCrash = crashVictim.getHealth();
        var immunity = net.minecraft.world.entity.LivingEntity.class.getDeclaredField("damageCooldownTime");
        immunity.setAccessible(true);
        immunity.setInt(crashVictim, 0);
        immunity.setInt(crashPhantom, 0);
        crashState.afterMovement(crashPhantom);
        require(crashVictim.getHealth() == afterCrash, "Same collision is not charged twice even without damage immunity");
        crashPhantom.kill(level);
        require(!crashVictim.isPassenger() && crashVictim.fallDistance == 0, "Carrier death releases and resets passenger fall distance");
        var wolf = spawn(level, EntityTypes.WOLF, -15, 64, 0);
        require(PackLogic.canTransport(wolf, skeleton, phantom), "Vanilla wolf targeting recognizes distant skeleton transport");
        var closeWolf = spawn(level, EntityTypes.WOLF, 5, 64, 0);
        require(!PackLogic.canTransport(closeWolf, skeleton, phantom), "Nearby natural enemy is excluded from transport");
        Settings.set("difficulty", 0);
        state.tick(phantom);
        require(state.enemies.isEmpty() && phantom.getTarget() == null, "Peaceful mode clears combat");
        var options = player.clientInformation();
        var fields = ClientInformation.class.getRecordComponents();
        var args = new Object[fields.length];
        var types = new Class<?>[fields.length];
        for (int i = 0; i < fields.length; i++) {
            types[i] = fields[i].getType();
            args[i] = fields[i].getAccessor().invoke(options);
            if (fields[i].getName().equals("language")) args[i] = "zh_cn";
        }
        player.updateOptions(ClientInformation.class.getDeclaredConstructor(types).newInstance(args));
        Menu.open(player, 0);
        for (String key : Settings.OPTIONS.keySet()) {
            require(Menu.pageFor(key) > 0, "Setting has a category: " + key);
            Menu.open(player, Menu.pageFor(key));
        }
        if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("kqc")) {
            Class.forName("uk.aste.kqc.SettingsMenu").getMethod("projectPage", ServerPlayer.class,
                    net.minecraft.resources.Identifier.class, int.class).invoke(null, player,
                    net.minecraft.resources.Identifier.fromNamespaceAndPath("aste", "loaded/phantom_rework"), 1);
            require(true, "KQC project page routes to phantom settings");
            var method = Class.forName("uk.aste.kqc.SettingsMenu").getDeclaredMethod("projects", ServerPlayer.class);
            method.setAccessible(true);
            boolean translated = false;
            for (Object project : (java.util.List<?>)method.invoke(null, player)) {
                var idMethod = project.getClass().getDeclaredMethod("id"); idMethod.setAccessible(true);
                var titleMethod = project.getClass().getDeclaredMethod("title"); titleMethod.setAccessible(true);
                if (idMethod.invoke(project).toString().equals("aste:loaded/phantom_rework"))
                    translated = ((net.minecraft.network.chat.Component) titleMethod.invoke(project)).getString().equals("幻翼重做");
            }
            require(translated, "Chinese shared directory uses translated phantom title");
        }
        meter.progress = 67;
        meter.active = false;
        var saved = net.minecraft.world.level.storage.TagValueOutput.createWithContext(net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess());
        meter.save(saved);
        var restored = new ThrowMeter();
        restored.load(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess(), saved.buildResult()));
        require(restored.progress == 67 && !restored.active, "Meter persistence preserves paused partial progress");
        var mobSaved = net.minecraft.world.level.storage.TagValueOutput.createWithContext(net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess());
        state.save(mobSaved);
        var restoredState = new PhantomState();
        restoredState.load(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess(), mobSaved.buildResult()));
        require(restoredState.pack.equals(state.pack) && restoredState.large, "Phantom persistence preserves pack and size");
        require(dispatcher.getRoot().getChild("aste") != null, "Shared aste command root is registered");
        Settings.set("difficulty", 3);
        Settings.set("large_chance", 1);
        server.setDifficulty(net.minecraft.world.Difficulty.HARD, true);
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "time set midnight");
        level.updateSkyBrightness();
        player.setPos(0, 70, 0);
        player.getStats().setValue(player, net.minecraft.stats.Stats.CUSTOM.get(net.minecraft.stats.Stats.TIME_SINCE_REST), 72 * 24000);
        var oldPhantoms = level.getEntitiesOfClass(Phantom.class, player.getBoundingBox().inflate(96)).stream().map(Entity::getUUID).collect(java.util.stream.Collectors.toSet());
        var healthSpawner = new net.minecraft.world.level.levelgen.PhantomSpawner();
        var spawnDelay = healthSpawner.getClass().getDeclaredField("nextTick"); spawnDelay.setAccessible(true);
        for (int attempt = 0; attempt < 30; attempt++) { spawnDelay.setInt(healthSpawner, 0); healthSpawner.tick(level, true); }
        var spawnedLarge = level.getEntitiesOfClass(Phantom.class, player.getBoundingBox().inflate(96), entity -> !oldPhantoms.contains(entity.getUUID()));
        require(!spawnedLarge.isEmpty() && spawnedLarge.stream().allMatch(entity -> entity.getMaxHealth() == 72),
                "Natural spawner uses its triggering player's insomnia to set 72 HP");
        for (var entity : spawnedLarge) entity.discard();
        Settings.set("difficulty", 0);
        server.setDifficulty(net.minecraft.world.Difficulty.PEACEFUL, true);
        phantom.checkDespawn();
        require(phantom.isAlive(), "Existing passive phantoms survive world Peaceful");
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "time set midnight");
        level.updateSkyBrightness();
        player.setPos(0, 70, 0);
        player.getStats().setValue(player, net.minecraft.stats.Stats.CUSTOM.get(net.minecraft.stats.Stats.TIME_SINCE_REST), 24000 * 103);
        var spawner = new net.minecraft.world.level.levelgen.PhantomSpawner();
        var nextSpawn = spawner.getClass().getDeclaredField("nextTick");
        nextSpawn.setAccessible(true);
        System.out.println("PHANTOM_SPAWN_DEBUG sky=" + level.getSkyDarken() + " visible=" + level.canSeeSky(player.blockPosition())
                + " players=" + level.players().size() + " time=" + level.getOverworldClockTime()
                + " rest=" + player.getStats().getValue(net.minecraft.stats.Stats.CUSTOM.get(net.minecraft.stats.Stats.TIME_SINCE_REST))
                + " mobs=" + level.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.SPAWN_MOBS)
                + " monsters=" + level.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.SPAWN_MONSTERS)
                + " phantoms=" + level.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.SPAWN_PHANTOMS)
                + " sea=" + level.getSeaLevel() + " playerY=" + player.getY() + " spectator=" + player.isSpectator()
                + " tier=" + Settings.difficulty(level));
        long initialCount = level.getEntitiesOfClass(Phantom.class, player.getBoundingBox().inflate(64)).size();
        for (int i = 0; i < 100; i++) {
            nextSpawn.setInt(spawner, 0);
            spawner.tick(level, false);
        }
        System.out.println("PHANTOM_SPAWN_NEXT " + nextSpawn.getInt(spawner));
        require(level.getEntitiesOfClass(Phantom.class, player.getBoundingBox().inflate(64)).size() == initialCount,
                "World Peaceful does not naturally spawn phantoms");
        Settings.set("difficulty", 3);
        phantom.checkDespawn();
        require(phantom.isAlive(), "Explicit combat difficulty preserves phantoms in world Peaceful");
        for (var slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET})
            player.setItemSlot(slot, ItemStack.EMPTY);
        player.doTick();
        player.setHealth(20);
        immunity.setInt(player, 0);
        boolean fixedHit = player.hurtServer(level, phantom.damageSources().mobAttack(phantom), 2);
        System.out.println("PHANTOM_DIFFICULTY_DEBUG hit=" + fixedHit + " health=" + player.getHealth() + " armor=" + player.getArmorValue());
        require(Math.abs(player.getHealth() - 17) < .001, "Phantom damage follows explicit Hard difficulty in world Peaceful");
        server.setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
        Settings.set("difficulty", -1);

        var source = player.createCommandSourceStack();
        execute("aste phantom debug days 103", source);
        require(player.getStats().getValue(net.minecraft.stats.Stats.CUSTOM.get(net.minecraft.stats.Stats.TIME_SINCE_REST)) == 103 * 24000,
                "Debug days command updates the native rest statistic");
        require(execute("aste phantom debug spawn pack", source) == 3, "Debug pack creates three phantoms immediately");
        var debugPack = level.getEntitiesOfClass(Phantom.class, player.getBoundingBox().inflate(128),
                p -> p.entityTags().contains("phantom_rework.debug." + player.getUUID()));
        require(debugPack.stream().filter(p -> PhantomState.of(p).large).count() == 1
                        && debugPack.stream().map(p -> PhantomState.of(p).pack).distinct().count() == 1
                        && debugPack.stream().allMatch(p -> PhantomState.of(p).enemies.isEmpty()),
                "Debug pack is neutral with two normal and one large sharing a pack");
        execute("aste phantom debug progress 90", source);
        require(meter.progress == 90 && meter.active, "Debug progress updates the player's active meter");
        require(execute("aste phantom debug clear", source) == 3 && phantom.isAlive(),
                "Debug cleanup preserves untagged phantoms");
        execute("aste phantom debug progress 0", source);
        require(meter.progress == 0 && !meter.active, "Debug zero clears the progress cycle");
        require(execute("aste phantom debug spawn fall_zombie", source) == 1, "Debug Feather Falling zombie spawns");
        require(execute("aste phantom debug spawn max_fall_zombie", source) == 1, "Debug maximum-health zombie spawns");
        var testZombies = level.getEntitiesOfClass(net.minecraft.world.entity.monster.zombie.Zombie.class, player.getBoundingBox().inflate(128),
                entity -> entity.entityTags().contains("phantom_rework.debug." + player.getUUID()));
        require(testZombies.size() == 2, "Both debug zombies are owned by the operator");
        var feather = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                .getOrThrow(net.minecraft.world.item.enchantment.Enchantments.FEATHER_FALLING);
        for (var testZombie : testZombies) {
            require(testZombie.getItemBySlot(EquipmentSlot.HEAD).isEmpty() && !testZombie.isNoAi(), "Debug prey is unhelmeted with AI enabled");
            require(net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(feather, testZombie.getItemBySlot(EquipmentSlot.FEET)) == 4,
                    "Debug zombie boots have maximum normal Feather Falling");
            if (testZombie.entityTags().contains("phantom_rework.max_fall_zombie"))
                require(testZombie.getMaxHealth() == ((net.minecraft.world.entity.ai.attributes.RangedAttribute)net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH.value()).getMaxValue()
                        && testZombie.getHealth() == testZombie.getMaxHealth(), "Maximum-health zombie is at the native attribute limit and fully healed");
        }
        require(execute("aste phantom debug clear", source) == 2, "Debug cleanup removes both test zombies");
        player.remove(Entity.RemovalReason.DISCARDED);
    }
}
