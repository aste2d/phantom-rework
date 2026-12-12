package uk.aste.phantom.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.Optional;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import uk.aste.phantom.*;

@Mixin(LivingEntity.class)
public abstract class LivingMixin {
    @WrapMethod(method = "hurtServer")
    private boolean damage(ServerLevel level, DamageSource source, float amount, Operation<Boolean> original) {
        LivingEntity victim = (LivingEntity)(Object)this;
        if (victim instanceof Phantom carrier && source.getDirectEntity() instanceof net.minecraft.world.entity.Mob captive
                && captive.getVehicle() == carrier
                && (source.is(DamageTypes.MOB_ATTACK) || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO))) {
            var state = PhantomState.of(carrier);
            if (state.action == PhantomState.Action.THROW || state.action == PhantomState.Action.TRANSPORT) return false;
        }
        float before = victim.getHealth() + victim.getAbsorptionAmount();
        boolean result = original.call(level, source, amount);
        if (result && source.getDirectEntity() instanceof Phantom && victim instanceof ServerPlayer player
                && Settings.difficulty(level) > 0) ThrowMeter.of(player).attacked();
        if (victim.getHealth() + victim.getAbsorptionAmount() < before && source.getEntity() instanceof LivingEntity attacker
                && !source.is(net.minecraft.tags.DamageTypeTags.IS_FIRE)) PackLogic.attacked(victim, attacker);
        return result;
    }

    @Inject(method = "applyItemBlocking", at = @At("RETURN"))
    private void blocked(ServerLevel level, DamageSource source, float amount, CallbackInfoReturnable<Optional<Float>> cir) {
        if (cir.getReturnValue().orElse(0.0F) > 0 && source.getDirectEntity() instanceof Phantom
                && (Object)this instanceof ServerPlayer player && Settings.difficulty(level) > 0) ThrowMeter.of(player).attacked();
    }

    @Redirect(method = "getDamageAfterArmorAbsorb", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/damagesource/CombatRules;getDamageAfterAbsorb(Lnet/minecraft/world/entity/LivingEntity;FLnet/minecraft/world/damagesource/DamageSource;FF)F"))
    private float armor(LivingEntity wearer, float amount, DamageSource source, float armor, float toughness) {
        if (source.getDirectEntity() instanceof Phantom) armor = ArmorRules.effective(wearer, armor);
        return CombatRules.getDamageAfterAbsorb(wearer, amount, source, armor, toughness);
    }

    @Inject(method = "onItemPickup", at = @At("HEAD"))
    private void pickup(net.minecraft.world.entity.item.ItemEntity item, CallbackInfo ci) {
        if (!item.level().isClientSide()) PackLogic.stolen(item, (LivingEntity)(Object)this);
    }

    @Inject(method = "die", at = @At("HEAD"))
    private void death(DamageSource source, CallbackInfo ci) {
        if ((Object)this instanceof Phantom phantom && !phantom.level().isClientSide()) PhantomState.of(phantom).finish(phantom);
        if ((Object)this instanceof ServerPlayer player) ThrowMeter.of(player).clear();
    }

    @Inject(method = "dropCustomDeathLoot", at = @At("TAIL"))
    private void batDrop(ServerLevel level, DamageSource source, boolean playerKill, CallbackInfo ci) {
        if ((Object)this instanceof Bat bat && Settings.enabled("bat_membrane")) bat.spawnAtLocation(level, Items.PHANTOM_MEMBRANE);
    }

    @Inject(method = "stopRiding", at = @At("HEAD"), cancellable = true)
    private void hold(CallbackInfo ci) {
        LivingEntity entity = (LivingEntity)(Object)this;
        if (!entity.level().isClientSide() && entity.getVehicle() instanceof Phantom phantom && phantom.isAlive()) {
            var state = PhantomState.of(phantom);
            if (state.special() && !state.releasing && entity.isAlive()) ci.cancel();
        }
    }
}
