package uk.aste.phantom;

import java.util.Comparator;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;

public final class PackLogic {
    public static final double RANGE = 64;

    public static net.minecraft.world.phys.AABB searchBox(Phantom phantom, double range) {
        // Vanilla uses a 16 / 64 / 16 expansion plus a 64-block targeting distance.
        return phantom.getBoundingBox().inflate(range / 4, range, range / 4);
    }

    public static boolean eligible(LivingEntity target) {
        return target.isAlive() && !target.isSpectator()
                && !(target instanceof Player player && player.isCreative());
    }

    public static boolean prey(LivingEntity entity) {
        var id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        String key = "hunt_" + id.getPath();
        boolean selected = id.getNamespace().equals("minecraft") && Settings.OPTIONS.containsKey(key)
                ? Settings.enabled(key) : Settings.customTarget(id.toString());
        return selected && eligible(entity) && !protectedPrey(entity);
    }

    public static boolean protectedPrey(LivingEntity entity) {
        // Evaluate the shelter/headwear portion of zombie sun protection even at night.
        return !entity.getItemBySlot(EquipmentSlot.HEAD).isEmpty()
                || !entity.level().canSeeSky(net.minecraft.core.BlockPos.containing(entity.getX(), entity.getEyeY(), entity.getZ()));
    }

    public static void anger(Phantom source, LivingEntity aggressor) {
        if (!eligible(aggressor) || aggressor instanceof Phantom || Settings.difficulty(source.level()) <= 0) return;
        var state = PhantomState.of(source);
        long now = source.level().getGameTime();
        state.enemies.put(aggressor.getUUID(), now);
        for (Phantom other : source.level().getEntitiesOfClass(Phantom.class, source.getBoundingBox().inflate(32))) {
            var sibling = PhantomState.of(other);
            if (state.pack.equals(sibling.pack) && source.distanceToSqr(other) <= 32 * 32)
                sibling.enemies.put(aggressor.getUUID(), now);
        }
    }

    public static boolean hasThreat(ServerPlayer player) {
        return player.level().getEntitiesOfClass(Phantom.class, player.getBoundingBox().inflate(RANGE),
                phantom -> phantom.isAlive() && phantom.distanceToSqr(player) <= RANGE * RANGE
                        && PhantomState.of(phantom).enemies.containsKey(player.getUUID())).size() > 0;
    }

    public static Phantom nearestLargeEnemy(ServerPlayer player) {
        return player.level().getEntitiesOfClass(Phantom.class, player.getBoundingBox().inflate(RANGE),
                phantom -> phantom.isAlive() && PhantomState.of(phantom).large
                        && PhantomState.of(phantom).enemies.containsKey(player.getUUID()))
                .stream().min(Comparator.comparingDouble(player::distanceToSqr)).orElse(null);
    }

    public static void attacked(LivingEntity victim, LivingEntity attacker) {
        if (!(victim.level() instanceof ServerLevel)) return;
        if (victim instanceof Phantom phantom) anger(phantom, attacker);
        for (Phantom hunter : victim.level().getEntitiesOfClass(Phantom.class, victim.getBoundingBox().inflate(RANGE))) {
            if (hunter.getTarget() == victim || victim.getUUID().equals(PhantomState.of(hunter).quarry)) anger(hunter, attacker);
        }
        if (victim instanceof Phantom && attacker instanceof ServerPlayer player) ThrowMeter.of(player).hit(player);
    }

    public static void stolen(ItemEntity item, LivingEntity thief) {
        for (Phantom phantom : item.level().getEntitiesOfClass(Phantom.class, item.getBoundingBox().inflate(32))) {
            var state = PhantomState.of(phantom);
            if (item.getUUID().equals(state.food) && state.eatingTicks > 0) anger(phantom, thief);
        }
    }

    public static boolean canTransport(LivingEntity candidate, LivingEntity enemy, Phantom phantom) {
        if (!(candidate instanceof Mob mob) || !canGrab(candidate) || candidate == enemy || candidate instanceof Phantom) return false;
        if (candidate instanceof TamableAnimal tame && tame.isInSittingPose()) return false;
        if (candidate.distanceToSqr(enemy) <= Math.pow(Settings.get("transport_min_distance"), 2)) return false;
        if (!(phantom.level() instanceof ServerLevel level)) return false;
        // Ask the mob's own vanilla targeting predicates, including tame state and variant restrictions.
        if (mob.getTarget() == enemy && mob.canAttack(enemy)) return true;
        for (var wrapped : mob.targetSelector.getAvailableGoals()) {
            if (wrapped.getGoal() instanceof net.minecraft.world.entity.ai.goal.target.NonTameRandomTargetGoal<?>
                    && mob instanceof TamableAnimal tame && tame.isTame()) continue;
            if (wrapped.getGoal() instanceof NearestAttackableTargetGoal<?> goal
                    && goal.targetType.isInstance(enemy) && goal.targetConditions.copy().range(-1).ignoreLineOfSight().test(level, mob, enemy)) return true;
        }
        return false;
    }

    public static boolean canGrab(LivingEntity target) {
        if (!eligible(target) || target.isPassenger() || target.isVehicle() || target.isFallFlying()) return false;
        String id = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).getPath();
        return !java.util.Set.of("phantom", "bat", "bee", "parrot", "allay", "vex", "ghast", "happy_ghast",
                "blaze", "breeze", "wither", "ender_dragon").contains(id);
    }

    public static ItemEntity food(Phantom phantom) {
        return phantom.level().getEntitiesOfClass(ItemEntity.class, phantom.getBoundingBox().inflate(RANGE),
                item -> item.isAlive() && item.getItem().is(Items.ROTTEN_FLESH))
                .stream().min(Comparator.comparingDouble(phantom::distanceToSqr)).orElse(null);
    }
}
