package fr.pvpfaction.model;

public record FactionRelation(
	String factionA,
	String factionB,
	RelationType type,
	long lockedUntilEpochMs
) {
	public static String pairKey(String id1, String id2) {
		return id1.compareTo(id2) <= 0 ? (id1 + ":" + id2) : (id2 + ":" + id1);
	}
}
