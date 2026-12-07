package uk.aste.phantom.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.level.levelgen.PhantomSpawner;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import uk.aste.phantom.LargeHealth;

@Mixin(PhantomSpawner.class)
public abstract class SpawnHealthMixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/monster/Phantom;finalizeSpawn(Lnet/minecraft/world/level/ServerLevelAccessor;Lnet/minecraft/world/DifficultyInstance;Lnet/minecraft/world/entity/EntitySpawnReason;Lnet/minecraft/world/entity/SpawnGroupData;)Lnet/minecraft/world/entity/SpawnGroupData;"))
    private SpawnGroupData health(Phantom phantom, ServerLevelAccessor level, DifficultyInstance difficulty,
                                 EntitySpawnReason reason, SpawnGroupData group, Operation<SpawnGroupData> original,
                                 @Local ServerPlayer player) {
        SpawnGroupData result = original.call(phantom, level, difficulty, reason, group);
        LargeHealth.initialize(phantom, player);
        return result;
    }
}
