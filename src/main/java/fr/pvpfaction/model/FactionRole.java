package fr.pvpfaction.model;

import fr.pvpfaction.i18n.Lang;

public enum FactionRole {
	RECRUIT("Recrue", "Recruit", "§7", 0),
	MEMBER("Membre", "Member", "§f", 1),
	OFFICER("Officier", "Officer", "§e", 2),
	LEADER("Chef", "Leader", "§c", 3);

	private final String displayNameFr;
	private final String displayNameEn;
	private final String colorCode;
	private final int powerLevel;

	FactionRole(String displayNameFr, String displayNameEn, String colorCode, int powerLevel) {
		this.displayNameFr = displayNameFr;
		this.displayNameEn = displayNameEn;
		this.colorCode = colorCode;
		this.powerLevel = powerLevel;
	}

	public String getDisplayName() {
		return displayNameFr;
	}

	public String getDisplayName(Lang lang) {
		return lang == Lang.EN ? displayNameEn : displayNameFr;
	}

	public String getColoredName() {
		return colorCode + displayNameFr;
	}

	public String getColoredName(Lang lang) {
		return colorCode + getDisplayName(lang);
	}

	public int getPowerLevel() {
		return powerLevel;
	}

	public boolean isAtLeast(FactionRole minimum) {
		return this.powerLevel >= minimum.powerLevel;
	}

	public boolean canBuildInClaim() {
		return isAtLeast(MEMBER);
	}

	public boolean canAccessFactionBank() {
		return isAtLeast(MEMBER);
	}

	public boolean canManageClaims() {
		return isAtLeast(OFFICER);
	}

	public static FactionRole fromString(String raw) {
		if (raw == null) {
			return RECRUIT;
		}
		String trimmed = raw.trim();
		for (FactionRole role : values()) {
			if (role.name().equalsIgnoreCase(trimmed)
				|| role.displayNameFr.equalsIgnoreCase(trimmed)
				|| role.displayNameEn.equalsIgnoreCase(trimmed)) {
				return role;
			}
		}
		return RECRUIT;
	}
}
