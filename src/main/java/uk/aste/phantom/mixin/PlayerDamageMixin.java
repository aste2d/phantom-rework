package uk.aste.phantom.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import uk.aste.phantom.Settings;

@Mixin(Player.class)
public abstract class PlayerDamageMixin {
    @Redirect(method = "hurtServer", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;getDifficulty()Lnet/minecraft/world/Difficulty;"))
    private Difficulty phantomDifficulty(ServerLevel queried, ServerLevel level, DamageSource source, float amount) {
        return source.getDirectEntity() instanceof Phantom ? Difficulty.byId(Settings.difficulty(level)) : queried.getDifficulty();
    }
}
