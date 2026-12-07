package uk.aste.phantom.mixin;

import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import uk.aste.phantom.Menu;

@Pseudo
@Mixin(targets = "uk.aste.kqc.SettingsMenu", remap = false)
public abstract class KqcSettingsMixin {
    @Inject(method = "projectPage", at = @At("HEAD"), cancellable = true, remap = false)
    private static void project(ServerPlayer player, Identifier id, int page, CallbackInfo ci) {
        if (id.toString().equals("aste:loaded/phantom_rework")) {
            Menu.open(player, 0);
            ci.cancel();
        }
    }
}
