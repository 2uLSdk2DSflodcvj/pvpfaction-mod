package fr.pvpfaction.logic;

import fr.pvpfaction.registry.ModItems;
import net.fabricmc.fabric.api.item.v1.DefaultItemComponentEvents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;

import java.util.Map;

public final class Weapon18ComponentModifier {
	// Total 1.8 melee damage (including player's 1.0 base ATTACK_DAMAGE):
	// Axes are strictly 1 point lower than the Sword of the same material!
	private static final Map<Item, Double> TARGET_TOTAL_DAMAGES = Map.ofEntries(
		// Axes (Wood/Gold = 3, Stone/Copper = 4, Iron = 5, Diamond = 6, Netherite = 7, Platinum = 7.5, Titanium = 8.5, Tungsten = 9.5)
		Map.entry(Items.WOODEN_AXE, 3.0D),
		Map.entry(Items.GOLDEN_AXE, 3.0D),
		Map.entry(Items.STONE_AXE, 4.0D),
		Map.entry(Items.COPPER_AXE, 4.0D),
		Map.entry(Items.IRON_AXE, 5.0D),
		Map.entry(Items.DIAMOND_AXE, 6.0D),
		Map.entry(Items.NETHERITE_AXE, 7.0D),
		Map.entry(ModItems.PLATINUM_AXE, 7.5D),
		Map.entry(ModItems.TITANIUM_AXE, 8.5D),
		Map.entry(ModItems.TUNGSTEN_AXE, 9.5D),

		// Swords (1 point higher than the corresponding axe: 4, 5, 6, 7, 8, 8.5, 9.5, 10.5)
		Map.entry(Items.WOODEN_SWORD, 4.0D),
		Map.entry(Items.GOLDEN_SWORD, 4.0D),
		Map.entry(Items.STONE_SWORD, 5.0D),
		Map.entry(Items.COPPER_SWORD, 5.0D),
		Map.entry(Items.IRON_SWORD, 6.0D),
		Map.entry(Items.DIAMOND_SWORD, 7.0D),
		Map.entry(Items.NETHERITE_SWORD, 8.0D),
		Map.entry(ModItems.PLATINUM_SWORD, 8.5D),
		Map.entry(ModItems.TITANIUM_SWORD, 9.5D),
		Map.entry(ModItems.TUNGSTEN_SWORD, 10.5D)
	);

	private Weapon18ComponentModifier() {
	}

	public static void register() {
		DefaultItemComponentEvents.MODIFY.register(context -> {
			context.modify(TARGET_TOTAL_DAMAGES.keySet(), (builder, item) -> {
				Double targetTotal = TARGET_TOTAL_DAMAGES.get(item);
				if (targetTotal == null) {
					return;
				}
				// Unarmed player base ATTACK_DAMAGE is 1.0, so weapon ADD_VALUE bonus is (targetTotal - 1.0)
				double weaponBonus = targetTotal - 1.0D;
				ItemAttributeModifiers.Builder modBuilder = ItemAttributeModifiers.builder();
				modBuilder.add(
					Attributes.ATTACK_DAMAGE,
					new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, weaponBonus, AttributeModifier.Operation.ADD_VALUE),
					EquipmentSlotGroup.MAINHAND
				);
				// Fast 1.8 attack speed modifier so tooltip & attributes reflect zero recovery delay
				modBuilder.add(
					Attributes.ATTACK_SPEED,
					new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, 16.0D, AttributeModifier.Operation.ADD_VALUE),
					EquipmentSlotGroup.MAINHAND
				);
				builder.set(DataComponents.ATTRIBUTE_MODIFIERS, modBuilder.build());
			});
		});
	}
}
