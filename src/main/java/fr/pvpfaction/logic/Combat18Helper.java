package fr.pvpfaction.logic;

import fr.pvpfaction.registry.ModItems;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.EggItem;
import net.minecraft.world.item.EnderpearlItem;
import net.minecraft.world.item.ExperienceBottleItem;
import net.minecraft.world.item.FireworkRocketItem;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.FlintAndSteelItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.SnowballItem;
import net.minecraft.world.item.ThrowablePotionItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.WindChargeItem;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class Combat18Helper {
	// Tracks 1.8 Block-Hit window (player right-clicked with a sword recently)
	private static final Map<UUID, Long> SWORD_BLOCK_UNTIL_MS = new ConcurrentHashMap<>();

	// Captures sprint state of attacker at start of Player.attack so single 1.8 knockback knows if sprint bonus applies
	private static final Map<UUID, Boolean> ATTACKER_SPRINT_CAPTURE = new ConcurrentHashMap<>();

	private Combat18Helper() {
	}

	public static void setCapturedSprintAttack(UUID attackerUuid, boolean sprinting) {
		ATTACKER_SPRINT_CAPTURE.put(attackerUuid, sprinting);
	}

	public static boolean consumeCapturedSprintAttack(UUID attackerUuid) {
		Boolean val = ATTACKER_SPRINT_CAPTURE.remove(attackerUuid);
		return val != null && val;
	}

	public static void clearCapturedSprintAttack(UUID attackerUuid) {
		ATTACKER_SPRINT_CAPTURE.remove(attackerUuid);
	}

	public static boolean isSword(ItemStack stack) {
		return !stack.isEmpty() && (ModItems.CUSTOM_SWORDS.contains(stack.getItem()) || stack.is(ItemTags.SWORDS));
	}

	/**
	 * Vérifie si la main secondaire contient un bouclier ou un objet utilisable qui doit conserver la priorité au clic droit.
	 */
	public static boolean isOffhandBlockingOrUsable(ItemStack offhand, LivingEntity user) {
		if (offhand == null || offhand.isEmpty()) {
			return false;
		}
		Item item = offhand.getItem();
		if (item instanceof ShieldItem
			|| offhand.has(DataComponents.BLOCKS_ATTACKS)
			|| offhand.has(DataComponents.CONSUMABLE)
			|| offhand.has(DataComponents.KINETIC_WEAPON)) {
			return true;
		}
		if (item instanceof ProjectileWeaponItem
			|| item instanceof TridentItem
			|| item instanceof FishingRodItem
			|| item instanceof EnderpearlItem
			|| item instanceof SnowballItem
			|| item instanceof EggItem
			|| item instanceof ThrowablePotionItem
			|| item instanceof ExperienceBottleItem
			|| item instanceof WindChargeItem
			|| item instanceof FireworkRocketItem
			|| item instanceof BucketItem
			|| item instanceof FlintAndSteelItem
			|| item instanceof BlockItem) {
			return true;
		}
		return !isSword(offhand) && item.getUseDuration(offhand, user) > 0;
	}

	public static boolean canStartSwordBlocking(Player player, InteractionHand hand) {
		if (hand != InteractionHand.MAIN_HAND) {
			return false;
		}
		ItemStack main = player.getMainHandItem();
		if (!isSword(main)) {
			return false;
		}
		return !isOffhandBlockingOrUsable(player.getOffhandItem(), player);
	}

	/**
	 * Indique si le joueur est activement en posture de parade à l'épée (maintien du clic droit ou fenêtre Block-Hit).
	 */
	public static boolean isActivelySwordBlocking(Player player) {
		if (player.isUsingItem()
			&& player.getUsedItemHand() == InteractionHand.MAIN_HAND
			&& isSword(player.getUseItem())) {
			return true;
		}
		return isSword(player.getMainHandItem()) && isSwordBlocking(player.getUUID());
	}

	/**
	 * Indique si la source de dégâts est réduite de 50 % par la parade à l'épée 1.8
	 * (attaques de mêlée, flèches/projectiles et explosions).
	 */
	public static boolean shouldSwordBlockReduceDamage(DamageSource source) {
		if (source == null || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return false;
		}
		return source.getEntity() != null
			|| source.getDirectEntity() != null
			|| source.is(DamageTypeTags.IS_PROJECTILE)
			|| source.is(DamageTypeTags.IS_EXPLOSION);
	}

	public static void activateSwordBlockHit(Player player, long durationMs) {
		SWORD_BLOCK_UNTIL_MS.put(player.getUUID(), System.currentTimeMillis() + durationMs);
		// Classic 1.8 Block-Hit also resets sprint momentum slightly so re-sprinting applies full W-Tap/Block-Hit KB!
		if (player.isSprinting()) {
			player.setSprinting(false);
		}
	}

	public static boolean isSwordBlocking(UUID playerUuid) {
		Long until = SWORD_BLOCK_UNTIL_MS.get(playerUuid);
		if (until == null) {
			return false;
		}
		if (System.currentTimeMillis() > until) {
			SWORD_BLOCK_UNTIL_MS.remove(playerUuid);
			return false;
		}
		return true;
	}

	public static void clearPlayer(UUID playerUuid) {
		SWORD_BLOCK_UNTIL_MS.remove(playerUuid);
	}

	/**
	 * Retourne les dégâts de base 1.8 (toujours Hache = Épée - 1) :
	 * - Haches : Bois/Or = 3, Pierre/Cuivre = 4, Fer = 5, Diamant = 6, Netherite = 7
	 * - Épées  : Bois/Or = 4, Pierre/Cuivre = 5, Fer = 6, Diamant = 7, Netherite = 8
	 */
	public static float get18BaseMeleeDamage(ItemStack weapon) {
		if (weapon.isEmpty()) {
			return 1.0F;
		}
		Item item = weapon.getItem();
		// Swords (1.8: Wood/Gold = 4, Stone/Copper = 5, Iron = 6, Diamond = 7, Netherite = 8)
		if (item == Items.WOODEN_SWORD || item == Items.GOLDEN_SWORD) return 4.0F;
		if (item == Items.STONE_SWORD || item == Items.COPPER_SWORD) return 5.0F;
		if (item == Items.IRON_SWORD) return 6.0F;
		if (item == Items.DIAMOND_SWORD) return 7.0F;
		if (item == Items.NETHERITE_SWORD) return 8.0F;
		if (item == ModItems.PLATINUM_SWORD) return 8.5F;
		if (item == ModItems.TITANIUM_SWORD) return 9.5F;
		if (item == ModItems.TUNGSTEN_SWORD) return 10.5F;

		// Axes (1.8: strictly 1 point less than sword: 3, 4, 5, 6, 7, 7.5, 8.5, 9.5)
		if (item == Items.WOODEN_AXE || item == Items.GOLDEN_AXE) return 3.0F;
		if (item == Items.STONE_AXE || item == Items.COPPER_AXE) return 4.0F;
		if (item == Items.IRON_AXE) return 5.0F;
		if (item == Items.DIAMOND_AXE) return 6.0F;
		if (item == Items.NETHERITE_AXE) return 7.0F;
		if (item == ModItems.PLATINUM_AXE) return 7.5F;
		if (item == ModItems.TITANIUM_AXE) return 8.5F;
		if (item == ModItems.TUNGSTEN_AXE) return 9.5F;

		// Pickaxes (1.8)
		if (item == Items.WOODEN_PICKAXE || item == Items.GOLDEN_PICKAXE) return 2.0F;
		if (item == Items.STONE_PICKAXE || item == Items.COPPER_PICKAXE) return 3.0F;
		if (item == Items.IRON_PICKAXE) return 4.0F;
		if (item == Items.DIAMOND_PICKAXE) return 5.0F;
		if (item == Items.NETHERITE_PICKAXE) return 6.0F;

		// Shovels (1.8)
		if (item == Items.WOODEN_SHOVEL || item == Items.GOLDEN_SHOVEL) return 1.5F;
		if (item == Items.STONE_SHOVEL) return 2.5F;
		if (item == Items.IRON_SHOVEL) return 3.5F;
		if (item == Items.DIAMOND_SHOVEL) return 4.5F;
		if (item == Items.NETHERITE_SHOVEL) return 5.5F;

		return -1.0F;
	}

	public static int getKnockbackEnchantLevel(Player attacker) {
		ItemStack weapon = attacker.getMainHandItem();
		if (weapon.isEmpty()) {
			return 0;
		}
		Optional<Holder.Reference<Enchantment>> kbHolder = attacker.registryAccess()
			.lookupOrThrow(Registries.ENCHANTMENT)
			.get(Enchantments.KNOCKBACK);
		return kbHolder.map(h -> weapon.getEnchantments().getLevel(h)).orElse(0);
	}

	/**
	 * Bonus Tranchant (Sharpness) de la 1.8 : +1.25 dégât par niveau (au lieu de 0.5 * lvl + 0.5 en 1.9+).
	 */
	public static float getExtra18SharpnessDiff(Player attacker, ItemStack weapon) {
		if (weapon.isEmpty()) {
			return 0.0F;
		}
		Optional<Holder.Reference<Enchantment>> sharpHolder = attacker.registryAccess()
			.lookupOrThrow(Registries.ENCHANTMENT)
			.get(Enchantments.SHARPNESS);
		if (sharpHolder.isEmpty()) {
			return 0.0F;
		}
		int level = weapon.getEnchantments().getLevel(sharpHolder.get());
		if (level <= 0) {
			return 0.0F;
		}
		float vanilla19 = 0.5F * level + 0.5F;
		float classic18 = 1.25F * level;
		return classic18 - vanilla19;
	}

	/**
	 * Formule d'armure de Minecraft 1.8 (4 % par point d'armure jusqu'à 20 = 80 % de réduction),
	 * étendue proprement pour les 3 paliers endgame dépassant la Netherite (Platine 20/14, Titane 22/18, Tungstène 24/24).
	 */
	public static float calculate18ArmorAfterAbsorb(float damage, float armorPoints) {
		return calculate18ArmorAfterAbsorb(damage, armorPoints, 0.0F);
	}

	public static float calculate18ArmorAfterAbsorb(float damage, float armorPoints, float armorToughness) {
		float baseClamped = Math.max(0.0F, Math.min(20.0F, armorPoints));
		float afterBase18 = damage * (1.0F - baseClamped * 0.04F);
		if (armorPoints <= 20.0F && armorToughness <= 12.0F) {
			return afterBase18;
		}
		float extraArmor = Math.max(0.0F, armorPoints - 20.0F);
		float extraToughness = Math.max(0.0F, armorToughness - 12.0F);
		float endgameMitigation = 1.0F / (1.0F + extraArmor * 0.08F + extraToughness * 0.04F);
		return afterBase18 * endgameMitigation;
	}

	/**
	 * Calcul stabilisé et prévisible du Knockback 1.8.9 (appliqué UNE SEULE FOIS par coup, sans cumul vanilla 1.9+) :
	 * - Amortissement (x0.5) de la vélocité existante pour empêcher l'addition explosive lors du spam-click
	 * - Impulsion horizontale maîtrisée (~0.33 de base, +0.15 en sprint W-Tap/S-Tap/Block-Hit) permettant les combos au corps-à-corps (~2 à 2.5 blocs)
	 * - Plafond strict horizontal et vertical pour empêcher toute propulsion à 5-6 blocs.
	 */
	public static Vec3 compute18KnockbackVelocity(
		LivingEntity victim,
		double resistScale,
		double dirX,
		double dirZ,
		boolean sprintBonus,
		int knockbackEnchantLevel
	) {
		return compute18KnockbackVelocity(
			victim.getDeltaMovement(),
			victim.onGround(),
			resistScale,
			dirX,
			dirZ,
			sprintBonus,
			knockbackEnchantLevel
		);
	}

	public static Vec3 compute18KnockbackVelocity(
		Vec3 current,
		boolean onGround,
		double resistScale,
		double dirX,
		double dirZ,
		boolean sprintBonus,
		int knockbackEnchantLevel
	) {
		double norm = Math.sqrt(dirX * dirX + dirZ * dirZ);
		if (norm < 1.0E-4D || resistScale <= 0.0D) {
			return current;
		}
		double nx = dirX / norm;
		double nz = dirZ / norm;

		double baseHorizontal = 0.33D * resistScale;
		double sprintHorizontal = sprintBonus ? (0.15D * resistScale) : 0.0D;
		double enchantHorizontal = Math.max(0, knockbackEnchantLevel) * (0.20D * resistScale);
		double totalHorizontalImpulse = baseHorizontal + sprintHorizontal + enchantHorizontal;

		double vx = (current.x * 0.5D) - nx * totalHorizontalImpulse;
		double vz = (current.z * 0.5D) - nz * totalHorizontalImpulse;

		// Clamp maximum horizontal speed (unless high Knockback enchantment) so rapid clicks never stack into 5-6 block launches
		double maxHorizontalSpeed = (0.56D + Math.max(0, knockbackEnchantLevel) * 0.22D) * Math.max(0.4D, resistScale);
		double horizSpeed = Math.sqrt(vx * vx + vz * vz);
		if (horizSpeed > maxHorizontalSpeed && horizSpeed > 1.0E-4D) {
			double clampScale = maxHorizontalSpeed / horizSpeed;
			vx *= clampScale;
			vz *= clampScale;
		}

		double vy;
		if (onGround) {
			vy = Math.min(0.35D, (current.y * 0.5D) + 0.34D * resistScale);
		} else {
			// Controlled airborne combo lift without sky-launching
			vy = Math.min(0.28D, Math.max(current.y, (current.y * 0.5D) + (sprintBonus ? 0.12D : 0.08D) * resistScale));
		}

		return new Vec3(vx, vy, vz);
	}
}
