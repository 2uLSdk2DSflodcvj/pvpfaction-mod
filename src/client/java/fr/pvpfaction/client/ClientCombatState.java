package fr.pvpfaction.client;

public final class ClientCombatState {
	private static volatile long combatExpiresAtMs = 0L;
	private static volatile long egaCooldownExpiresAtMs = 0L;

	private ClientCombatState() {
	}

	public static void updateFromServer(int combatSecondsRemaining, int egaCooldownSecondsRemaining) {
		long now = System.currentTimeMillis();
		combatExpiresAtMs = combatSecondsRemaining > 0 ? now + (combatSecondsRemaining * 1000L) : 0L;
		egaCooldownExpiresAtMs = egaCooldownSecondsRemaining > 0 ? now + (egaCooldownSecondsRemaining * 1000L) : 0L;
	}

	public static void reset() {
		combatExpiresAtMs = 0L;
		egaCooldownExpiresAtMs = 0L;
	}

	public static boolean isInCombat() {
		return getCombatSecondsRemaining() > 0;
	}

	public static int getCombatSecondsRemaining() {
		long diff = combatExpiresAtMs - System.currentTimeMillis();
		return diff > 0 ? (int) Math.ceil(diff / 1000.0) : 0;
	}

	public static int getEgaCooldownSecondsRemaining() {
		long diff = egaCooldownExpiresAtMs - System.currentTimeMillis();
		return diff > 0 ? (int) Math.ceil(diff / 1000.0) : 0;
	}
}
