package fr.pvpfaction.registry;

import fr.pvpfaction.PvpFactionMod;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

public final class ModEffects {
	public static Holder<MobEffect> SPATIAL_PERCEPTION;

	private ModEffects() {
	}

	public static synchronized void register() {
		if (SPATIAL_PERCEPTION != null) {
			return;
		}
		SPATIAL_PERCEPTION = Registry.registerForHolder(
			BuiltInRegistries.MOB_EFFECT,
			Identifier.fromNamespaceAndPath(PvpFactionMod.MOD_ID, "spatial_perception"),
			new SpatialPerceptionEffect()
		);
	}

	private static final class SpatialPerceptionEffect extends MobEffect {
		private SpatialPerceptionEffect() {
			super(MobEffectCategory.BENEFICIAL, 0xAA00FF);
		}
	}
}
