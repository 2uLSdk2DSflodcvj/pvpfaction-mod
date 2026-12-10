package fr.pvpfaction.i18n;

import java.util.Locale;

public enum LangPreference {
	AUTO,
	FR,
	EN;

	public static LangPreference fromString(String raw) {
		if (raw == null || raw.isBlank()) {
			return AUTO;
		}
		String norm = raw.trim().toUpperCase(Locale.ROOT);
		if (norm.equals("FR") || norm.startsWith("FR_")) {
			return FR;
		}
		if (norm.equals("EN") || norm.startsWith("EN_")) {
			return EN;
		}
		return AUTO;
	}
}
