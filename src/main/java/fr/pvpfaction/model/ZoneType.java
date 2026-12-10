package fr.pvpfaction.model;

import fr.pvpfaction.i18n.Lang;

public enum ZoneType {
	WILDERNESS("Zone Libre", "Wilderness", "§2Wilderness", "§2Wilderness"),
	FACTION("Territoire Faction", "Faction Territory", "§6Faction", "§6Faction"),
	SAFEZONE("Zone Sécurisée", "SafeZone", "§aSafeZone", "§aSafeZone"),
	WARZONE("Zone de Guerre", "WarZone", "§4WarZone", "§4WarZone");

	private final String labelFr;
	private final String labelEn;
	private final String coloredLabelFr;
	private final String coloredLabelEn;

	ZoneType(String labelFr, String labelEn, String coloredLabelFr, String coloredLabelEn) {
		this.labelFr = labelFr;
		this.labelEn = labelEn;
		this.coloredLabelFr = coloredLabelFr;
		this.coloredLabelEn = coloredLabelEn;
	}

	public String getLabel() {
		return labelFr;
	}

	public String getLabel(Lang lang) {
		return lang == Lang.EN ? labelEn : labelFr;
	}

	public String getColoredLabel() {
		return coloredLabelFr;
	}

	public String getColoredLabel(Lang lang) {
		return lang == Lang.EN ? coloredLabelEn : coloredLabelFr;
	}

	public static ZoneType fromString(String raw) {
		if (raw == null) {
			return WILDERNESS;
		}
		for (ZoneType z : values()) {
			if (z.name().equalsIgnoreCase(raw.trim())) {
				return z;
			}
		}
		return WILDERNESS;
	}
}
