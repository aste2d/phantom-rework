package uk.aste.phantom;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.damagesource.CombatRules;

/** Side-effect-free fall-damage estimate; never simulates hurt or consumes armor. */
public final class ThrowHeight {
    public static double forTarget(LivingEntity target) {
        double base = Settings.get("throw_height");
        if (Settings.difficulty(target.level()) != 3 || !(target.level() instanceof ServerLevel level)) return base;
        var source = target.damageSources().fall();
        if (target.is(EntityTypeTags.FALL_DAMAGE_IMMUNE) || target.isInvulnerableTo(level, source)
                || target.hasEffect(MobEffects.SLOW_FALLING) || target.hasEffect(MobEffects.LEVITATION)) return base;
        double multiplier = target.getAttributeValue(Attributes.FALL_DAMAGE_MULTIPLIER);
        double safeDistance = target.getAttributeValue(Attributes.SAFE_FALL_DISTANCE);
        double reduction = CombatRules.getDamageAfterMagicAbsorb(1f,
                EnchantmentHelper.getDamageProtection(level, target, source));
        var resistance = target.getEffect(MobEffects.RESISTANCE);
        if (resistance != null) reduction *= Math.max(0, 1 - .2 * (resistance.getAmplifier() + 1));
        if (multiplier <= 0 || reduction <= 0) return base;
        // Preserve the baseline fraction of maximum health for a normal 20-HP,
        // unprotected target. Native rounding can leave a difference of one point.
        double baselineDamage = Math.max(0, Math.floor(base - 3 + 1e-6));
        double expectedDamage = baselineDamage * Math.max(1, target.getMaxHealth() / 20d);
        double rawDamage = Math.ceil(expectedDamage / reduction - 1e-6);
        double height = safeDistance + rawDamage / multiplier;
        return Double.isFinite(height) ? Math.max(base, height) : base;
    }
}
