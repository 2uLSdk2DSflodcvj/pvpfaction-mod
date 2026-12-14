package fr.pvpfaction.logic;

import fr.pvpfaction.registry.ModItems;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.equipment.Equippable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Appends a permanent bilingual crafting signature ("pvpfaction.lore.crafted_by":
 * FR "Crafté par [Pseudo]" / EN "Crafted by [Pseudo]") to the Lore of any crafted weapon or armor piece.
 */
public final class CraftSignatureHelper {
	public static final String TRANSLATION_KEY = "pvpfaction.lore.crafted_by";

	private static final Set<Item> EXPLICIT_WEAPONS_AND_ARMOR = Set.of(
		// Swords
		Items.WOODEN_SWORD, Items.GOLDEN_SWORD, Items.STONE_SWORD, Items.COPPER_SWORD,
		Items.IRON_SWORD, Items.DIAMOND_SWORD, Items.NETHERITE_SWORD,
		// Axes
		Items.WOODEN_AXE, Items.GOLDEN_AXE, Items.STONE_AXE, Items.COPPER_AXE,
		Items.IRON_AXE, Items.DIAMOND_AXE, Items.NETHERITE_AXE,
		// Spears & Ranged / Special Weapons
		Items.WOODEN_SPEAR, Items.GOLDEN_SPEAR, Items.STONE_SPEAR, Items.COPPER_SPEAR,
		Items.IRON_SPEAR, Items.DIAMOND_SPEAR, Items.NETHERITE_SPEAR,
		Items.BOW, Items.CROSSBOW, Items.TRIDENT, Items.MACE,
		// Helmets
		Items.LEATHER_HELMET, Items.CHAINMAIL_HELMET, Items.COPPER_HELMET, Items.IRON_HELMET,
		Items.GOLDEN_HELMET, Items.DIAMOND_HELMET, Items.NETHERITE_HELMET, Items.TURTLE_HELMET,
		// Chestplates
		Items.LEATHER_CHESTPLATE, Items.CHAINMAIL_CHESTPLATE, Items.COPPER_CHESTPLATE, Items.IRON_CHESTPLATE,
		Items.GOLDEN_CHESTPLATE, Items.DIAMOND_CHESTPLATE, Items.NETHERITE_CHESTPLATE,
		// Leggings
		Items.LEATHER_LEGGINGS, Items.CHAINMAIL_LEGGINGS, Items.COPPER_LEGGINGS, Items.IRON_LEGGINGS,
		Items.GOLDEN_LEGGINGS, Items.DIAMOND_LEGGINGS, Items.NETHERITE_LEGGINGS,
		// Boots
		Items.LEATHER_BOOTS, Items.CHAINMAIL_BOOTS, Items.COPPER_BOOTS, Items.IRON_BOOTS,
		Items.GOLDEN_BOOTS, Items.DIAMOND_BOOTS, Items.NETHERITE_BOOTS
	);

	private CraftSignatureHelper() {
	}

	public static boolean isSignableWeaponOrArmor(ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return false;
		}
		Item item = stack.getItem();
		if (EXPLICIT_WEAPONS_AND_ARMOR.contains(item)
			|| ModItems.ALL_SIGNABLE_CUSTOM_GEAR.contains(item)
			|| item instanceof BowItem
			|| item instanceof CrossbowItem
			|| item instanceof TridentItem
			|| item instanceof MaceItem) {
			return true;
		}
		Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
		if (equippable != null && item != Items.CARVED_PUMPKIN && item != Items.ELYTRA) {
			EquipmentSlot slot = equippable.slot();
			if (slot == EquipmentSlot.HEAD || slot == EquipmentSlot.CHEST || slot == EquipmentSlot.LEGS || slot == EquipmentSlot.FEET) {
				if (stack.is(ItemTags.HEAD_ARMOR) || stack.is(ItemTags.CHEST_ARMOR)
					|| stack.is(ItemTags.LEG_ARMOR) || stack.is(ItemTags.FOOT_ARMOR)
					|| stack.is(ItemTags.ARMOR_ENCHANTABLE)) {
					return true;
				}
			}
		}
		return stack.is(ItemTags.SWORDS)
			|| stack.is(ItemTags.AXES)
			|| stack.is(ItemTags.SPEARS)
			|| stack.is(ItemTags.WEAPON_ENCHANTABLE)
			|| stack.is(ItemTags.BOW_ENCHANTABLE)
			|| stack.is(ItemTags.CROSSBOW_ENCHANTABLE)
			|| stack.is(ItemTags.TRIDENT_ENCHANTABLE)
			|| stack.is(ItemTags.MACE_ENCHANTABLE)
			|| stack.is(ItemTags.HEAD_ARMOR)
			|| stack.is(ItemTags.CHEST_ARMOR)
			|| stack.is(ItemTags.LEG_ARMOR)
			|| stack.is(ItemTags.FOOT_ARMOR);
	}

	public static boolean hasCraftSignature(ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return false;
		}
		ItemLore existing = stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY);
		for (Component line : existing.lines()) {
			if (line.getContents() instanceof TranslatableContents tc && TRANSLATION_KEY.equals(tc.getKey())) {
				return true;
			}
			String raw = line.getString();
			if (raw.contains("Crafté par ") || raw.contains("Crafted by ")) {
				return true;
			}
		}
		return false;
	}

	public static boolean signCraftedStack(ItemStack stack, String crafterName) {
		if (!isSignableWeaponOrArmor(stack) || crafterName == null || crafterName.isBlank()) {
			return false;
		}
		if (hasCraftSignature(stack)) {
			return false;
		}
		ItemLore existing = stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY);
		List<Component> updatedLines = new ArrayList<>(existing.lines());
		updatedLines.add(Component.translatable(TRANSLATION_KEY, crafterName));
		stack.set(DataComponents.LORE, new ItemLore(updatedLines));
		return true;
	}
}
