package fr.pvpfaction.logic;

import fr.pvpfaction.config.ModConfig;

public final class ClaimPricing {
	private ClaimPricing() {
	}

	/**
	 * Prix du prochain chunk : 500$ pour le 1er (currentClaimCount = 0), +100$ par chunk déjà possédé.
	 */
	public static double calculateNextClaimPrice(int currentClaimCount, ModConfig config) {
		int owned = Math.max(0, currentClaimCount);
		return config.claimBasePrice + (owned * config.claimIncrementPerChunk);
	}

	/**
	 * Remboursement d'un unclaim : 50% du prix de base (250$).
	 */
	public static double calculateUnclaimRefund(ModConfig config) {
		return config.claimBasePrice * config.unclaimBaseRefundRatio;
	}

	/**
	 * Coût d'un /f forceunclaim : 50 000$ de base, réduit de 20% (40 000$) si la faction cible est en /f enemy,
	 * puis majoré de +25% (Niveau 1) ou +50% (Niveau 2) selon l'amélioration Renforcement des Claims de la cible.
	 */
	public static double calculateForceUnclaimCost(boolean isEnemyTarget, ModConfig config) {
		return calculateForceUnclaimCost(isEnemyTarget, 0, config);
	}

	public static double calculateForceUnclaimCost(boolean isEnemyTarget, int targetClaimDefenseTier, ModConfig config) {
		double base = config.forceUnclaimBaseCost;
		if (isEnemyTarget) {
			base = base * (1.0 - (config.enemyForceUnclaimDiscountPercent / 100.0));
		}
		double defenseMult = switch (targetClaimDefenseTier) {
			case 1 -> 1.25;
			case 2 -> 1.50;
			default -> 1.00;
		};
		return base * defenseMult;
	}

	/**
	 * Capacité maximale de claims d'une faction basée sur le Power cumulé de ses membres
	 * (ex : 64 de Power cumulé -> 64 claims max, plafonné à maxClaimsPerFaction).
	 */
	public static int calculateMaxClaimsFromPower(int totalFactionPower, ModConfig config) {
		return Math.min(config.maxClaimsPerFaction, Math.max(0, totalFactionPower) * config.claimsPerPowerPoint);
	}

	/**
	 * Ancienne formule par effectif (conservée en fallback utilitaire).
	 */
	public static int calculateMaxClaims(int memberCount, ModConfig config) {
		return Math.min(config.maxClaimsPerFaction, Math.max(0, memberCount) * config.claimsPerMember);
	}
}
