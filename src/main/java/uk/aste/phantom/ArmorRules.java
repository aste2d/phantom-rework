package uk.aste.phantom;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorMaterials;
import net.minecraft.world.item.equipment.ArmorType;

public final class ArmorRules {
    public static float effective(LivingEntity wearer, float original) {
        double ratio = Settings.get("armor_body");
        double reduction = 0;
        for (var slot : new EquipmentSlot[]{EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            var modifiers = wearer.getItemBySlot(slot).getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
            reduction += modifiers.compute(Attributes.ARMOR, 0, slot) * (1 - ratio);
        }
        String item = BuiltInRegistries.ITEM.getKey(wearer.getItemBySlot(EquipmentSlot.HEAD).getItem()).toString();
        ArmorMaterial material = switch (item) {
            case "minecraft:leather_helmet" -> ArmorMaterials.LEATHER;
            case "minecraft:copper_helmet" -> ArmorMaterials.COPPER;
            case "minecraft:chainmail_helmet" -> ArmorMaterials.CHAINMAIL;
            case "minecraft:iron_helmet" -> ArmorMaterials.IRON;
            case "minecraft:golden_helmet" -> ArmorMaterials.GOLD;
            case "minecraft:diamond_helmet" -> ArmorMaterials.DIAMOND;
            case "minecraft:netherite_helmet" -> ArmorMaterials.NETHERITE;
            case "minecraft:turtle_helmet" -> ArmorMaterials.TURTLE_SCUTE;
            default -> null;
        };
        double compensation = 0;
        if (material != null) {
            for (var type : new ArmorType[]{ArmorType.CHESTPLATE, ArmorType.LEGGINGS, ArmorType.BOOTS})
                compensation += material.defense().getOrDefault(type, 0) * (1 - ratio);
        }
        return (float) Math.max(0, original - reduction + compensation * Settings.get("helmet_compensation"));
    }
}
