package uk.aste.phantom.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import uk.aste.phantom.*;

@Mixin(ServerPlayer.class)
public abstract class PlayerMixin implements PlayerAccess {
    @Unique private final ThrowMeter phantomRework$meter = new ThrowMeter();
    @Override public ThrowMeter phantomRework$meter() { return phantomRework$meter; }
    @org.spongepowered.asm.mixin.injection.Redirect(method = "die", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;resetStat(Lnet/minecraft/stats/Stat;)V"))
    private void deathRest(ServerPlayer player, net.minecraft.stats.Stat<?> stat) {
        if (stat == net.minecraft.stats.Stats.CUSTOM.get(net.minecraft.stats.Stats.TIME_SINCE_REST)) {
            Settings.sync(player.level());
            int policy = (int)Settings.get("death_rest_policy");
            if (policy == 2) return;
            if (policy == 1) {
                player.getStats().setValue(player, stat, player.getStats().getValue(stat) / 2);
                return;
            }
        }
        player.resetStat(stat);
    }
    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void save(ValueOutput output, CallbackInfo ci) { phantomRework$meter.save(output); }
    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void load(ValueInput input, CallbackInfo ci) { phantomRework$meter.load(input); }
}
