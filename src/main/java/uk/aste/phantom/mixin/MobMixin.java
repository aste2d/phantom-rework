package uk.aste.phantom.mixin;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Phantom;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import uk.aste.phantom.*;

@Mixin(Mob.class)
public abstract class MobMixin {
    @Redirect(method = "checkDespawn", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/EntityType;isAllowedInPeaceful()Z"))
    private boolean allowPeaceful(EntityType<?> type) {
        return (Object)this instanceof Phantom && Settings.difficulty(((Mob)(Object)this).level()) >= 0 || type.isAllowedInPeaceful();
    }
}
