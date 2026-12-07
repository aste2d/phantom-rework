package uk.aste.phantom.mixin;

import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import uk.aste.phantom.PackLogic;

@Mixin(ItemEntity.class)
public abstract class ItemMixin {
    @Unique private int oldCount;
    @Inject(method = "playerTouch", at = @At("HEAD"))
    private void before(Player player, CallbackInfo ci) { oldCount = ((ItemEntity)(Object)this).getItem().getCount(); }
    @Inject(method = "playerTouch", at = @At("TAIL"))
    private void after(Player player, CallbackInfo ci) {
        var item = (ItemEntity)(Object)this;
        if (!item.level().isClientSide() && item.getItem().getCount() < oldCount) PackLogic.stolen(item, player);
    }
}
