package uk.aste.phantom.mixin;

import net.minecraft.world.entity.monster.Phantom;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import uk.aste.phantom.PhantomState;

@Mixin(targets = "net.minecraft.world.entity.monster.Phantom$PhantomSweepAttackGoal")
public abstract class SweepMixin {
    @Shadow @Final private Phantom this$0;
    @Inject(method = "canUse", at = @At("HEAD"), cancellable = true)
    private void guard(CallbackInfoReturnable<Boolean> cir) {
        if (PhantomState.of(this$0).special()) cir.setReturnValue(false);
    }
}
