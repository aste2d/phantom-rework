package uk.aste.phantom.mixin;

import java.util.UUID;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import uk.aste.phantom.*;

@Mixin(Phantom.class)
public abstract class PhantomMixin implements PhantomAccess {
    @Unique private PhantomState phantomRework$state;
    @Override public PhantomState phantomRework$state() {
        if (phantomRework$state == null) phantomRework$state = new PhantomState();
        return phantomRework$state;
    }
    @Unique private record PackSpawn(UUID id) implements SpawnGroupData {}

    @Inject(method = "canAttack(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/ai/targeting/TargetingConditions;)Z", at = @At("HEAD"), cancellable = true)
    private void fixedDifficulty(net.minecraft.server.level.ServerLevel level, LivingEntity target,
                                 net.minecraft.world.entity.ai.targeting.TargetingConditions conditions, CallbackInfoReturnable<Boolean> cir) {
        if (level.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL && Settings.difficulty(level) > 0)
            cir.setReturnValue(PackLogic.eligible(target) && !((Phantom)(Object)this).isAlliedTo(target));
    }

    @Inject(method = "registerGoals", at = @At("TAIL"))
    private void replaceTargeting(CallbackInfo ci) {
        Phantom phantom = (Phantom)(Object)this;
        phantom.targetSelector.removeAllGoals(goal -> true);
        phantom.targetSelector.addGoal(1, new Goal() {
            @Override public boolean canUse() { return true; }
            @Override public boolean requiresUpdateEveryTick() { return true; }
            @Override public void tick() {
                var state = phantomRework$state();
                if (state.special()) return;
                if (phantom.tickCount % 20 == 0) {
                    phantom.setTarget(state.target(phantom));
                }
            }
        });
    }

    @Inject(method = "updatePhantomSizeInfo", at = @At("TAIL"))
    private void largeAttackDamage(CallbackInfo ci) {
        restoreBaseAttack((Phantom)(Object)this);
    }

    @Unique
    private void restoreBaseAttack(Phantom phantom) {
        if (phantom.getPhantomSize() >= 7 || phantomRework$state().large) {
            double normal = DefaultAttributes.getSupplier(EntityTypes.PHANTOM).getBaseValue(Attributes.ATTACK_DAMAGE);
            phantom.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(normal);
        }
    }

    @Inject(method = "finalizeSpawn", at = @At("RETURN"), cancellable = true)
    private void spawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason,
                       SpawnGroupData data, CallbackInfoReturnable<SpawnGroupData> cir) {
        Phantom phantom = (Phantom)(Object)this;
        var state = phantomRework$state();
        PackSpawn pack = data instanceof PackSpawn group ? group : new PackSpawn(UUID.randomUUID());
        state.pack = pack.id;
        if (reason == EntitySpawnReason.NATURAL) {
            int tier = Settings.difficulty(phantom.level());
            double chance = Settings.largeChance(phantom.level());
            state.large = phantom.getRandom().nextDouble() < chance;
            if (state.large) phantom.setPhantomSize(7);
        }
        cir.setReturnValue(pack);
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void tickBefore(CallbackInfo ci) {
        Phantom phantom = (Phantom)(Object)this;
        if (!phantom.level().isClientSide()) phantomRework$state().tick(phantom);
    }
    @Inject(method = "tick", at = @At("TAIL"))
    private void tickAfter(CallbackInfo ci) {
        Phantom phantom = (Phantom)(Object)this;
        if (!phantom.level().isClientSide()) phantomRework$state().afterMovement(phantom);
    }
    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void save(ValueOutput output, CallbackInfo ci) { phantomRework$state().save(output); }
    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void load(ValueInput input, CallbackInfo ci) {
        phantomRework$state().load(input);
        Phantom phantom = (Phantom)(Object)this;
        if (phantom.getPhantomSize() >= 7) phantomRework$state().large = true;
        restoreBaseAttack(phantom);
    }
}
