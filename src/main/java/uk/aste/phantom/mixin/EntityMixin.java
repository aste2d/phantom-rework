package uk.aste.phantom.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Phantom;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import uk.aste.phantom.PhantomState;

@Mixin(Entity.class)
public abstract class EntityMixin {
    @Inject(method = "stopRiding", at = @At("HEAD"), cancellable = true)
    private void hold(CallbackInfo ci) {
        Entity entity = (Entity)(Object)this;
        if (!entity.level().isClientSide() && entity.getVehicle() instanceof Phantom phantom && phantom.isAlive()) {
            var state = PhantomState.of(phantom);
            if (state.special() && !state.releasing && entity.isAlive()) ci.cancel();
        }
    }
}
