package uk.aste.phantom;

import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

public final class ThrowMeter {
    public static final int WARNING = 50;
    private long nextThrowCheck;
    public double progress;
    public boolean active;
    public boolean warned;
    public double coveredSeconds;
    public UUID carrier;
    public long lastAttackTick = Long.MIN_VALUE;
    private long nextThreatCheck;
    private boolean threatened;

    public static ThrowMeter of(ServerPlayer player) { return ((PlayerAccess) player).phantomRework$meter(); }

    public void attacked() {
        if (carrier != null) return;
        // An attack can occur before the next cached threat scan.
        nextThreatCheck = Long.MIN_VALUE;
        if (active) return;
        active = true;
        coveredSeconds = 0;
        warned = false;
    }

    public void helmetHit(boolean large) {
        if (active && carrier == null) progress = Math.min(100, progress + (large ? 10 : 5));
    }

    public void hit(ServerPlayer player) {
        long tick = player.level().getGameTime();
        if (!active || carrier != null || lastAttackTick == tick) return;
        lastAttackTick = tick;
        int difficulty = Settings.difficulty(player.level());
        if (difficulty > 0) progress = Math.min(100, progress + Settings.get("hit_gain"));
    }

    // One shared roll per player, so a pack cannot roll once per member per tick.
    public boolean tryThrow(long tick, net.minecraft.util.RandomSource random) {
        if (!active || progress < WARNING) return false;
        if (progress >= 100) return true;
        if (carrier != null || tick < nextThrowCheck) return false;
        nextThrowCheck = tick + 100;
        return random.nextDouble() < .1 + .9 * (progress - WARNING) / (100 - WARNING);
    }

    public void blocked(int difficulty) {
        progress = Math.max(0, progress - Settings.get("shield_cost"));
        carrier = null;
        nextThrowCheck = 0;
        active = false;
        warned = false;
        coveredSeconds = 0;
    }

    public void clear() {
        progress = 0;
        nextThrowCheck = 0;
        active = false;
        warned = false;
        coveredSeconds = 0;
        carrier = null;
    }

    public void tick(ServerPlayer player) {
        if (!player.isAlive() || player.isSleeping() || player.isCreative() || player.isSpectator()
                || Settings.difficulty(player.level()) <= 0) {
            clear();
            return;
        }
        if (carrier != null) {
            var entity = player.level().getEntity(carrier);
            if (entity instanceof net.minecraft.world.entity.monster.Phantom phantom
                    && PhantomState.of(phantom).isThrowing(player)) {
                return;
            }
            // A disconnected/reloaded player must not remain locked to a missing carrier.
            carrier = null;
        }
        long tick = player.level().getGameTime();
        if (tick >= nextThreatCheck) {
            threatened = PackLogic.hasThreat(player);
            nextThreatCheck = tick + 10;
        }
        if (!threatened) {
            progress = Math.max(0, progress - Settings.get("disengage_drain") / 20);
            coveredSeconds = 0;
            if (progress == 0) clear();
            return;
        }
        if (!active) return;
        double gain = passiveGain(player);
        coveredSeconds = player.level().canSeeSky(player.blockPosition()) ? 0 : coveredSeconds + .05;
        progress = Math.clamp(progress + (gain - Settings.get("cover_drain") * coveredSeconds) / 20, 0, 100);
        if (progress == 0 && coveredSeconds > 0) clear();
        if (!warned && progress >= WARNING && progress < 100) {
            var phantom = PackLogic.nearestLargeEnemy(player);
            if (phantom != null) {
                PhantomState.roar(phantom);
                warned = true;
            }
        }
    }

    public static double passiveGain(ServerPlayer player) {
        int days = player.getStats().getValue(Stats.CUSTOM.get(Stats.TIME_SINCE_REST)) / 24000;
        return Math.min(Settings.get("gain_cap"), Settings.get("passive_gain")
                + Math.max(0, days - 3) * Settings.get("insomnia_multiplier"));
    }

    public void save(ValueOutput output) {
        var child = output.child("phantom_rework");
        child.putDouble("progress", progress);
        child.putBoolean("active", active);
        child.putBoolean("warned", warned);
        child.putDouble("cover_seconds", coveredSeconds);
        if (carrier != null) child.putString("carrier", carrier.toString());
    }

    public void load(ValueInput input) {
        var child = input.childOrEmpty("phantom_rework");
        progress = Math.clamp(child.getDoubleOr("progress", 0), 0, 100);
        active = child.getBooleanOr("active", false);
        warned = child.getBooleanOr("warned", false);
        coveredSeconds = Math.max(0, child.getDoubleOr("cover_seconds", 0));
        try { carrier = UUID.fromString(child.getStringOr("carrier", "")); }
        catch (IllegalArgumentException ignored) { carrier = null; }
    }
}
