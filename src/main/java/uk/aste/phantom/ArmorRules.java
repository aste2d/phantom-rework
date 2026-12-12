package uk.aste.phantom;

import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;

public final class ArmorRules {
    public static boolean helmet(LivingEntity target) {
        return target.getItemBySlot(EquipmentSlot.HEAD).is(ItemTags.HEAD_ARMOR);
    }
}
