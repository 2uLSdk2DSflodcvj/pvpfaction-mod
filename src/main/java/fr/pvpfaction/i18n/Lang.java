package fr.pvpfaction.i18n;

import java.util.Locale;

public enum Lang {
	FR,
	EN;

	public static Lang fromLocaleOrCode(String raw, Lang fallback) {
		if (raw == null || raw.isBlank()) {
			return fallback != null ? fallback : FR;
		}
		String norm = raw.trim().toLowerCase(Locale.ROOT);
		if (norm.startsWith("en")) {
			return EN;
		}
		if (norm.startsWith("fr")) {
			return FR;
		}
		return fallback != null ? fallback : FR;
	}
}
