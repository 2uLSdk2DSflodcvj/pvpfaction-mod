package fr.pvpfaction.logic;

import fr.pvpfaction.config.ModConfig;

public final class EloCalculator {
	private EloCalculator() {
	}

	public record PvpGloryResult(
		int baseTransfer,
		int killerGain,
		int victimLoss,
		double wealthMultiplier,
		double enemyMultiplier,
		double killstreakMultiplier
	) {
	}

	public static PvpGloryResult calculatePvpGlory(
		int killerGlory,
		int victimGlory,
		int victimWealthRank1Based,
		boolean isEnemyFaction,
		ModConfig config
	) {
		return calculatePvpGlory(killerGlory, victimGlory, victimWealthRank1Based, isEnemyFaction, false, config);
	}

	/**
	 * Calcule le transfert de Gloire en PvP ouvert :
	 * - Base Elo selon l'écart de Gloire entre tueur et victime
	 * - Facteur richesse : jusqu'à +30% si la victime est dans le Top 10 richesse
	 * - Bonus Faction Ennemie : +15% si la victime appartient à une faction déclarée ennemie
	 * - Bonus Killstreak : +10% sur les éliminations suivantes tant que le joueur est en série (>= 3 kills)
	 */
	public static PvpGloryResult calculatePvpGlory(
		int killerGlory,
		int victimGlory,
		int victimWealthRank1Based,
		boolean isEnemyFaction,
		boolean killerOnActiveStreak,
		ModConfig config
	) {
		double expectedKiller = 1.0 / (1.0 + Math.pow(10.0, (victimGlory - killerGlory) / 400.0));
		int baseGain = Math.max(5, (int) Math.round(config.eloKFactor * (1.0 - expectedKiller)));

		double wealthBonusFraction = 0.0;
		if (victimWealthRank1Based >= 1 && victimWealthRank1Based <= 10) {
			double tierFactor = (11.0 - victimWealthRank1Based) / 10.0;
			wealthBonusFraction = (config.maxTop10WealthGloryBonusPercent / 100.0) * tierFactor;
		}

		double enemyBonusFraction = isEnemyFaction ? (config.enemyKillGloryBonusPercent / 100.0) : 0.0;
		double streakBonusFraction = killerOnActiveStreak ? (config.killstreakGloryBonusPercent / 100.0) : 0.0;

		double totalMultiplier = (1.0 + wealthBonusFraction) * (1.0 + enemyBonusFraction) * (1.0 + streakBonusFraction);
		int finalKillerGain = Math.max(1, (int) Math.round(baseGain * totalMultiplier));
		int actualVictimLoss = Math.min(victimGlory, baseGain);

		return new PvpGloryResult(
			baseGain,
			finalKillerGain,
			actualVictimLoss,
			1.0 + wealthBonusFraction,
			1.0 + enemyBonusFraction,
			1.0 + streakBonusFraction
		);
	}

	/**
	 * Pénalité à chaque mort PvE / environnementale :
	 * max(15 points, 2% de la Gloire actuelle), sans jamais descendre sous 0.
	 */
	public static int calculatePveDeathLoss(int currentGlory, ModConfig config) {
		if (currentGlory <= 0) {
			return 0;
		}
		int percentLoss = (int) Math.round(currentGlory * (config.pveDeathPercentGloryLoss / 100.0));
		int rawLoss = Math.max(config.pveDeathMinGloryLoss, percentLoss);
		return Math.min(currentGlory, rawLoss);
	}
}
