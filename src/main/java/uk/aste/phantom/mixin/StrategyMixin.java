package uk.aste.phantom.mixin;

import net.minecraft.world.entity.monster.Phantom;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import uk.aste.phantom.PhantomState;

@Mixin(targets = "net.minecraft.world.entity.monster.Phantom$PhantomAttackStrategyGoal")
public abstract class StrategyMixin {
    @Shadow @Final private Phantom this$0;
    @Shadow private int nextSweepTick;
    @Unique private boolean previouslyCircling;

    @ModifyArg(method = {"start", "tick"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/monster/Phantom$PhantomAttackStrategyGoal;adjustedTickDelay(I)I"), index = 0)
    private int slowerLarge(int ticks) { return PhantomState.of(this$0).large ? ticks * 2 : ticks; }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void before(CallbackInfo ci) {
        var state = PhantomState.of(this$0);
        previouslyCircling = this$0.attackPhase == Phantom.AttackPhase.CIRCLE;
        if (state.special()) { ci.cancel(); return; }
        if (state.retryAt > this$0.level().getGameTime()) { ci.cancel(); return; }
        if (state.retryAt != 0) { nextSweepTick = 0; state.retryAt = 0; }
    }
    @Inject(method = "tick", at = @At("TAIL"))
    private void after(CallbackInfo ci) {
        if (previouslyCircling && this$0.attackPhase == Phantom.AttackPhase.SWOOP) PhantomState.of(this$0).choose(this$0);
    }
}
