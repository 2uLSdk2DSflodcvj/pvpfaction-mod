package fr.pvpfaction.model;

import fr.pvpfaction.i18n.Lang;

/**
 * Defines all 8 Paid Faction Upgrades (bilingual FR / EN), their tier prices
 * (debited from faction treasury /f money), their benefits, and how they mutate a Faction instance.
 */
public enum FactionUpgrade {
	MAX_MEMBERS(
		"Capacité de Membres",
		"Max Members Capacity",
		new double[]{15_000.0, 40_000.0, 100_000.0},
		new String[]{"6 membres max (défaut)", "10 membres max", "15 membres max", "20 membres max"},
		new String[]{"6 max members (default)", "10 max members", "15 max members", "20 max members"}
	),
	CUSTOM_COLOR(
		"Couleur de Faction Personnalisée",
		"Custom Faction Color",
		new double[]{10_000.0},
		new String[]{"Blanc par défaut (§f)", "Palette complète débloquée (Chat & Scoreboard)"},
		new String[]{"Default White (§f)", "Full color palette unlocked (Chat & Scoreboard)"}
	),
	BANK_EXTENSION(
		"Extension du Coffre (/f bank)",
		"Faction Bank Extension (/f bank)",
		new double[]{15_000.0, 50_000.0},
		new String[]{"27 slots (défaut)", "54 slots (Grand coffre)", "2 onglets de stockage (108 slots au total)"},
		new String[]{"27 slots (default)", "54 slots (Large chest)", "2 storage tabs (108 total slots)"}
	),
	COLLECTIVE_SELL_BONUS(
		"Multiplicateur de Vente Collectif (/sell)",
		"Collective Sell Multiplier (/sell)",
		new double[]{20_000.0, 45_000.0, 90_000.0},
		new String[]{"+0 % collectif", "+2 % sur toutes les ventes /sell", "+4 % sur toutes les ventes /sell", "+6 % sur toutes les ventes /sell"},
		new String[]{"+0% collective", "+2% on all /sell sales", "+4% on all /sell sales", "+6% on all /sell sales"}
	),
	CLAIM_REINFORCEMENT(
		"Renforcement des Claims (Anti Force-Unclaim)",
		"Claim Reinforcement (Anti Force-Unclaim)",
		new double[]{25_000.0, 60_000.0},
		new String[]{"+0 % sur le coût adverse", "+25 % sur le coût d'un /f forceunclaim adverse", "+50 % sur le coût d'un /f forceunclaim adverse"},
		new String[]{"+0% enemy cost", "+25% on enemy /f forceunclaim cost", "+50% on enemy /f forceunclaim cost"}
	),
	POWER_REGEN_SPEED(
		"Régénération de Power Accélérée",
		"Accelerated Power Regeneration",
		new double[]{20_000.0, 50_000.0},
		new String[]{"+1 Power toutes les 5 min", "+1 Power toutes les 4 min en ligne", "+1 Power toutes les 3 min en ligne"},
		new String[]{"+1 Power every 5 min", "+1 Power every 4 min online", "+1 Power every 3 min online"}
	),
	SECOND_HOME(
		"Second Home de Faction (/f home 2)",
		"Second Faction Home (/f home 2)",
		new double[]{30_000.0},
		new String[]{"1 seul QG (/f home 1)", "2 QG distincts (/f home 1 & /f home 2)"},
		new String[]{"1 HQ only (/f home 1)", "2 distinct HQs (/f home 1 & /f home 2)"}
	),
	TERRITORY_PASSIVE_BUFFS(
		"Bonus Passifs de Territoire",
		"Passive Territory Bonuses",
		new double[]{35_000.0, 75_000.0},
		new String[]{"Aucun effet passif", "Haste I continu dans vos claims", "Haste I + Speed I continus dans vos claims"},
		new String[]{"No passive effect", "Continuous Haste I inside own claims", "Continuous Haste I + Speed I inside own claims"}
	);

	private final String titleFr;
	private final String titleEn;
	private final double[] tierPrices;
	private final String[] tierDescriptionsFr;
	private final String[] tierDescriptionsEn;

	FactionUpgrade(String titleFr, String titleEn, double[] tierPrices, String[] tierDescriptionsFr, String[] tierDescriptionsEn) {
		this.titleFr = titleFr;
		this.titleEn = titleEn;
		this.tierPrices = tierPrices;
		this.tierDescriptionsFr = tierDescriptionsFr;
		this.tierDescriptionsEn = tierDescriptionsEn;
	}

	public String getTitle() {
		return titleFr;
	}

	public String getTitle(Lang lang) {
		return lang == Lang.EN ? titleEn : titleFr;
	}

	public int getMaxTier() {
		return tierPrices.length;
	}

	public int getCurrentTier(Faction faction) {
		return switch (this) {
			case MAX_MEMBERS -> faction.getMemberCapTier();
			case CUSTOM_COLOR -> faction.isUnlockedColor() ? 1 : 0;
			case BANK_EXTENSION -> faction.getBankTier();
			case COLLECTIVE_SELL_BONUS -> faction.getSellBonusTier();
			case CLAIM_REINFORCEMENT -> faction.getClaimDefenseTier();
			case POWER_REGEN_SPEED -> faction.getPowerRegenTier();
			case SECOND_HOME -> faction.isUnlockedHome2() ? 1 : 0;
			case TERRITORY_PASSIVE_BUFFS -> faction.getTerritoryBuffTier();
		};
	}

	public boolean isMaxed(Faction faction) {
		return getCurrentTier(faction) >= getMaxTier();
	}

	public double getNextTierPrice(Faction faction) {
		int cur = getCurrentTier(faction);
		if (cur >= tierPrices.length) {
			return 0.0;
		}
		return tierPrices[cur];
	}

	public String getCurrentDescription(Faction faction) {
		return getCurrentDescription(faction, Lang.FR);
	}

	public String getCurrentDescription(Faction faction, Lang lang) {
		String[] arr = (lang == Lang.EN) ? tierDescriptionsEn : tierDescriptionsFr;
		int cur = Math.max(0, Math.min(arr.length - 1, getCurrentTier(faction)));
		return arr[cur];
	}

	public String getNextDescription(Faction faction) {
		return getNextDescription(faction, Lang.FR);
	}

	public String getNextDescription(Faction faction, Lang lang) {
		String[] arr = (lang == Lang.EN) ? tierDescriptionsEn : tierDescriptionsFr;
		int next = getCurrentTier(faction) + 1;
		if (next >= arr.length) {
			return lang == Lang.EN ? "Maximum tier reached" : "Niveau maximum atteint";
		}
		return arr[next];
	}

	public double[] getTierPrices() {
		return tierPrices.clone();
	}

	public String[] getTierDescriptions() {
		return tierDescriptionsFr.clone();
	}

	public String[] getTierDescriptions(Lang lang) {
		return (lang == Lang.EN) ? tierDescriptionsEn.clone() : tierDescriptionsFr.clone();
	}

	public void applyNextTier(Faction faction) {
		int cur = getCurrentTier(faction);
		if (cur >= getMaxTier()) {
			return;
		}
		int next = cur + 1;
		switch (this) {
			case MAX_MEMBERS -> faction.setMemberCapTier(next);
			case CUSTOM_COLOR -> faction.setUnlockedColor(true);
			case BANK_EXTENSION -> faction.setBankTier(next);
			case COLLECTIVE_SELL_BONUS -> faction.setSellBonusTier(next);
			case CLAIM_REINFORCEMENT -> faction.setClaimDefenseTier(next);
			case POWER_REGEN_SPEED -> faction.setPowerRegenTier(next);
			case SECOND_HOME -> faction.setUnlockedHome2(true);
			case TERRITORY_PASSIVE_BUFFS -> faction.setTerritoryBuffTier(next);
		}
	}
}
