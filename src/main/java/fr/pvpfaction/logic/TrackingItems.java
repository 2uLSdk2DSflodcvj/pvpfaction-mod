package fr.pvpfaction.logic;

import fr.pvpfaction.i18n.Lang;
import fr.pvpfaction.registry.ModEffects;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.LodestoneTracker;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class TrackingItems {
	public static final String NBT_RAIDER_COMPASS = "pvpfaction_raider_compass";
	public static final String NBT_COMPASS_TIER = "compass_tier";
	public static final String NBT_MAX_CHARGES = "max_charges";
	public static final String NBT_REMAINING_CHARGES = "remaining_charges";
	public static final String NBT_SIGNAL_EXPIRES_MS = "signal_expires_ms";

	private TrackingItems() {
	}

	public enum RaiderCompassTier {
		BASIC("pvpfaction.compass.tier.basic", "§6§lBoussole de Pilleur", 3),
		REINFORCED("pvpfaction.compass.tier.reinforced", "§b§lBoussole de Pilleur Renforcée", 6),
		MASTER("pvpfaction.compass.tier.master", "§d§lBoussole de Pilleur Maîtresse", 15);

		private final String translationKey;
		private final String displayNameFr;
		private final int maxCharges;

		RaiderCompassTier(String translationKey, String displayNameFr, int maxCharges) {
			this.translationKey = translationKey;
			this.displayNameFr = displayNameFr;
			this.maxCharges = maxCharges;
		}

		public String getTranslationKey() {
			return translationKey;
		}

		public String getDisplayName() {
			return displayNameFr;
		}

		public int getMaxCharges() {
			return maxCharges;
		}
	}

	public enum TrackerPotionTier {
		SHORT("pvpfaction.potion.tier.short", "§d§lPotion de Traceur de TP §7(Courte — 5 min)", 5 * 60 * 20, 0, 30),
		MEDIUM("pvpfaction.potion.tier.medium", "§d§lPotion de Traceur de TP §7(Moyenne — 15 min)", 15 * 60 * 20, 1, 45),
		LONG("pvpfaction.potion.tier.long", "§5§lPotion de Traceur de TP §7(Longue — 30 min)", 30 * 60 * 20, 2, 60);

		private final String translationKey;
		private final String displayNameFr;
		private final int durationTicks;
		private final int amplifier;
		private final int detectionRadiusBlocks;

		TrackerPotionTier(String translationKey, String displayNameFr, int durationTicks, int amplifier, int detectionRadiusBlocks) {
			this.translationKey = translationKey;
			this.displayNameFr = displayNameFr;
			this.durationTicks = durationTicks;
			this.amplifier = amplifier;
			this.detectionRadiusBlocks = detectionRadiusBlocks;
		}

		public String getTranslationKey() {
			return translationKey;
		}

		public String getDisplayName() {
			return displayNameFr;
		}

		public int getDurationTicks() {
			return durationTicks;
		}

		public int getAmplifier() {
			return amplifier;
		}

		public int getDetectionRadiusBlocks() {
			return detectionRadiusBlocks;
		}

		public static int radiusForAmplifier(int amplifier) {
			if (amplifier <= 0) return 30;
			if (amplifier == 1) return 45;
			return 60;
		}
	}

	public static ItemStack createRaiderCompass(RaiderCompassTier tier) {
		ItemStack stack = new ItemStack(Items.COMPASS, 1);
		stack.set(DataComponents.MAX_STACK_SIZE, 1);
		stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
		stack.set(DataComponents.CUSTOM_NAME, Component.translatable(tier.getTranslationKey()));

		CompoundTag tag = new CompoundTag();
		tag.putBoolean(NBT_RAIDER_COMPASS, true);
		tag.putString(NBT_COMPASS_TIER, tier.name());
		tag.putInt(NBT_MAX_CHARGES, tier.getMaxCharges());
		tag.putInt(NBT_REMAINING_CHARGES, tier.getMaxCharges());
		tag.putLong(NBT_SIGNAL_EXPIRES_MS, 0L);
		stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));

		refreshCompassVisuals(stack, tier.getMaxCharges(), tier.getMaxCharges(), false);
		return stack;
	}

	public static boolean isRaiderCompass(ItemStack stack) {
		if (stack == null || stack.isEmpty() || !stack.is(Items.COMPASS)) {
			return false;
		}
		CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
		return cd != null && cd.copyTag().getBooleanOr(NBT_RAIDER_COMPASS, false);
	}

	public static void updateCompassState(ItemStack stack, int remainingCharges, int maxCharges, GlobalPos targetPos, long signalExpiresMs) {
		CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
		CompoundTag tag = cd != null ? cd.copyTag() : new CompoundTag();
		tag.putBoolean(NBT_RAIDER_COMPASS, true);
		tag.putInt(NBT_MAX_CHARGES, maxCharges);
		tag.putInt(NBT_REMAINING_CHARGES, Math.max(0, remainingCharges));
		tag.putLong(NBT_SIGNAL_EXPIRES_MS, signalExpiresMs);
		stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));

		if (targetPos != null && signalExpiresMs > 0L) {
			stack.set(DataComponents.LODESTONE_TRACKER, new LodestoneTracker(Optional.of(targetPos), false));
		} else {
			stack.remove(DataComponents.LODESTONE_TRACKER);
		}
		refreshCompassVisuals(stack, remainingCharges, maxCharges, targetPos != null && signalExpiresMs > 0L);
	}

	private static void refreshCompassVisuals(ItemStack stack, int remaining, int max, boolean trackingActive) {
		stack.set(DataComponents.MAX_DAMAGE, Math.max(1, max));
		stack.set(DataComponents.DAMAGE, Math.max(0, max - Math.max(0, remaining)));

		List<Component> lore = new ArrayList<>();
		lore.add(Component.translatable("pvpfaction.compass.lore.charges", Math.max(0, remaining), max));
		lore.add(Component.translatable("pvpfaction.compass.lore.range"));
		lore.add(Component.translatable("pvpfaction.compass.lore.cooldown"));
		lore.add(Component.literal(""));
		if (trackingActive) {
			lore.add(Component.translatable("pvpfaction.compass.lore.locked"));
		} else {
			lore.add(Component.translatable("pvpfaction.compass.lore.ready"));
		}
		stack.set(DataComponents.LORE, new ItemLore(lore));
	}

	public static ItemStack createTrackerPotion(TrackerPotionTier tier) {
		ItemStack stack = new ItemStack(Items.POTION, 1);
		stack.set(DataComponents.CUSTOM_NAME, Component.translatable(tier.getTranslationKey()));
		stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);

		MobEffectInstance effect = new MobEffectInstance(
			ModEffects.SPATIAL_PERCEPTION,
			tier.getDurationTicks(),
			tier.getAmplifier(),
			false,
			true,
			true
		);
		PotionContents contents = new PotionContents(
			Optional.empty(),
			Optional.of(0xAA00FF),
			List.of(effect),
			Optional.empty()
		);
		stack.set(DataComponents.POTION_CONTENTS, contents);

		int minutes = tier.getDurationTicks() / (20 * 60);
		stack.set(DataComponents.LORE, new ItemLore(List.of(
			Component.translatable("pvpfaction.potion.lore.effect", minutes),
			Component.translatable("pvpfaction.potion.lore.radius", tier.getDetectionRadiusBlocks()),
			Component.literal(""),
			Component.translatable("pvpfaction.potion.lore.desc1"),
			Component.translatable("pvpfaction.potion.lore.desc2"),
			Component.translatable("pvpfaction.potion.lore.desc3")
		)));
		return stack;
	}

	public static int computeCompassBearingDegrees(double fromX, double fromZ, double toX, double toZ) {
		double dx = toX - fromX;
		double dz = toZ - fromZ;
		double rad = Math.atan2(dx, -dz);
		double deg = Math.toDegrees(rad);
		int normalized = (int) Math.round(deg) % 360;
		if (normalized < 0) {
			normalized += 360;
		}
		return normalized;
	}

	public static String cardinalFromBearing(int bearingDegrees) {
		return cardinalFromBearing(bearingDegrees, Lang.FR);
	}

	public static String cardinalFromBearing(int bearingDegrees, Lang lang) {
		int norm = ((bearingDegrees % 360) + 360) % 360;
		boolean en = (lang == Lang.EN);
		if (norm >= 338 || norm < 23) return en ? "North" : "Nord";
		if (norm < 68) return en ? "North-East" : "Nord-Est";
		if (norm < 113) return en ? "East" : "Est";
		if (norm < 158) return en ? "South-East" : "Sud-Est";
		if (norm < 203) return en ? "South" : "Sud";
		if (norm < 248) return en ? "South-West" : "Sud-Ouest";
		if (norm < 293) return en ? "West" : "Ouest";
		return en ? "North-West" : "Nord-Ouest";
	}

	public static String classifyContainerSignal(int containerCount) {
		return classifyContainerSignal(containerCount, Lang.FR);
	}

	public static String classifyContainerSignal(int containerCount, Lang lang) {
		if (containerCount < 5) {
			return null;
		}
		boolean en = (lang == Lang.EN);
		if (containerCount <= 14) {
			return en ? "§eWeak signal" : "§eSignal faible";
		}
		if (containerCount <= 39) {
			return en ? "§6Medium signal" : "§6Signal moyen";
		}
		return en ? "§c§lHigh storage concentration" : "§c§lForte concentration de stockage";
	}
}
