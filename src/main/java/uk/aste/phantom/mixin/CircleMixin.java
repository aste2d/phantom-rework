package uk.aste.phantom.mixin;

import net.minecraft.world.entity.monster.Phantom;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import uk.aste.phantom.PhantomState;

@Mixin(targets = "net.minecraft.world.entity.monster.Phantom$PhantomCircleAroundAnchorGoal")
public abstract class CircleMixin {
    @Shadow @Final private Phantom this$0;
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void guard(CallbackInfo ci) { if (PhantomState.of(this$0).special()) ci.cancel(); }
}
