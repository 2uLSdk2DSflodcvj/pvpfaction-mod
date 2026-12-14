package fr.pvpfaction.registry;

import fr.pvpfaction.PvpFactionMod;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

/**
 * Registers biome-exclusive natural ore generation for the 3 endgame minerals:
 * - Platinum  (ore_platinum) : jagged_peaks, frozen_peaks, snowy_slopes, grove (Y = -58 to 16, 1-4 blocks, 2 veins/chunk)
 * - Titanium  (ore_titanium) : badlands, eroded_badlands, wooded_badlands, desert (Y = -64 to -16, Deepslate, 1-3 blocks, 1 vein/chunk)
 * - Tungsten  (ore_tungsten) : deep_dark, dripstone_caves (Y = -64 to -32, Deepslate, 1-2 blocks, 1/2 chance per chunk)
 */
public final class ModWorldgen {
	public static final ResourceKey<PlacedFeature> ORE_PLATINUM_PLACED = ResourceKey.create(
		Registries.PLACED_FEATURE,
		Identifier.fromNamespaceAndPath(PvpFactionMod.MOD_ID, "ore_platinum")
	);

	public static final ResourceKey<PlacedFeature> ORE_TITANIUM_PLACED = ResourceKey.create(
		Registries.PLACED_FEATURE,
		Identifier.fromNamespaceAndPath(PvpFactionMod.MOD_ID, "ore_titanium")
	);

	public static final ResourceKey<PlacedFeature> ORE_TUNGSTEN_PLACED = ResourceKey.create(
		Registries.PLACED_FEATURE,
		Identifier.fromNamespaceAndPath(PvpFactionMod.MOD_ID, "ore_tungsten")
	);

	private ModWorldgen() {
	}

	public static void register() {
		// 1. Platinum: Cold & Snowy High Mountain Biomes
		BiomeModifications.addFeature(
			BiomeSelectors.includeByKey(
				Biomes.JAGGED_PEAKS,
				Biomes.FROZEN_PEAKS,
				Biomes.SNOWY_SLOPES,
				Biomes.GROVE
			),
			GenerationStep.Decoration.UNDERGROUND_ORES,
			ORE_PLATINUM_PLACED
		);

		// 2. Titanium: Arid & Desert Biomes
		BiomeModifications.addFeature(
			BiomeSelectors.includeByKey(
				Biomes.BADLANDS,
				Biomes.ERODED_BADLANDS,
				Biomes.WOODED_BADLANDS,
				Biomes.DESERT
			),
			GenerationStep.Decoration.UNDERGROUND_ORES,
			ORE_TITANIUM_PLACED
		);

		// 3. Tungsten: Deep & Dangerous Underground Biomes
		BiomeModifications.addFeature(
			BiomeSelectors.includeByKey(
				Biomes.DEEP_DARK,
				Biomes.DRIPSTONE_CAVES
			),
			GenerationStep.Decoration.UNDERGROUND_ORES,
			ORE_TUNGSTEN_PLACED
		);
	}
}
