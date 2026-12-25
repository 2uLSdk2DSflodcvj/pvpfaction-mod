package fr.pvpfaction.registry;

import fr.pvpfaction.PvpFactionMod;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorType;

import java.util.List;
import java.util.Set;
import java.util.function.Function;

/**
 * Registers all 36 Endgame Mineral Items, Tools, Weapons, and Armors:
 * - Platinum  (Platine   : Sword 8.5,  Axe 7.5, 2400 dur, 20 armor / 14 toughness)
 * - Titanium  (Titane    : Sword 9.5,  Axe 8.5, 3200 dur, 22 armor / 18 toughness)
 * - Tungsten  (Tungstène : Sword 10.5, Axe 9.5, 4500 dur, 24 armor / 24 toughness / +10% KB resist/pc)
 */
public final class ModItems {
	// =========================================================================
	// A. PLATINUM (Platine > Netherite)
	// =========================================================================
	public static final Item RAW_PLATINUM = registerSimple("raw_platinum", false, Rarity.UNCOMMON);
	public static final Item PLATINUM_INGOT = registerSimple("platinum_ingot", false, Rarity.UNCOMMON);
	public static final Item PLATINUM_NUGGET = registerSimple("platinum_nugget", false, Rarity.COMMON);

	// 1.0 (base) + 4.5 (PLATINUM_TOOL bonus) + 3.0 = 8.5 sword damage | + 2.0 = 7.5 axe damage
	public static final Item PLATINUM_SWORD = registerSword("platinum_sword", ModEquipmentMaterials.PLATINUM_TOOL, 3.0F, false, Rarity.UNCOMMON);
	public static final Item PLATINUM_AXE = registerAxe("platinum_axe", ModEquipmentMaterials.PLATINUM_TOOL, 2.0F, false, Rarity.UNCOMMON);
	public static final Item PLATINUM_PICKAXE = registerPickaxe("platinum_pickaxe", ModEquipmentMaterials.PLATINUM_TOOL, 1.0F, false, Rarity.UNCOMMON);
	public static final Item PLATINUM_SHOVEL = registerShovel("platinum_shovel", ModEquipmentMaterials.PLATINUM_TOOL, 0.5F, false, Rarity.UNCOMMON);
	public static final Item PLATINUM_HOE = registerHoe("platinum_hoe", ModEquipmentMaterials.PLATINUM_TOOL, -4.5F, false, Rarity.UNCOMMON);

	public static final Item PLATINUM_HELMET = registerArmor("platinum_helmet", ModEquipmentMaterials.PLATINUM_ARMOR, ArmorType.HELMET, false, Rarity.UNCOMMON);
	public static final Item PLATINUM_CHESTPLATE = registerArmor("platinum_chestplate", ModEquipmentMaterials.PLATINUM_ARMOR, ArmorType.CHESTPLATE, false, Rarity.UNCOMMON);
	public static final Item PLATINUM_LEGGINGS = registerArmor("platinum_leggings", ModEquipmentMaterials.PLATINUM_ARMOR, ArmorType.LEGGINGS, false, Rarity.UNCOMMON);
	public static final Item PLATINUM_BOOTS = registerArmor("platinum_boots", ModEquipmentMaterials.PLATINUM_ARMOR, ArmorType.BOOTS, false, Rarity.UNCOMMON);

	// =========================================================================
	// B. TITANIUM (Titane > Platine)
	// =========================================================================
	public static final Item RAW_TITANIUM = registerSimple("raw_titanium", false, Rarity.RARE);
	public static final Item TITANIUM_INGOT = registerSimple("titanium_ingot", false, Rarity.RARE);
	public static final Item TITANIUM_NUGGET = registerSimple("titanium_nugget", false, Rarity.UNCOMMON);

	// 1.0 (base) + 5.5 (TITANIUM_TOOL bonus) + 3.0 = 9.5 sword damage | + 2.0 = 8.5 axe damage
	public static final Item TITANIUM_SWORD = registerSword("titanium_sword", ModEquipmentMaterials.TITANIUM_TOOL, 3.0F, false, Rarity.RARE);
	public static final Item TITANIUM_AXE = registerAxe("titanium_axe", ModEquipmentMaterials.TITANIUM_TOOL, 2.0F, false, Rarity.RARE);
	public static final Item TITANIUM_PICKAXE = registerPickaxe("titanium_pickaxe", ModEquipmentMaterials.TITANIUM_TOOL, 1.0F, false, Rarity.RARE);
	public static final Item TITANIUM_SHOVEL = registerShovel("titanium_shovel", ModEquipmentMaterials.TITANIUM_TOOL, 0.5F, false, Rarity.RARE);
	public static final Item TITANIUM_HOE = registerHoe("titanium_hoe", ModEquipmentMaterials.TITANIUM_TOOL, -5.5F, false, Rarity.RARE);

	public static final Item TITANIUM_HELMET = registerArmor("titanium_helmet", ModEquipmentMaterials.TITANIUM_ARMOR, ArmorType.HELMET, false, Rarity.RARE);
	public static final Item TITANIUM_CHESTPLATE = registerArmor("titanium_chestplate", ModEquipmentMaterials.TITANIUM_ARMOR, ArmorType.CHESTPLATE, false, Rarity.RARE);
	public static final Item TITANIUM_LEGGINGS = registerArmor("titanium_leggings", ModEquipmentMaterials.TITANIUM_ARMOR, ArmorType.LEGGINGS, false, Rarity.RARE);
	public static final Item TITANIUM_BOOTS = registerArmor("titanium_boots", ModEquipmentMaterials.TITANIUM_ARMOR, ArmorType.BOOTS, false, Rarity.RARE);

	// =========================================================================
	// C. TUNGSTEN (Tungstène > Titane — Ultimate Endgame Tier, Fire Resistant)
	// =========================================================================
	public static final Item RAW_TUNGSTEN = registerSimple("raw_tungsten", true, Rarity.EPIC);
	public static final Item TUNGSTEN_INGOT = registerSimple("tungsten_ingot", true, Rarity.EPIC);
	public static final Item TUNGSTEN_NUGGET = registerSimple("tungsten_nugget", true, Rarity.RARE);

	// 1.0 (base) + 6.5 (TUNGSTEN_TOOL bonus) + 3.0 = 10.5 sword damage | + 2.0 = 9.5 axe damage
	public static final Item TUNGSTEN_SWORD = registerSword("tungsten_sword", ModEquipmentMaterials.TUNGSTEN_TOOL, 3.0F, true, Rarity.EPIC);
	public static final Item TUNGSTEN_AXE = registerAxe("tungsten_axe", ModEquipmentMaterials.TUNGSTEN_TOOL, 2.0F, true, Rarity.EPIC);
	public static final Item TUNGSTEN_PICKAXE = registerItem("tungsten_pickaxe", p -> p
		.pickaxe(ModEquipmentMaterials.TUNGSTEN_TOOL, 1.0F, -2.8F)
		.rarity(Rarity.EPIC)
		.fireResistant()
		.component(DataComponents.LORE, new ItemLore(List.of(
			Component.translatable("pvpfaction.lore.tungsten_pickaxe_3x3")
		)))
	);
	public static final Item TUNGSTEN_SHOVEL = registerShovel("tungsten_shovel", ModEquipmentMaterials.TUNGSTEN_TOOL, 0.5F, true, Rarity.EPIC);
	public static final Item TUNGSTEN_HOE = registerHoe("tungsten_hoe", ModEquipmentMaterials.TUNGSTEN_TOOL, -6.5F, true, Rarity.EPIC);

	public static final Item TUNGSTEN_HELMET = registerArmor("tungsten_helmet", ModEquipmentMaterials.TUNGSTEN_ARMOR, ArmorType.HELMET, true, Rarity.EPIC);
	public static final Item TUNGSTEN_CHESTPLATE = registerArmor("tungsten_chestplate", ModEquipmentMaterials.TUNGSTEN_ARMOR, ArmorType.CHESTPLATE, true, Rarity.EPIC);
	public static final Item TUNGSTEN_LEGGINGS = registerArmor("tungsten_leggings", ModEquipmentMaterials.TUNGSTEN_ARMOR, ArmorType.LEGGINGS, true, Rarity.EPIC);
	public static final Item TUNGSTEN_BOOTS = registerArmor("tungsten_boots", ModEquipmentMaterials.TUNGSTEN_ARMOR, ArmorType.BOOTS, true, Rarity.EPIC);

	public static final Set<Item> CUSTOM_SWORDS = Set.of(PLATINUM_SWORD, TITANIUM_SWORD, TUNGSTEN_SWORD);
	public static final Set<Item> CUSTOM_AXES = Set.of(PLATINUM_AXE, TITANIUM_AXE, TUNGSTEN_AXE);
	public static final Set<Item> ALL_SIGNABLE_CUSTOM_GEAR = Set.of(
		PLATINUM_SWORD, PLATINUM_AXE, PLATINUM_HELMET, PLATINUM_CHESTPLATE, PLATINUM_LEGGINGS, PLATINUM_BOOTS,
		TITANIUM_SWORD, TITANIUM_AXE, TITANIUM_HELMET, TITANIUM_CHESTPLATE, TITANIUM_LEGGINGS, TITANIUM_BOOTS,
		TUNGSTEN_SWORD, TUNGSTEN_AXE, TUNGSTEN_HELMET, TUNGSTEN_CHESTPLATE, TUNGSTEN_LEGGINGS, TUNGSTEN_BOOTS
	);

	private ModItems() {
	}

	private static Item registerItem(String name, Function<Item.Properties, Item.Properties> configurator) {
		Identifier id = Identifier.fromNamespaceAndPath(PvpFactionMod.MOD_ID, name);
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id);
		Item.Properties props = configurator.apply(new Item.Properties().setId(key));
		return Registry.register(BuiltInRegistries.ITEM, key, new Item(props));
	}

	private static Item registerSimple(String name, boolean fireResistant, Rarity rarity) {
		return registerItem(name, p -> {
			p = p.rarity(rarity);
			return fireResistant ? p.fireResistant() : p;
		});
	}

	private static Item registerSword(String name, ToolMaterial mat, float extraDamage, boolean fireResistant, Rarity rarity) {
		return registerItem(name, p -> {
			p = p.sword(mat, extraDamage, -2.4F).rarity(rarity);
			return fireResistant ? p.fireResistant() : p;
		});
	}

	private static Item registerAxe(String name, ToolMaterial mat, float extraDamage, boolean fireResistant, Rarity rarity) {
		return registerItem(name, p -> {
			p = p.axe(mat, extraDamage, -3.0F).rarity(rarity);
			return fireResistant ? p.fireResistant() : p;
		});
	}

	private static Item registerPickaxe(String name, ToolMaterial mat, float extraDamage, boolean fireResistant, Rarity rarity) {
		return registerItem(name, p -> {
			p = p.pickaxe(mat, extraDamage, -2.8F).rarity(rarity);
			return fireResistant ? p.fireResistant() : p;
		});
	}

	private static Item registerShovel(String name, ToolMaterial mat, float extraDamage, boolean fireResistant, Rarity rarity) {
		return registerItem(name, p -> {
			p = p.shovel(mat, extraDamage, -3.0F).rarity(rarity);
			return fireResistant ? p.fireResistant() : p;
		});
	}

	private static Item registerHoe(String name, ToolMaterial mat, float extraDamage, boolean fireResistant, Rarity rarity) {
		return registerItem(name, p -> {
			p = p.hoe(mat, extraDamage, 0.0F).rarity(rarity);
			return fireResistant ? p.fireResistant() : p;
		});
	}

	private static Item registerArmor(String name, ArmorMaterial mat, ArmorType type, boolean fireResistant, Rarity rarity) {
		return registerItem(name, p -> {
			p = p.humanoidArmor(mat, type).rarity(rarity);
			return fireResistant ? p.fireResistant() : p;
		});
	}

	public static void register() {
		// Populate Creative Mode Tabs cleanly
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.NATURAL_BLOCKS).register(output -> {
			output.accept(ModBlocks.PLATINUM_ORE);
			output.accept(ModBlocks.DEEPSLATE_PLATINUM_ORE);
			output.accept(ModBlocks.DEEPSLATE_TITANIUM_ORE);
			output.accept(ModBlocks.DEEPSLATE_TUNGSTEN_ORE);
		});

		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.BUILDING_BLOCKS).register(output -> {
			output.accept(ModBlocks.PLATINUM_BLOCK);
			output.accept(ModBlocks.TITANIUM_BLOCK);
			output.accept(ModBlocks.TUNGSTEN_BLOCK);
		});

		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS).register(output -> {
			for (Item item : List.of(
				RAW_PLATINUM, PLATINUM_NUGGET, PLATINUM_INGOT,
				RAW_TITANIUM, TITANIUM_NUGGET, TITANIUM_INGOT,
				RAW_TUNGSTEN, TUNGSTEN_NUGGET, TUNGSTEN_INGOT
			)) {
				output.accept(item);
			}
		});

		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(output -> {
			for (Item item : List.of(
				PLATINUM_SHOVEL, PLATINUM_PICKAXE, PLATINUM_AXE, PLATINUM_HOE,
				TITANIUM_SHOVEL, TITANIUM_PICKAXE, TITANIUM_AXE, TITANIUM_HOE,
				TUNGSTEN_SHOVEL, TUNGSTEN_PICKAXE, TUNGSTEN_AXE, TUNGSTEN_HOE
			)) {
				output.accept(item);
			}
		});

		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.COMBAT).register(output -> {
			for (Item item : List.of(
				PLATINUM_SWORD, PLATINUM_AXE, PLATINUM_HELMET, PLATINUM_CHESTPLATE, PLATINUM_LEGGINGS, PLATINUM_BOOTS,
				TITANIUM_SWORD, TITANIUM_AXE, TITANIUM_HELMET, TITANIUM_CHESTPLATE, TITANIUM_LEGGINGS, TITANIUM_BOOTS,
				TUNGSTEN_SWORD, TUNGSTEN_AXE, TUNGSTEN_HELMET, TUNGSTEN_CHESTPLATE, TUNGSTEN_LEGGINGS, TUNGSTEN_BOOTS
			)) {
				output.accept(item);
			}
		});
	}
}
