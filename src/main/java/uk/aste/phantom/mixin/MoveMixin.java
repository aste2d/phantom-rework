package uk.aste.phantom.mixin;

import net.minecraft.world.entity.monster.Phantom;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import uk.aste.phantom.PhantomState;

@Mixin(targets = "net.minecraft.world.entity.monster.Phantom$PhantomMoveControl")
public abstract class MoveMixin {
    @Shadow @Final private Phantom this$0;
    @Inject(method = "tick", at = @At("TAIL"))
    private void carry(CallbackInfo ci) { PhantomState.of(this$0).adjustMovement(this$0); }
}
