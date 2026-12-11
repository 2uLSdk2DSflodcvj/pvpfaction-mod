package fr.pvpfaction.updater;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.List;

/**
 * Parsed representation of the remote version.json manifest hosted on GitHub Raw or GitHub Releases.
 */
public record RemoteVersionInfo(
	String version,
	String downloadUrl,
	String sha256,
	String changelog
) {
	public boolean hasValidMetadata() {
		if (version == null || version.isBlank()) {
			return false;
		}
		if (downloadUrl == null || downloadUrl.isBlank()) {
			return false;
		}
		String lowerUrl = downloadUrl.trim().toLowerCase();
		return lowerUrl.startsWith("https://") || lowerUrl.startsWith("http://");
	}

	public static RemoteVersionInfo parseJson(String rawJson) {
		if (rawJson == null || rawJson.isBlank()) {
			return null;
		}
		JsonElement rootElem = JsonParser.parseString(rawJson);
		if (!rootElem.isJsonObject()) {
			return null;
		}
		JsonObject obj = rootElem.getAsJsonObject();

		String version = getStringField(obj, "version");
		String downloadUrl = getStringField(obj, "download_url");
		if (downloadUrl == null || downloadUrl.isBlank()) {
			downloadUrl = getStringField(obj, "downloadUrl");
		}
		if (downloadUrl == null || downloadUrl.isBlank()) {
			downloadUrl = getStringField(obj, "url");
		}
		String sha256 = getStringField(obj, "sha256");
		String changelog = extractChangelog(obj.get("changelog"));

		return new RemoteVersionInfo(
			version != null ? version.trim() : "",
			downloadUrl != null ? downloadUrl.trim() : "",
			sha256 != null ? sha256.trim() : "",
			changelog
		);
	}

	private static String getStringField(JsonObject obj, String key) {
		JsonElement el = obj.get(key);
		if (el == null || el.isJsonNull() || !el.isJsonPrimitive()) {
			return null;
		}
		return el.getAsString();
	}

	private static String extractChangelog(JsonElement el) {
		if (el == null || el.isJsonNull()) {
			return "• Mise à jour de maintenance et améliorations générales.";
		}
		if (el.isJsonPrimitive()) {
			String text = el.getAsString().trim();
			return text.isEmpty() ? "• Mise à jour disponible." : text;
		}
		if (el.isJsonArray()) {
			JsonArray arr = el.getAsJsonArray();
			List<String> lines = new ArrayList<>();
			for (JsonElement item : arr) {
				if (item != null && item.isJsonPrimitive()) {
					String line = item.getAsString().trim();
					if (!line.isEmpty()) {
						if (!line.startsWith("•") && !line.startsWith("-") && !line.startsWith("*")) {
							lines.add("• " + line);
						} else {
							lines.add(line);
						}
					}
				}
			}
			if (!lines.isEmpty()) {
				return String.join("\n", lines);
			}
		}
		return "• Mise à jour disponible.";
	}
}
