package uk.aste.phantom;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Phantom;

public final class LargeHealth {
    public static double forDays(int days) { return 36 + Math.max(0, days) / 2d; }
    public static void initialize(Phantom phantom, ServerPlayer spawningPlayer) {
        var state = PhantomState.of(phantom);
        if (!state.large || state.healthInitialized) return;
        int days = spawningPlayer == null ? 0 : spawningPlayer.getStats().getValue(Stats.CUSTOM.get(Stats.TIME_SINCE_REST)) / 24000;
        float fraction = phantom.getHealth() / phantom.getMaxHealth();
        phantom.getAttribute(Attributes.MAX_HEALTH).setBaseValue(forDays(days));
        phantom.setHealth(phantom.getMaxHealth() * fraction);
        state.healthInitialized = true;
    }
}
