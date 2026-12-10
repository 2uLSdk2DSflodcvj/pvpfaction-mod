package fr.pvpfaction.model;

import fr.pvpfaction.i18n.Lang;

public enum Rank {
	ESCLAVE("Esclave", "Slave", "§7", 0.0, 1, 10, 0.00),
	PAYSAN("Paysan", "Peasant", "§a", 5_000.0, 2, 5, 0.05),
	SOLDAT("Soldat", "Soldier", "§b", 25_000.0, 3, 0, 0.10),
	PHILOSOPHE("Philosophe", "Philosopher", "§6", 100_000.0, 5, 0, 0.15);

	private final String displayNameFr;
	private final String displayNameEn;
	private final String colorCode;
	private final double defaultPrice;
	private final int defaultMaxHomes;
	private final int defaultTeleportWarmupSeconds;
	private final double defaultSellBonus;

	Rank(String displayNameFr, String displayNameEn, String colorCode, double defaultPrice, int defaultMaxHomes, int defaultTeleportWarmupSeconds, double defaultSellBonus) {
		this.displayNameFr = displayNameFr;
		this.displayNameEn = displayNameEn;
		this.colorCode = colorCode;
		this.defaultPrice = defaultPrice;
		this.defaultMaxHomes = defaultMaxHomes;
		this.defaultTeleportWarmupSeconds = defaultTeleportWarmupSeconds;
		this.defaultSellBonus = defaultSellBonus;
	}

	public String getDisplayName() {
		return displayNameFr;
	}

	public String getDisplayName(Lang lang) {
		return lang == Lang.EN ? displayNameEn : displayNameFr;
	}

	public String getColorCode() {
		return colorCode;
	}

	public String getColoredName() {
		return colorCode + displayNameFr;
	}

	public String getColoredName(Lang lang) {
		return colorCode + getDisplayName(lang);
	}

	public double getDefaultPrice() {
		return defaultPrice;
	}

	public int getDefaultMaxHomes() {
		return defaultMaxHomes;
	}

	public int getDefaultTeleportWarmupSeconds() {
		return defaultTeleportWarmupSeconds;
	}

	public double getDefaultSellBonus() {
		return defaultSellBonus;
	}

	public boolean isAtLeast(Rank other) {
		return this.ordinal() >= other.ordinal();
	}

	public Rank next() {
		int idx = this.ordinal() + 1;
		Rank[] values = values();
		return idx < values.length ? values[idx] : null;
	}

	public static Rank fromString(String raw) {
		if (raw == null) {
			return ESCLAVE;
		}
		String trimmed = raw.trim();
		for (Rank r : values()) {
			if (r.name().equalsIgnoreCase(trimmed)
				|| r.displayNameFr.equalsIgnoreCase(trimmed)
				|| r.displayNameEn.equalsIgnoreCase(trimmed)) {
				return r;
			}
		}
		return ESCLAVE;
	}
}
