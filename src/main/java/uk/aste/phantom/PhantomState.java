package uk.aste.phantom;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class PhantomState {
    public enum Action { NONE, THROW, TRANSPORT, FEED }
    public UUID pack = UUID.randomUUID();
    public final Map<UUID, Long> enemies = new HashMap<>();
    public boolean large;
    public boolean healthInitialized;
    public UUID quarry;
    public UUID food;
    public int eatingTicks;
    public Action action = Action.NONE;
    public UUID subject;
    public UUID opponent;
    public int warningTicks;
    public long retryAt;
    public boolean releasing;
    private boolean collisionLatched;
    private boolean anchorChecked;
    private Vec3 beforeMotion = Vec3.ZERO;
    private final FlightRoute route = new FlightRoute();
    private Vec3 landing;
    private boolean unsafeLanding;
    private long nextLanding;
    private double throwHeight;
    private long debugUntil;

    public static PhantomState of(Phantom phantom) { return ((PhantomAccess) phantom).phantomRework$state(); }
    public static void roar(Phantom phantom) { phantom.playSound(SoundEvents.PHANTOM_SWOOP, 3f, .65f); }

    public boolean special() { return action != Action.NONE; }
    public boolean isThrowing(ServerPlayer player) {
        return action == Action.THROW && player.getUUID().equals(subject);
    }

    public void tick(Phantom phantom) {
        if (!(phantom.level() instanceof ServerLevel level)) return;
        Settings.sync(level);
        LargeHealth.initialize(phantom, null);
        beforeMotion = phantom.getDeltaMovement();
        long now = level.getGameTime();
        if (debugUntil != 0 && now >= debugUntil) { finish(phantom); return; }
        if (Settings.difficulty(level) <= 0 && debugUntil == 0) {
            enemies.clear();
            phantom.setTarget(null);
            if (action == Action.THROW || action == Action.TRANSPORT) finish(phantom);
        }
        if (phantom.tickCount % 20 == 0) updateEnemies(phantom, level, now);
        if (!phantom.isAlive()) { finish(phantom); return; }
        repairAnchor(phantom);
        if (action != Action.NONE) {
            runAction(phantom, level);
            return;
        }
        if (phantom.getTarget() == null && phantom.tickCount % 40 == 0) {
            ItemEntity meal = PackLogic.food(phantom);
            if (meal != null) { action = Action.FEED; food = meal.getUUID(); eatingTicks = 0; }
        }
    }

    private void updateEnemies(Phantom phantom, ServerLevel level, long now) {
        enemies.entrySet().removeIf(entry -> {
            var entity = level.getEntity(entry.getKey());
            if (entity instanceof LivingEntity living && !PackLogic.eligible(living)) return true;
            if (entity != null && phantom.distanceToSqr(entity) <= PackLogic.RANGE * PackLogic.RANGE) {
                entry.setValue(now);
                return false;
            }
            return now - entry.getValue() > 200;
        });
        for (Phantom sibling : level.getEntitiesOfClass(Phantom.class, phantom.getBoundingBox().inflate(32))) {
            var other = of(sibling);
            if (!pack.equals(other.pack) || phantom.distanceToSqr(sibling) > 32 * 32) continue;
            other.enemies.forEach((id, lastSeen) -> {
                if (now - lastSeen <= 200) enemies.merge(id, lastSeen, Math::max);
            });
        }
    }

    public LivingEntity target(Phantom phantom) {
        if (!(phantom.level() instanceof ServerLevel level) || Settings.difficulty(level) <= 0) return null;
        LivingEntity enemy = level.getEntitiesOfClass(LivingEntity.class, phantom.getBoundingBox().inflate(PackLogic.RANGE),
                target -> PackLogic.eligible(target) && enemies.containsKey(target.getUUID())
                        && phantom.distanceToSqr(target) <= PackLogic.RANGE * PackLogic.RANGE)
                .stream().min(Comparator.comparingDouble(phantom::distanceToSqr)).orElse(null);
        if (enemy != null) { quarry = null; return enemy; }
        LivingEntity prey = level.getEntitiesOfClass(LivingEntity.class, PackLogic.searchBox(phantom, PackLogic.RANGE), PackLogic::prey)
                .stream().filter(target -> phantom.distanceToSqr(target) <= PackLogic.RANGE * PackLogic.RANGE).filter(phantom::hasLineOfSight).min(Comparator.comparingDouble(phantom::distanceToSqr)).orElse(null);
        quarry = prey == null ? null : prey.getUUID();
        return prey;
    }

    public void choose(Phantom phantom) {
        if (!large || special()) return;
        LivingEntity enemy = phantom.getTarget();
        if (enemy == null) return;
        // Roll once at attack selection, before weighting the fallback moves.
        if (enemy instanceof ServerPlayer player && PackLogic.canGrab(player)
                && ThrowMeter.of(player).tryThrow(phantom.getRandom())) {
            begin(phantom, Action.THROW, player, player);
            return;
        }
        double carry = Settings.get(enemy instanceof ServerPlayer ? "player_transport_weight" : "transport_weight");
        double swoop = Settings.get(enemy instanceof ServerPlayer ? "player_swoop_weight" : "swoop_weight");
        double throwing = enemy instanceof ServerPlayer ? 0 : Settings.get("throw_weight");
        double total = carry + swoop + throwing;
        if (total <= 0) { unavailable(phantom); return; }
        double choice = phantom.getRandom().nextDouble() * total;
        if (choice < carry) {
            LivingEntity candidate = phantom.level().getEntitiesOfClass(LivingEntity.class,
                    PackLogic.searchBox(phantom, Settings.get("transport_range")),
                    target -> PackLogic.canTransport(target, enemy, phantom))
                    .stream().min(Comparator.comparingDouble(phantom::distanceToSqr)).orElse(null);
            if (candidate == null) unavailable(phantom);
            else begin(phantom, Action.TRANSPORT, candidate, enemy);
        } else if (choice >= carry + swoop) {
            if (!PackLogic.canGrab(enemy)) unavailable(phantom);
            else begin(phantom, Action.THROW, enemy, enemy);
        }
    }

    private void unavailable(Phantom phantom) {
        phantom.attackPhase = Phantom.AttackPhase.CIRCLE;
        retryAt = phantom.level().getGameTime() + 30;
    }

    public boolean debugThrowing(ServerPlayer player) {
        return debugUntil != 0 && isThrowing(player);
    }

    void debugThrow(Phantom phantom, LivingEntity target, int height) {
        begin(phantom, Action.THROW, target, target);
        debugUntil = phantom.level().getGameTime() + 20 * 90;
        throwHeight = height;
        if (target instanceof ServerPlayer player) {
            var meter = ThrowMeter.of(player);
            meter.active = true;
            meter.progress = Math.min(100, height * 100.0 / ThrowHeight.forTarget(player));
        }
    }

    private void begin(Phantom phantom, Action selected, LivingEntity target, LivingEntity enemy) {
        action = selected;
        subject = target.getUUID();
        opponent = enemy.getUUID();
        warningTicks = selected == Action.THROW ? 30 : 0;
        throwHeight = 0;
        landing = null;
        nextLanding = 0;
        collisionLatched = false;
        phantom.attackPhase = Phantom.AttackPhase.CIRCLE;
        if (selected == Action.THROW) {
            roar(phantom);
            if (target instanceof ServerPlayer player) {
                var meter = ThrowMeter.of(player);
                meter.carrier = phantom.getUUID();
                // Snapshot the adjusted height before the windup. It is saved with the action.
                throwHeight = ThrowHeight.forTarget(player) * (meter.progress / 100.0);
                meter.warned = true;
            }
        }
    }

    private void runAction(Phantom phantom, ServerLevel level) {
        if (action == Action.FEED) {
            if (!enemies.isEmpty()) { action = Action.NONE; food = null; return; }
            var entity = level.getEntity(food);
            if (!(entity instanceof ItemEntity item) || !item.isAlive() || !item.getItem().is(net.minecraft.world.item.Items.ROTTEN_FLESH)) {
                action = Action.NONE; food = null; eatingTicks = 0; return;
            }
            navigate(phantom, item.position().add(0, .6, 0));
            if (phantom.distanceToSqr(item) <= 4) {
                phantom.setDeltaMovement(phantom.getDeltaMovement().scale(.5));
                if (++eatingTicks >= 100) {
                    var stack = item.getItem().copy();
                    stack.shrink(1);
                    item.setItem(stack);
                    if (stack.isEmpty()) item.discard();
                    eatingTicks = 0;
                    phantom.playSound(SoundEvents.GENERIC_EAT.value(), .5f, .7f);
                }
            } else eatingTicks = 0;
            return;
        }
        var entity = level.getEntity(subject);
        if (!(entity instanceof LivingEntity target) || !PackLogic.eligible(target)) { finish(phantom); return; }
        if (action == Action.THROW && target instanceof ServerPlayer player && (player.isSleeping()
                || !phantom.getUUID().equals(ThrowMeter.of(player).carrier)
                || (debugUntil == 0 && ThrowMeter.of(player).progress < ThrowMeter.WARNING))) {
            finish(phantom);
            return;
        }
        if (warningTicks > 0) {
            warningTicks--;
            phantom.setDeltaMovement(phantom.getDeltaMovement().scale(.8));
            phantom.moveTargetPoint = phantom.position();
            return;
        }
        if (target.getVehicle() != phantom) {
            if (!PackLogic.canGrab(target)) { finish(phantom); return; }
            navigate(phantom, target.getEyePosition());
            if (phantom.getBoundingBox().inflate(.5).intersects(target.getBoundingBox()) && phantom.hasLineOfSight(target)) {
                if (action == Action.THROW && shieldBlocks(phantom, target)) {
                    if (target instanceof ServerPlayer player) ThrowMeter.of(player).blocked(Math.max(1, Settings.difficulty(level)));
                    resetAction(phantom);
                    return;
                }
                if (!target.startRiding(phantom, true, true)) { finish(phantom); return; }
                if (action == Action.THROW && target instanceof ServerPlayer player) ThrowMeter.of(player).carrier = phantom.getUUID();
                if (action == Action.THROW && target instanceof Mob mob) {
                    mob.setLastHurtByMob(phantom);
                    mob.setTarget(phantom);
                }
                landing = null;
            }
            return;
        }
        target.resetFallDistance();
        if (action == Action.THROW) {
            if (throwHeight == 0) throwHeight = ThrowHeight.forTarget(target);
            double required = throwHeight;
            var floor = level.clip(new ClipContext(target.position(), target.position().add(0, -required - 3, 0),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, target));
            double height = target.getY() - floor.getLocation().y;
            if (height > required && floor.getType() == HitResult.Type.BLOCK) { finish(phantom); return; }
            if (landing == null || level.getGameTime() >= nextLanding) {
                nextLanding = level.getGameTime() + 40;
                double angle = phantom.getRandom().nextDouble() * Math.PI * 2;
                double radius = phantom.horizontalCollision || phantom.verticalCollision ? 12 : 3;
                landing = phantom.position().add(Math.cos(angle) * radius, required + 3, Math.sin(angle) * radius);
            }
            navigate(phantom, landing);
        } else {
            var opponentEntity = level.getEntity(opponent);
            if (!(opponentEntity instanceof LivingEntity enemy) || !PackLogic.eligible(enemy)) { finish(phantom); return; }
            if (landing == null || level.getGameTime() >= nextLanding) {
                nextLanding = level.getGameTime() + 20;
                landing = findLanding(phantom, target, enemy);
            }
            navigate(phantom, landing);
            boolean close = target.position().multiply(1, 0, 1).distanceToSqr(enemy.position().multiply(1, 0, 1)) <= 4;
            if (close && (unsafeLanding || target.getY() - landing.y <= 3)) {
                if (target instanceof Mob mob) mob.setTarget(enemy);
                finish(phantom);
            }
        }
    }

    private Vec3 findLanding(Phantom phantom, LivingEntity passenger, LivingEntity enemy) {
        var level = phantom.level();
        unsafeLanding = false;
        for (BlockPos pos : BlockPos.betweenClosed(enemy.blockPosition().offset(-2, -2, -2), enemy.blockPosition().offset(2, 2, 2))) {
            Vec3 feet = Vec3.atBottomCenterOf(pos);
            if (feet.multiply(1, 0, 1).distanceToSqr(enemy.position().multiply(1, 0, 1)) > 4) continue;
            var below = level.getBlockState(pos.below());
            if (!below.isFaceSturdy(level, pos.below(), net.minecraft.core.Direction.UP)
                    || below.is(Blocks.MAGMA_BLOCK) || below.is(Blocks.CAMPFIRE) || below.is(Blocks.SOUL_CAMPFIRE)) continue;
            if (!level.getFluidState(pos).isEmpty() || level.getBlockState(pos).is(Blocks.FIRE) || level.getBlockState(pos).is(Blocks.SOUL_FIRE)) continue;
            if (level.noCollision(passenger, passenger.getBoundingBox().move(feet.subtract(passenger.position())))) return feet;
        }
        unsafeLanding = true;
        return enemy.position();
    }

    private boolean shieldBlocks(Phantom phantom, LivingEntity target) {
        if (!Settings.enabled("shield_blocks") || !target.isBlocking()) return false;
        Vec3 toward = phantom.position().subtract(target.position()).multiply(1, 0, 1).normalize();
        return target.getViewVector(1).multiply(1, 0, 1).normalize().dot(toward) > 0;
    }

    private void navigate(Phantom phantom, Vec3 goal) {
        Vec3 destination = route.waypoint(phantom, goal);
        phantom.moveTargetPoint = destination;
    }

    public void afterMovement(Phantom phantom) {
        if (!special() || !(phantom.level() instanceof ServerLevel level)) return;
        boolean passengerBlocked = phantom.getPassengers().stream()
                .anyMatch(passenger -> !level.noCollision(passenger, passenger.getBoundingBox().deflate(.01)));
        boolean collided = phantom.horizontalCollision || phantom.verticalCollision || passengerBlocked;
        if ((action == Action.THROW || action == Action.TRANSPORT) && !phantom.getPassengers().isEmpty()
                && collided && !collisionLatched && beforeMotion.lengthSqr() > .3 * .3) {
            var passenger = phantom.getPassengers().getFirst();
            float damage = (float) phantom.getAttributeValue(Attributes.ATTACK_DAMAGE);
            passenger.hurtServer(level, phantom.damageSources().mobAttack(phantom), damage);
            phantom.hurtServer(level, phantom.damageSources().mobAttack(phantom), damage);
        }
        boolean stillTouching = !level.noCollision(phantom, phantom.getBoundingBox().inflate(.03))
                || phantom.getPassengers().stream().anyMatch(passenger -> !level.noCollision(passenger, passenger.getBoundingBox().inflate(.03)));
        collisionLatched = collided || collisionLatched && stillTouching;
    }

    public void adjustMovement(Phantom phantom) {
        if (!special() || warningTicks > 0) return;
        if (phantom.isVehicle()) {
            Vec3 direction = phantom.moveTargetPoint.subtract(phantom.position());
            Vec3 velocity = phantom.getDeltaMovement();
            double vertical = Math.clamp(direction.y, -.35, .35);
            phantom.setDeltaMovement(velocity.x, vertical, velocity.z);
        } else if (phantom.moveTargetPoint.subtract(phantom.position()).horizontalDistanceSqr() < .1) {
            phantom.setDeltaMovement(phantom.getDeltaMovement().x,
                    Math.clamp(phantom.moveTargetPoint.y - phantom.getY(), -.35, .35), phantom.getDeltaMovement().z);
        }
    }

    /** Native summon initialization can happen before position assignment. With no
     * hostile player target, vanilla never corrects that origin/low anchor. */
    private void repairAnchor(Phantom phantom) {
        if (anchorChecked) return;
        anchorChecked = true;
        var anchor = phantom.anchorPoint;
        int surface = phantom.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                phantom.blockPosition().getX(), phantom.blockPosition().getZ());
        if (anchor == null || anchor.distSqr(phantom.blockPosition()) > 64 * 64 || anchor.getY() < surface + 4) {
            phantom.anchorPoint = new BlockPos(phantom.getBlockX(), Math.min(phantom.level().getMaxY() - 8,
                    Math.max(phantom.getBlockY() + 12, surface + 16)), phantom.getBlockZ());
            phantom.moveTargetPoint = Vec3.atCenterOf(phantom.anchorPoint);
        }
    }

    public void finish(Phantom phantom) {
        releasing = true;
        var riders = List.copyOf(phantom.getPassengers());
        for (var passenger : riders) {
            Vec3 position = passenger.position();
            passenger.stopRiding();
            passenger.setPos(position);
            passenger.resetFallDistance();
            if (action == Action.THROW && passenger instanceof ServerPlayer player) ThrowMeter.of(player).clear();
        }
        if (action == Action.THROW && phantom.level() instanceof ServerLevel level && subject != null
                && level.getEntity(subject) instanceof ServerPlayer player
                && phantom.getUUID().equals(ThrowMeter.of(player).carrier)) ThrowMeter.of(player).clear();
        releasing = false;
        resetAction(phantom);
    }

    private void resetAction(Phantom phantom) {
        action = Action.NONE;
        debugUntil = 0;
        subject = null;
        opponent = null;
        food = null;
        eatingTicks = 0;
        landing = null;
        phantom.attackPhase = Phantom.AttackPhase.CIRCLE;
        // A completed move resumes the native attack interval. Only unavailable selections retry early.
        retryAt = 0;
    }

    public void save(ValueOutput output) {
        var child = output.child("phantom_rework");
        child.putString("pack", pack.toString());
        child.putBoolean("large", large);
        child.putBoolean("health_initialized", healthInitialized);
        child.putString("action", action.name());
        if (subject != null) child.putString("subject", subject.toString());
        if (opponent != null) child.putString("opponent", opponent.toString());
        child.putInt("warning", warningTicks);
        child.putDouble("throw_height", throwHeight);
        if (debugUntil != 0) child.putLong("debug_until", debugUntil);
        var list = child.childrenList("enemies");
        enemies.forEach((id, time) -> {
            var entry = list.addChild();
            entry.putString("id", id.toString());
            entry.putLong("seen", time);
        });
    }

    public void load(ValueInput input) {
        var child = input.childOrEmpty("phantom_rework");
        try { pack = UUID.fromString(child.getStringOr("pack", pack.toString())); }
        catch (IllegalArgumentException ignored) { pack = UUID.randomUUID(); }
        large = child.getBooleanOr("large", false);
        healthInitialized = child.getBooleanOr("health_initialized", false);
        try {
            action = Action.valueOf(child.getStringOr("action", "NONE"));
            subject = UUID.fromString(child.getStringOr("subject", ""));
            opponent = UUID.fromString(child.getStringOr("opponent", ""));
            debugUntil = action == Action.THROW ? child.getLongOr("debug_until", 0) : 0;
            warningTicks = child.getIntOr("warning", 0);
            throwHeight = Math.max(0, child.getDoubleOr("throw_height", 0));
        } catch (IllegalArgumentException ignored) { action = Action.NONE; }
        for (var entry : child.childrenListOrEmpty("enemies")) {
            try { enemies.put(UUID.fromString(entry.getStringOr("id", "")), entry.getLongOr("seen", 0)); }
            catch (IllegalArgumentException ignored) { }
        }
    }
}
