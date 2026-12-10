package fr.pvpfaction.registry;

import fr.pvpfaction.PvpFactionMod;
import fr.pvpfaction.entity.ContrebandierEntity;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;

public final class ModEntities {
	public static final Identifier CONTREBANDIER_ID = Identifier.fromNamespaceAndPath(PvpFactionMod.MOD_ID, "contrebandier");
	public static final ResourceKey<EntityType<?>> CONTREBANDIER_KEY = ResourceKey.create(Registries.ENTITY_TYPE, CONTREBANDIER_ID);

	public static EntityType<ContrebandierEntity> CONTREBANDIER;

	private ModEntities() {
	}

	public static synchronized void register() {
		if (CONTREBANDIER != null) {
			return;
		}
		CONTREBANDIER = Registry.register(
			BuiltInRegistries.ENTITY_TYPE,
			CONTREBANDIER_KEY,
			EntityType.Builder.<ContrebandierEntity>of(ContrebandierEntity::new, MobCategory.MISC)
				.sized(0.6F, 1.95F)
				.eyeHeight(1.62F)
				.clientTrackingRange(10)
				.build(CONTREBANDIER_KEY)
		);

		FabricDefaultAttributeRegistry.register(
			CONTREBANDIER,
			Mob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, 20.0D)
				.add(Attributes.MOVEMENT_SPEED, 0.5D)
				.add(Attributes.FOLLOW_RANGE, 48.0D)
		);
	}
}
