package fr.pvpfaction.registry;

import fr.pvpfaction.PvpFactionMod;
import fr.pvpfaction.logic.TungstenPickaxe3x3Helper;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorMaterials;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.level.block.Block;

/**
 * Endgame ToolMaterials, ArmorMaterials, Repair/Mining Tags, and EquipmentAsset keys for:
 * 1. Platinum  (Platine   > Netherite : 2400 dur, 20 armor, 3.5 toughness/pc, Sword 8.5 / Axe 7.5)
 * 2. Titanium  (Titane    > Platine   : 3200 dur, 22 armor, 4.5 toughness/pc, Sword 9.5 / Axe 8.5)
 * 3. Tungsten  (Tungstène > Titane    : 4500 dur, 24 armor, 6.0 toughness/pc, +10% KB resist/pc, Sword 10.5 / Axe 9.5)
 */
public final class ModEquipmentMaterials {
	private ModEquipmentMaterials() {
	}

	// === Block Mining Restriction Tags ===
	public static final TagKey<Block> INCORRECT_FOR_PLATINUM_TOOL = TagKey.create(
		Registries.BLOCK,
		Identifier.fromNamespaceAndPath(PvpFactionMod.MOD_ID, "incorrect_for_platinum_tool")
	);
	public static final TagKey<Block> INCORRECT_FOR_TITANIUM_TOOL = TagKey.create(
		Registries.BLOCK,
		Identifier.fromNamespaceAndPath(PvpFactionMod.MOD_ID, "incorrect_for_titanium_tool")
	);
	public static final TagKey<Block> INCORRECT_FOR_TUNGSTEN_TOOL = TagKey.create(
		Registries.BLOCK,
		Identifier.fromNamespaceAndPath(PvpFactionMod.MOD_ID, "incorrect_for_tungsten_tool")
	);

	// === Repair Item Tags ===
	public static final TagKey<Item> PLATINUM_REPAIR_ITEMS = TagKey.create(
		Registries.ITEM,
		Identifier.fromNamespaceAndPath(PvpFactionMod.MOD_ID, "platinum_tool_materials")
	);
	public static final TagKey<Item> TITANIUM_REPAIR_ITEMS = TagKey.create(
		Registries.ITEM,
		Identifier.fromNamespaceAndPath(PvpFactionMod.MOD_ID, "titanium_tool_materials")
	);
	public static final TagKey<Item> TUNGSTEN_REPAIR_ITEMS = TagKey.create(
		Registries.ITEM,
		Identifier.fromNamespaceAndPath(PvpFactionMod.MOD_ID, "tungsten_tool_materials")
	);

	// === 3D Equipment Asset Keys (assets/pvpfaction/equipment/{platinum,titanium,tungsten}.json) ===
	public static final ResourceKey<EquipmentAsset> PLATINUM_EQUIPMENT_ASSET = ResourceKey.create(
		EquipmentAssets.ROOT_ID,
		Identifier.fromNamespaceAndPath(PvpFactionMod.MOD_ID, "platinum")
	);
	public static final ResourceKey<EquipmentAsset> TITANIUM_EQUIPMENT_ASSET = ResourceKey.create(
		EquipmentAssets.ROOT_ID,
		Identifier.fromNamespaceAndPath(PvpFactionMod.MOD_ID, "titanium")
	);
	public static final ResourceKey<EquipmentAsset> TUNGSTEN_EQUIPMENT_ASSET = ResourceKey.create(
		EquipmentAssets.ROOT_ID,
		Identifier.fromNamespaceAndPath(PvpFactionMod.MOD_ID, "tungsten")
	);

	// === Tool Materials ===
	// Note: Unarmed player base damage = 1.0.
	// With sword(material, 3.0F, -2.4F): total = 1.0 + attackDamageBonus + 3.0
	//   - Platinum:  1.0 + 4.5 + 3.0 = 8.5  (Axe = 7.5)
	//   - Titanium:  1.0 + 5.5 + 3.0 = 9.5  (Axe = 8.5)
	//   - Tungsten:  1.0 + 6.5 + 3.0 = 10.5 (Axe = 9.5)
	public static final ToolMaterial PLATINUM_TOOL = new ToolMaterial(
		INCORRECT_FOR_PLATINUM_TOOL,
		2400,
		TungstenPickaxe3x3Helper.PLATINUM_MINING_SPEED, // 16.0F: Much faster than Netherite (9.0F) & Gold (12.0F), mines Titanium
		4.5F,
		18,
		PLATINUM_REPAIR_ITEMS
	);

	public static final ToolMaterial TITANIUM_TOOL = new ToolMaterial(
		INCORRECT_FOR_TITANIUM_TOOL,
		3200,
		TungstenPickaxe3x3Helper.TITANIUM_MINING_SPEED, // 24.0F: ~2.7x faster than Netherite, mines Tungsten
		5.5F,
		20,
		TITANIUM_REPAIR_ITEMS
	);

	public static final ToolMaterial TUNGSTEN_TOOL = new ToolMaterial(
		INCORRECT_FOR_TUNGSTEN_TOOL,
		4500,
		TungstenPickaxe3x3Helper.TUNGSTEN_MINING_SPEED, // 35.0F: ~4x faster than Netherite + 3x3 mining on Tungsten Pickaxe
		6.5F,
		24,
		TUNGSTEN_REPAIR_ITEMS
	);

	// === Armor Materials ===
	// ArmorMaterials.makeDefense(boots, leggings, chestplate, helmet, body):
	//   - Platinum : 3 + 6 + 8 + 3 = 20 armor | 3.5F toughness/pc (14 total) | factor 48 (~1.3x Netherite's 37)
	//   - Titanium : 4 + 6 + 8 + 4 = 22 armor | 4.5F toughness/pc (18 total) | factor 64
	//   - Tungsten : 4 + 7 + 9 + 4 = 24 armor | 6.0F toughness/pc (24 total) | 0.10F (+10%) KB resist/pc | factor 90
	public static final ArmorMaterial PLATINUM_ARMOR = new ArmorMaterial(
		48,
		ArmorMaterials.makeDefense(3, 6, 8, 3, 11),
		18,
		SoundEvents.ARMOR_EQUIP_NETHERITE,
		3.5F,
		0.0F,
		PLATINUM_REPAIR_ITEMS,
		PLATINUM_EQUIPMENT_ASSET
	);

	public static final ArmorMaterial TITANIUM_ARMOR = new ArmorMaterial(
		64,
		ArmorMaterials.makeDefense(4, 6, 8, 4, 12),
		20,
		SoundEvents.ARMOR_EQUIP_NETHERITE,
		4.5F,
		0.0F,
		TITANIUM_REPAIR_ITEMS,
		TITANIUM_EQUIPMENT_ASSET
	);

	public static final ArmorMaterial TUNGSTEN_ARMOR = new ArmorMaterial(
		90,
		ArmorMaterials.makeDefense(4, 7, 9, 4, 14),
		24,
		SoundEvents.ARMOR_EQUIP_NETHERITE,
		6.0F,
		0.10F,
		TUNGSTEN_REPAIR_ITEMS,
		TUNGSTEN_EQUIPMENT_ASSET
	);
}
