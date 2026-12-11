package fr.pvpfaction.updater;

import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Optional;

/**
 * Fabric PreLaunchEntrypoint executing strictly on the CLIENT before any Minecraft classes are loaded:
 * 1. Reads/creates config/pvpfaction_updater.json ("auto_update": true, "version_url": "...").
 * 2. Queries remote version.json with a short 4s timeout (silently ignored when offline/unreachable).
 * 3. Compares remote "version" against current mod version from FabricLoader.
 * 4. If newer: opens a dark Swing progress window, downloads mods/pvpfaction-<ver>.jar.tmp,
 *    verifies SHA-256, renames to pvpfaction-<ver>.jar, spawns detached OS-specific deletion
 *    of the running old .jar, and closes cleanly via System.exit(0) after 3 seconds.
 */
public class PvpFactionPreLaunch implements PreLaunchEntrypoint {
	private static final Logger LOGGER = LoggerFactory.getLogger("pvpfaction-updater");

	@Override
	public void onPreLaunch() {
		FabricLoader loader = FabricLoader.getInstance();

		// Strictly client-side only — automatically disabled on dedicated servers!
		if (loader.getEnvironmentType() != EnvType.CLIENT) {
			return;
		}

		try {
			Path configFile = loader.getConfigDir().resolve(ModUpdaterCore.MOD_ID + "_updater.json");
			UpdaterConfig config = UpdaterConfig.loadOrCreate(configFile);
			if (!config.autoUpdate || config.versionUrl == null || config.versionUrl.isBlank()) {
				return;
			}

			Optional<ModContainer> containerOpt = loader.getModContainer(ModUpdaterCore.MOD_ID);
			if (containerOpt.isEmpty()) {
				return;
			}
			ModContainer container = containerOpt.get();
			String currentVersion = ModUpdaterCore.normalizeVersionString(
				container.getMetadata().getVersion().getFriendlyString()
			);
			String modTitle = container.getMetadata().getName();

			// Fast HTTP check (4s timeout) — silently returns empty if offline or unreachable
			Optional<RemoteVersionInfo> remoteOpt = ModUpdaterCore.fetchRemoteVersionInfo(
				config.versionUrl,
				config.getEffectiveTimeoutSeconds()
			);
			if (remoteOpt.isEmpty()) {
				return;
			}

			RemoteVersionInfo remote = remoteOpt.get();
			if (!ModUpdaterCore.isRemoteVersionNewer(currentVersion, remote.version())) {
				return;
			}

			String safeNewVersion = ModUpdaterCore.sanitizeVersionForFilename(remote.version());
			LOGGER.info("[Auto-Updater] Nouvelle version disponible : v{} -> v{}", currentVersion, safeNewVersion);

			// Determine target mods/ directory (prefer parent directory of running mod .jar if inside a mods folder, else <gameDir>/mods)
			Optional<Path> runningJarOpt = ModUpdaterCore.resolveCurrentModJarPath(container);
			Path modsDir = loader.getGameDir().resolve("mods");
			if (runningJarOpt.isPresent() && runningJarOpt.get().getParent() != null) {
				modsDir = runningJarOpt.get().getParent();
			}
			Files.createDirectories(modsDir);

			Path tmpJarPath = modsDir.resolve(ModUpdaterCore.MOD_ID + "-" + safeNewVersion + ".jar.tmp");
			Path finalJarPath = modsDir.resolve(ModUpdaterCore.MOD_ID + "-" + safeNewVersion + ".jar");

			UpdaterSwingDialog dialog = UpdaterSwingDialog.tryOpen(
				modTitle,
				currentVersion,
				safeNewVersion,
				remote.changelog()
			);

			// 1. Stream download to mods/<modid>-<new_version>.jar.tmp
			try {
				ModUpdaterCore.downloadFileWithProgress(remote.downloadUrl(), tmpJarPath, (bytesRead, totalBytes, pct) -> {
					if (dialog != null) {
						dialog.updateProgress(bytesRead, totalBytes, pct);
					}
				});
			} catch (Exception downloadEx) {
				Files.deleteIfExists(tmpJarPath);
				LOGGER.warn("[Auto-Updater] Échec du téléchargement de la mise à jour : {}", downloadEx.getMessage());
				if (dialog != null) {
					dialog.showErrorAndContinueGame(
						"Échec du téléchargement (" + downloadEx.getMessage() + "). Démarrage sur la version v" + currentVersion + "."
					);
				}
				return;
			}

			// 2. Strict SHA-256 Integrity Check
			if (dialog != null) {
				dialog.setStatus("Vérification de l'empreinte de sécurité SHA-256...");
			}
			boolean hashValid = ModUpdaterCore.verifySha256(tmpJarPath, remote.sha256());
			if (!hashValid) {
				Files.deleteIfExists(tmpJarPath);
				LOGGER.error("[Auto-Updater] Empreinte SHA-256 invalide pour {}. Fichier temporaire supprimé.", tmpJarPath.getFileName());
				if (dialog != null) {
					dialog.showErrorAndContinueGame(
						"Erreur de sécurité : l'empreinte SHA-256 du fichier téléchargé ne correspond pas à version.json. "
							+ "Le fichier temporaire a été supprimé et le jeu va démarrer sur la version v" + currentVersion + "."
					);
				}
				return;
			}

			// 3. Atomic/clean rename <modid>-<new_version>.jar.tmp -> <modid>-<new_version>.jar
			Files.move(tmpJarPath, finalJarPath, StandardCopyOption.REPLACE_EXISTING);
			LOGGER.info("[Auto-Updater] Nouveau JAR validé et installé : {}", finalJarPath);

			// 4. Spawn detached OS-specific process to delete the old locked .jar 2s after Java exits
			if (runningJarOpt.isPresent()) {
				Path oldJarPath = runningJarOpt.get().toAbsolutePath().normalize();
				Path normalizedNewJar = finalJarPath.toAbsolutePath().normalize();
				if (!oldJarPath.equals(normalizedNewJar)) {
					ModUpdaterCore.spawnDetachedOldJarDeletion(oldJarPath);
					LOGGER.info("[Auto-Updater] Suppression différée programmée pour l'ancien JAR : {}", oldJarPath);
				}
			}

			// 5. Notify player in Swing window and exit cleanly after 3 seconds via System.exit(0)
			if (dialog != null) {
				dialog.showSuccessAndExit(safeNewVersion);
			} else {
				LOGGER.info("[Auto-Updater] Mise à jour v{} installée ! Relancez Minecraft depuis votre launcher.", safeNewVersion);
				System.exit(0);
			}
		} catch (Throwable t) {
			// Never crash or prevent Minecraft from starting on unexpected updater failure
			LOGGER.warn("[Auto-Updater] Vérification ignorée suite à une erreur non bloquante : {}", t.getMessage());
		}
	}
}
