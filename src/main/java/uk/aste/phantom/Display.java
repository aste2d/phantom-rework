package uk.aste.phantom;

import java.util.*;
import net.minecraft.core.particles.TrailParticleOption;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.BossEvent;
import net.minecraft.world.phys.Vec3;

public final class Display {
    public static final String HEARING_TAG = "aste.hearing_accessibility";
    private record Bars(ServerBossEvent own, ServerBossEvent nearby) {}
    private static final Map<UUID, Bars> bars = new HashMap<>();
    public static Vec3 ringPoint(LivingEntity target, int index) {
        double radius = target.getBbWidth() * .55 + .16;
        double angle = index * Math.PI * 2 / 12 + Math.PI / 12;
        return target.position().add(radius * Math.cos(angle), .06, radius * Math.sin(angle));
    }
    public static boolean playerMarked(ServerPlayer player) {
        var meter = ThrowMeter.of(player);
        return (meter.progress >= ThrowMeter.WARNING || meter.debugLocked(player)) && !(player.getVehicle() instanceof Phantom);
    }
    public static boolean mobMarked(Phantom carrier, LivingEntity target) {
        var state = PhantomState.of(carrier);
        return !(target instanceof ServerPlayer) && target.isAlive() && !target.isPassenger()
                && state.action == PhantomState.Action.THROW && target.getUUID().equals(state.subject);
    }
    public static void tick(MinecraftServer server) {
        var online = new HashSet<UUID>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            online.add(player.getUUID());
            ThrowMeter.of(player).tick(player);
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (server.getTickCount() % 2 == 0) {
                if (playerMarked(player)) particles(player, player);
                // Work only around viewers; avoid scanning every entity in every loaded chunk.
                var marked = new HashSet<UUID>();
                for (Phantom phantom : player.level().getEntitiesOfClass(Phantom.class, player.getBoundingBox().inflate(96))) {
                    var state = PhantomState.of(phantom);
                    if (state.subject != null && player.level().getEntity(state.subject) instanceof LivingEntity target
                            && mobMarked(phantom, target) && target.distanceToSqr(player) <= 32 * 32 && marked.add(target.getUUID()))
                        particles(target, player);
                }
                for (ServerPlayer other : player.level().players())
                    if (other != player && playerMarked(other) && other.distanceToSqr(player) <= 32 * 32) particles(other, player);
            }
            if (server.getTickCount() % 4 != 0) continue;
            double progress = ThrowMeter.of(player).progress;
            boolean hearing = player.entityTags().contains(HEARING_TAG);
            if (!hearing && !ThrowMeter.of(player).debugLocked(player)) { remove(player.getUUID()); continue; }
            Bars pair = bars.computeIfAbsent(player.getUUID(), id -> new Bars(bar(BossEvent.BossBarColor.BLUE), bar(BossEvent.BossBarColor.WHITE)));
            show(pair.own, player, progress);
            if (!hearing) { pair.nearby.removeAllPlayers(); continue; }
            double nearby = player.level().players().stream().filter(other -> other != player && other.distanceToSqr(player) <= 16 * 16)
                    .mapToDouble(other -> ThrowMeter.of(other).progress).max().orElse(0);
            show(pair.nearby, player, nearby);
        }
        for (UUID id : List.copyOf(bars.keySet())) if (!online.contains(id)) remove(id);
    }
    private static ServerBossEvent bar(BossEvent.BossBarColor color) {
        return new ServerBossEvent(UUID.randomUUID(), Component.empty(), color, BossEvent.BossBarOverlay.PROGRESS);
    }
    private static void show(ServerBossEvent bar, ServerPlayer player, double progress) {
        if (progress <= 0) { bar.removeAllPlayers(); return; }
        bar.addPlayer(player);
        bar.setProgress((float)(progress / 100));
    }
    private static void particles(LivingEntity target, ServerPlayer viewer) {
        int color = viewer == target ? 0x374377 : 0x5061A4;
        var level = (net.minecraft.server.level.ServerLevel)target.level();
        for (int i = 0; i < 12; i++) {
            Vec3 point = ringPoint(target, i);
            level.sendParticles(viewer, new TrailParticleOption(point, color, 2), true, false,
                    point.x, point.y, point.z, 1, 0, 0, 0, 0);
        }
    }
    private static void remove(UUID id) {
        Bars pair = bars.remove(id);
        if (pair != null) { pair.own.removeAllPlayers(); pair.nearby.removeAllPlayers(); }
    }
    public static void clear() { for (UUID id : List.copyOf(bars.keySet())) remove(id); }
}
