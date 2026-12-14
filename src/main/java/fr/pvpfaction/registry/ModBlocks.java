package fr.pvpfaction.registry;

import fr.pvpfaction.PvpFactionMod;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;

import java.util.function.Function;

/**
 * Registers all Endgame Ore Blocks & Storage Blocks (plus their BlockItems):
 * - Platinum : platinum_ore, deepslate_platinum_ore, platinum_block
 * - Titanium : deepslate_titanium_ore, titanium_block
 * - Tungsten : deepslate_tungsten_ore, tungsten_block
 */
public final class ModBlocks {
	// === 1. Platinum Blocks ===
	public static final Block PLATINUM_ORE = registerBlockWithItem(
		"platinum_ore",
		props -> new DropExperienceBlock(UniformInt.of(3, 7), props),
		BlockBehaviour.Properties.of()
			.mapColor(MapColor.STONE)
			.instrument(NoteBlockInstrument.BASEDRUM)
			.requiresCorrectToolForDrops()
			.strength(4.0F, 6.0F)
			.sound(SoundType.STONE),
		false
	);

	public static final Block DEEPSLATE_PLATINUM_ORE = registerBlockWithItem(
		"deepslate_platinum_ore",
		props -> new DropExperienceBlock(UniformInt.of(3, 7), props),
		BlockBehaviour.Properties.of()
			.mapColor(MapColor.DEEPSLATE)
			.instrument(NoteBlockInstrument.BASEDRUM)
			.requiresCorrectToolForDrops()
			.strength(5.5F, 6.0F)
			.sound(SoundType.DEEPSLATE),
		false
	);

	public static final Block PLATINUM_BLOCK = registerBlockWithItem(
		"platinum_block",
		Block::new,
		BlockBehaviour.Properties.of()
			.mapColor(MapColor.QUARTZ)
			.instrument(NoteBlockInstrument.IRON_XYLOPHONE)
			.requiresCorrectToolForDrops()
			.strength(6.0F, 12.0F)
			.sound(SoundType.METAL),
		false
	);

	// === 2. Titanium Blocks ===
	public static final Block DEEPSLATE_TITANIUM_ORE = registerBlockWithItem(
		"deepslate_titanium_ore",
		props -> new DropExperienceBlock(UniformInt.of(4, 9), props),
		BlockBehaviour.Properties.of()
			.mapColor(MapColor.DEEPSLATE)
			.instrument(NoteBlockInstrument.BASEDRUM)
			.requiresCorrectToolForDrops()
			.strength(7.5F, 12.0F)
			.sound(SoundType.DEEPSLATE),
		false
	);

	public static final Block TITANIUM_BLOCK = registerBlockWithItem(
		"titanium_block",
		Block::new,
		BlockBehaviour.Properties.of()
			.mapColor(MapColor.COLOR_LIGHT_BLUE)
			.instrument(NoteBlockInstrument.IRON_XYLOPHONE)
			.requiresCorrectToolForDrops()
			.strength(8.5F, 24.0F)
			.sound(SoundType.NETHERITE_BLOCK),
		false
	);

	// === 3. Tungsten Blocks (Ultimate Tier — blast & fire resistant) ===
	public static final Block DEEPSLATE_TUNGSTEN_ORE = registerBlockWithItem(
		"deepslate_tungsten_ore",
		props -> new DropExperienceBlock(UniformInt.of(6, 12), props),
		BlockBehaviour.Properties.of()
			.mapColor(MapColor.COLOR_BLACK)
			.instrument(NoteBlockInstrument.BASEDRUM)
			.requiresCorrectToolForDrops()
			.strength(12.0F, 600.0F)
			.sound(SoundType.DEEPSLATE),
		true
	);

	public static final Block TUNGSTEN_BLOCK = registerBlockWithItem(
		"tungsten_block",
		Block::new,
		BlockBehaviour.Properties.of()
			.mapColor(MapColor.COLOR_BLACK)
			.instrument(NoteBlockInstrument.IRON_XYLOPHONE)
			.requiresCorrectToolForDrops()
			.strength(15.0F, 1200.0F)
			.sound(SoundType.NETHERITE_BLOCK),
		true
	);

	private ModBlocks() {
	}

	private static Block registerBlockWithItem(
		String name,
		Function<BlockBehaviour.Properties, Block> factory,
		BlockBehaviour.Properties blockProps,
		boolean fireResistantItem
	) {
		Identifier id = Identifier.fromNamespaceAndPath(PvpFactionMod.MOD_ID, name);
		ResourceKey<Block> blockKey = ResourceKey.create(Registries.BLOCK, id);
		Block block = factory.apply(blockProps.setId(blockKey));
		Registry.register(BuiltInRegistries.BLOCK, blockKey, block);

		ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, id);
		Item.Properties itemProps = new Item.Properties().setId(itemKey).useBlockDescriptionPrefix();
		if (fireResistantItem) {
			itemProps = itemProps.fireResistant();
		}
		Registry.register(BuiltInRegistries.ITEM, itemKey, new BlockItem(block, itemProps));
		return block;
	}

	public static void register() {
		// Triggers static initialization in deterministic order
	}
}
