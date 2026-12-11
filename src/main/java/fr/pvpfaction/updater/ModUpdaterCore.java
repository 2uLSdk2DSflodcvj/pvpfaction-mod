package fr.pvpfaction.updater;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.VersionParsingException;
import net.fabricmc.loader.api.metadata.ModOrigin;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Core utilities for the client Auto-Updater & client/server version handshake.
 * Pure Java + Fabric Loader API only (safe to execute during PreLaunch before Minecraft classes load).
 */
public final class ModUpdaterCore {
	public static final String MOD_ID = "pvpfaction";
	public static final String FALLBACK_VERSION = "1.0.0";
	private static final String USER_AGENT = "PvPFaction-Fabric-AutoUpdater/1.0";

	@FunctionalInterface
	public interface DownloadProgressListener {
		void onProgress(long bytesRead, long totalBytes, int percent);
	}

	private ModUpdaterCore() {
	}

	/**
	 * Returns the currently installed version of pvpfaction from FabricLoader metadata.
	 */
	public static String resolveCurrentModVersion() {
		try {
			Optional<ModContainer> opt = FabricLoader.getInstance().getModContainer(MOD_ID);
			if (opt.isPresent()) {
				return normalizeVersionString(opt.get().getMetadata().getVersion().getFriendlyString());
			}
		} catch (Throwable ignored) {
			// Fallback when executed in standalone unit tests without FabricLoader bootstrap
		}
		return FALLBACK_VERSION;
	}

	/**
	 * Strips leading whitespace and optional 'v'/'V' prefix (e.g. "v1.2.0" -> "1.2.0").
	 */
	public static String normalizeVersionString(String raw) {
		if (raw == null) {
			return "";
		}
		String trimmed = raw.trim();
		if ((trimmed.startsWith("v") || trimmed.startsWith("V")) && trimmed.length() > 1 && Character.isDigit(trimmed.charAt(1))) {
			trimmed = trimmed.substring(1).trim();
		}
		return trimmed;
	}

	/**
	 * Sanitizes a version string so it is strictly safe to embed inside a filename (<modid>-<version>.jar).
	 */
	public static String sanitizeVersionForFilename(String rawVersion) {
		String norm = normalizeVersionString(rawVersion);
		if (norm.isEmpty()) {
			return "unknown";
		}
		String sanitized = norm.replaceAll("[^A-Za-z0-9._+-]", "_");
		while (sanitized.contains("..")) {
			sanitized = sanitized.replace("..", "_");
		}
		return sanitized;
	}

	/**
	 * Checks whether two version strings represent the exact same version (ignoring leading 'v').
	 */
	public static boolean areVersionsEqual(String v1, String v2) {
		String n1 = normalizeVersionString(v1);
		String n2 = normalizeVersionString(v2);
		if (n1.isEmpty() || n2.isEmpty()) {
			return false;
		}
		if (n1.equalsIgnoreCase(n2)) {
			return true;
		}
		try {
			Version fv1 = Version.parse(n1);
			Version fv2 = Version.parse(n2);
			return fv1.compareTo(fv2) == 0;
		} catch (VersionParsingException | NoClassDefFoundError ignored) {
			return compareFallbackSemver(n1, n2) == 0;
		}
	}

	/**
	 * Returns true strictly if remoteVersion is newer than currentVersion.
	 */
	public static boolean isRemoteVersionNewer(String currentVersion, String remoteVersion) {
		String cur = normalizeVersionString(currentVersion);
		String rem = normalizeVersionString(remoteVersion);
		if (rem.isEmpty() || cur.equalsIgnoreCase(rem)) {
			return false;
		}
		if (cur.isEmpty()) {
			return true;
		}
		try {
			Version curParsed = Version.parse(cur);
			Version remParsed = Version.parse(rem);
			// Ensure Fabric parsed them as SemanticVersion rather than opaque StringVersion before trusting compareTo
			if (curParsed instanceof net.fabricmc.loader.api.SemanticVersion
				&& remParsed instanceof net.fabricmc.loader.api.SemanticVersion) {
				return remParsed.compareTo(curParsed) > 0;
			}
		} catch (VersionParsingException | NoClassDefFoundError ignored) {
		}
		return compareFallbackSemver(rem, cur) > 0;
	}

	static int compareFallbackSemver(String a, String b) {
		String[] aMainPre = a.split("-", 2);
		String[] bMainPre = b.split("-", 2);

		String[] aParts = aMainPre[0].split("\\.");
		String[] bParts = bMainPre[0].split("\\.");
		int maxLen = Math.max(aParts.length, bParts.length);

		for (int i = 0; i < maxLen; i++) {
			int ai = (i < aParts.length) ? parseLeadingInt(aParts[i]) : 0;
			int bi = (i < bParts.length) ? parseLeadingInt(bParts[i]) : 0;
			if (ai != bi) {
				return Integer.compare(ai, bi);
			}
		}

		// Stable release (no pre-release suffix) is newer than pre-release (e.g. 1.0.0 > 1.0.0-beta.1)
		boolean aHasPre = aMainPre.length > 1 && !aMainPre[1].isBlank();
		boolean bHasPre = bMainPre.length > 1 && !bMainPre[1].isBlank();
		if (!aHasPre && bHasPre) return 1;
		if (aHasPre && !bHasPre) return -1;
		if (aHasPre) {
			return aMainPre[1].compareToIgnoreCase(bMainPre[1]);
		}
		return 0;
	}

	private static int parseLeadingInt(String segment) {
		if (segment == null || segment.isEmpty()) {
			return 0;
		}
		int end = 0;
		while (end < segment.length() && Character.isDigit(segment.charAt(end))) {
			end++;
		}
		if (end == 0) {
			return 0;
		}
		try {
			return Integer.parseInt(segment.substring(0, end));
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	/**
	 * Queries the remote version.json with a strict short timeout (4 seconds by default).
	 * Returns Optional.empty() silently on any offline/DNS/HTTP/JSON error.
	 */
	public static Optional<RemoteVersionInfo> fetchRemoteVersionInfo(String versionUrl, int timeoutSeconds) {
		if (versionUrl == null || versionUrl.isBlank()) {
			return Optional.empty();
		}
		int sec = Math.max(1, Math.min(timeoutSeconds, 15));
		Duration timeout = Duration.ofSeconds(sec);
		try (HttpClient client = HttpClient.newBuilder()
			.followRedirects(HttpClient.Redirect.NORMAL)
			.connectTimeout(timeout)
			.build()) {

			HttpRequest request = HttpRequest.newBuilder()
				.uri(URI.create(versionUrl.trim()))
				.timeout(timeout)
				.header("User-Agent", USER_AGENT)
				.header("Accept", "application/json, text/plain, */*")
				.header("Cache-Control", "no-cache")
				.GET()
				.build();

			HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
			if (response.statusCode() < 200 || response.statusCode() >= 300) {
				return Optional.empty();
			}
			RemoteVersionInfo info = RemoteVersionInfo.parseJson(response.body());
			if (info == null || !info.hasValidMetadata()) {
				return Optional.empty();
			}
			return Optional.of(info);
		} catch (Exception ignored) {
			return Optional.empty();
		}
	}

	/**
	 * Streams the remote .jar into targetTmpFile while reporting live progress (0..100%).
	 */
	public static void downloadFileWithProgress(
		String downloadUrl,
		Path targetTmpFile,
		DownloadProgressListener listener
	) throws IOException, InterruptedException {
		Path parent = targetTmpFile.getParent();
		if (parent != null) {
			Files.createDirectories(parent);
		}
		Files.deleteIfExists(targetTmpFile);

		try (HttpClient client = HttpClient.newBuilder()
			.followRedirects(HttpClient.Redirect.NORMAL)
			.connectTimeout(Duration.ofSeconds(8))
			.build()) {

			HttpRequest request = HttpRequest.newBuilder()
				.uri(URI.create(downloadUrl.trim()))
				.timeout(Duration.ofSeconds(120))
				.header("User-Agent", USER_AGENT)
				.header("Accept", "application/octet-stream, */*")
				.GET()
				.build();

			HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
			if (response.statusCode() < 200 || response.statusCode() >= 300) {
				throw new IOException("HTTP " + response.statusCode() + " lors du téléchargement du .jar");
			}

			long totalBytes = response.headers().firstValueAsLong("Content-Length").orElse(-1L);
			try (InputStream in = response.body();
				 OutputStream out = Files.newOutputStream(targetTmpFile)) {
				byte[] buffer = new byte[32 * 1024];
				long downloaded = 0L;
				int lastReportedPct = -1;
				int read;
				while ((read = in.read(buffer)) != -1) {
					out.write(buffer, 0, read);
					downloaded += read;
					if (listener != null) {
						int pct = (totalBytes > 0)
							? (int) Math.min(100L, (downloaded * 100L) / totalBytes)
							: -1;
						if (pct != lastReportedPct || totalBytes <= 0) {
							lastReportedPct = pct;
							listener.onProgress(downloaded, totalBytes, pct);
						}
					}
				}
				out.flush();
				if (listener != null) {
					listener.onProgress(downloaded, downloaded, 100);
				}
			}
		}
	}

	/**
	 * Computes the lowercase 64-character SHA-256 hex digest of a file.
	 */
	public static String computeSha256Hex(Path file) throws IOException {
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			try (InputStream in = Files.newInputStream(file)) {
				byte[] buf = new byte[64 * 1024];
				int n;
				while ((n = in.read(buf)) != -1) {
					digest.update(buf, 0, n);
				}
			}
			return HexFormat.of().formatHex(digest.digest());
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("SHA-256 unavailable", e);
		}
	}

	/**
	 * Verifies that the downloaded file's SHA-256 matches the expected hash in version.json.
	 */
	public static boolean verifySha256(Path file, String expectedSha256) throws IOException {
		if (expectedSha256 == null || !expectedSha256.trim().matches("(?i)[0-9a-f]{64}")) {
			return false;
		}
		if (!Files.isRegularFile(file)) {
			return false;
		}
		String actual = computeSha256Hex(file);
		return actual.equalsIgnoreCase(expectedSha256.trim());
	}

	/**
	 * Resolves the exact running .jar path of this mod via ModContainer.getOrigin().getPaths().
	 */
	public static Optional<Path> resolveCurrentModJarPath(ModContainer container) {
		if (container == null) {
			return Optional.empty();
		}
		ModOrigin origin = container.getOrigin();
		if (origin.getKind() != ModOrigin.Kind.PATH) {
			return Optional.empty();
		}
		for (Path path : origin.getPaths()) {
			if (path != null && Files.isRegularFile(path)) {
				String fileName = path.getFileName() != null ? path.getFileName().toString() : "";
				if (fileName.toLowerCase(Locale.ROOT).endsWith(".jar")) {
					return Optional.of(path.toAbsolutePath().normalize());
				}
			}
		}
		return Optional.empty();
	}

	/**
	 * Builds the detached OS-specific command that waits ~2 seconds for the JVM to release file locks
	 * and then deletes the old mod .jar:
	 * - Windows:      cmd /c ping 127.0.0.1 -n 3 > nul & del /f /q "<oldJarPath>"
	 * - Linux/macOS:  sh -c 'sleep 2 && rm -f "<oldJarPath>"'
	 */
	public static List<String> buildDetachedJarDeleteCommand(Path oldJarPath, String osName) {
		String absPath = oldJarPath.toAbsolutePath().normalize().toString();
		boolean isWindows = osName != null && osName.toLowerCase(Locale.ROOT).contains("win");
		if (isWindows) {
			String winCmd = "ping 127.0.0.1 -n 3 > nul & del /f /q \"" + absPath + "\"";
			return List.of("cmd", "/c", winCmd);
		} else {
			String escapedUnixPath = absPath
				.replace("\\", "\\\\")
				.replace("\"", "\\\"")
				.replace("$", "\\$")
				.replace("`", "\\`");
			String shCmd = "sleep 2 && rm -f \"" + escapedUnixPath + "\"";
			return List.of("sh", "-c", shCmd);
		}
	}

	/**
	 * Spawns a detached background OS process that waits 2 seconds and deletes oldJarPath once Java exits.
	 */
	public static void spawnDetachedOldJarDeletion(Path oldJarPath) throws IOException {
		if (oldJarPath == null || !Files.isRegularFile(oldJarPath)) {
			return;
		}
		List<String> cmd = buildDetachedJarDeleteCommand(oldJarPath, System.getProperty("os.name", ""));
		new ProcessBuilder(cmd)
			.redirectOutput(ProcessBuilder.Redirect.DISCARD)
			.redirectError(ProcessBuilder.Redirect.DISCARD)
			.start();
	}
}
