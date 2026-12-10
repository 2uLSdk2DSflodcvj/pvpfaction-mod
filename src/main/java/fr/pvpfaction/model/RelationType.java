package fr.pvpfaction.model;

public enum RelationType {
	NEUTRAL,
	ALLY,
	ENEMY;

	public static RelationType fromString(String raw) {
		if (raw == null) {
			return NEUTRAL;
		}
		for (RelationType type : values()) {
			if (type.name().equalsIgnoreCase(raw.trim())) {
				return type;
			}
		}
		return NEUTRAL;
	}
}
