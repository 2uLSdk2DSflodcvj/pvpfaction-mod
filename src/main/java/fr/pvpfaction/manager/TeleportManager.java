package fr.pvpfaction.manager;

import fr.pvpfaction.ModContext;
import fr.pvpfaction.config.ModConfig;
import fr.pvpfaction.i18n.I18n;
import fr.pvpfaction.i18n.Lang;
import fr.pvpfaction.model.LocationData;
import fr.pvpfaction.model.PlayerProfile;
import fr.pvpfaction.model.Rank;
import fr.pvpfaction.util.ModUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

public class TeleportManager {
	public record TpaRequest(
		UUID senderUuid,
		String senderName,
		UUID targetUuid,
		boolean tpaHere,
		long expiresAtMs
	) {
	}

	public static class PendingWarmup {
		public final UUID playerUuid;
		public final String label;
		public final double originX;
		public final double originY;
		public final double originZ;
		public final long executeAtMs;
		public final Consumer<ServerPlayer> action;
		public int lastAnnouncedSecond = -1;

		public PendingWarmup(ServerPlayer player, String label, int warmupSeconds, Consumer<ServerPlayer> action) {
			this.playerUuid = player.getUUID();
			this.label = label;
			this.originX = player.getX();
			this.originY = player.getY();
			this.originZ = player.getZ();
			this.executeAtMs = System.currentTimeMillis() + (warmupSeconds * 1000L);
			this.action = action;
		}
	}

	private final ModContext ctx;
	private volatile LocationData spawnLocation;
	private final Map<UUID, TpaRequest> incomingTpaByTarget = new ConcurrentHashMap<>();
	private final Map<UUID, PendingWarmup> activeWarmups = new ConcurrentHashMap<>();

	public TeleportManager(ModContext ctx, LocationData initialSpawn) {
		this.ctx = ctx;
		this.spawnLocation = initialSpawn;
	}

	public LocationData getSpawnLocation(MinecraftServer server) {
		if (spawnLocation != null) {
			return spawnLocation;
		}
		ServerLevel overworld = server.overworld();
		BlockPos shared = overworld.getRespawnData().pos();
		return new LocationData(
			ModUtil.dimensionId(overworld),
			shared.getX() + 0.5,
			shared.getY(),
			shared.getZ() + 0.5,
			overworld.getRespawnData().yaw(),
			0.0F
		);
	}

	public void setSpawnLocation(ServerPlayer admin) {
		LocationData loc = new LocationData(
			ModUtil.dimensionId((ServerLevel) admin.level()),
			admin.getX(),
			admin.getY(),
			admin.getZ(),
			admin.getYRot(),
			admin.getXRot()
		);
		this.spawnLocation = loc;
		ctx.db().saveSpawn(loc);
	}

	public void teleportToSpawnImmediate(ServerPlayer player, MinecraftServer server) {
		LocationData loc = getSpawnLocation(server);
		ServerLevel lvl = ModUtil.findLevel(server, loc.dimension());
		ModUtil.teleportPlayer(player, lvl, loc.x(), loc.y(), loc.z(), loc.yaw(), loc.pitch());
	}

	public void scheduleTeleportWithWarmup(ServerPlayer player, String label, Consumer<ServerPlayer> destinationAction) {
		if (ctx.combat().isInCombat(player.getUUID())) {
			I18n.sendChat(player,
				"§c✖ Impossible de se téléporter en combat !",
				"§c✖ Cannot teleport while in combat!");
			return;
		}
		if (ctx.duels().isInDuel(player.getUUID())) {
			I18n.sendChat(player,
				"§c✖ Impossible de se téléporter pendant un duel !",
				"§c✖ Cannot teleport during a duel!");
			return;
		}
		PlayerProfile profile = ctx.players().getOrCreate(player);
		ModConfig.RankSettings rs = ctx.config().getRankSettings(profile.getRank());
		int warmupSec = Math.max(0, rs.teleportWarmupSeconds);
		if (warmupSec == 0) {
			activeWarmups.remove(player.getUUID());
			destinationAction.accept(player);
			return;
		}
		PendingWarmup warmup = new PendingWarmup(player, label, warmupSec, destinationAction);
		activeWarmups.put(player.getUUID(), warmup);
		I18n.sendChat(player,
			"§e⏳ Téléportation vers §6" + label + " §edans §6" + warmupSec + "s§e. Ne bougez pas !",
			"§e⏳ Teleporting to §6" + label + " §ein §6" + warmupSec + "s§e. Stand still!");
		I18n.sendActionBar(player,
			"§e⏳ Téléportation : §6" + warmupSec + "s §7(immobile)",
			"§e⏳ Teleporting: §6" + warmupSec + "s §7(stand still)");
	}

	public void cancelWarmup(ServerPlayer player, String message) {
		PendingWarmup removed = activeWarmups.remove(player.getUUID());
		if (removed != null && message != null) {
			ModUtil.sendChat(player, message);
			ModUtil.sendActionBar(player, message);
		}
	}

	public void tick(MinecraftServer server) {
		long now = System.currentTimeMillis();
		double maxDistSq = ctx.config().warmupCancelMoveDistance * ctx.config().warmupCancelMoveDistance;

		for (var entry : activeWarmups.entrySet()) {
			UUID uuid = entry.getKey();
			PendingWarmup w = entry.getValue();
			ServerPlayer p = server.getPlayerList().getPlayer(uuid);
			if (p == null) {
				activeWarmups.remove(uuid);
				continue;
			}
			double dx = p.getX() - w.originX;
			double dy = p.getY() - w.originY;
			double dz = p.getZ() - w.originZ;
			if ((dx * dx + dy * dy + dz * dz) > maxDistSq) {
				activeWarmups.remove(uuid);
				I18n.sendChat(p,
					"§c✖ Téléportation annulée : vous avez bougé de plus d'un bloc !",
					"§c✖ Teleport cancelled: you moved more than 1 block!");
				I18n.sendActionBar(p,
					"§c✖ Téléportation annulée (mouvement) !",
					"§c✖ Teleport cancelled (movement)!");
				continue;
			}
			if (ctx.combat().isInCombat(uuid) || ctx.duels().isInDuel(uuid)) {
				activeWarmups.remove(uuid);
				I18n.sendChat(p,
					"§c✖ Téléportation annulée : entrée en combat !",
					"§c✖ Teleport cancelled: entered combat!");
				continue;
			}
			if (now >= w.executeAtMs) {
				activeWarmups.remove(uuid);
				w.action.accept(p);
			} else {
				int sec = (int) Math.ceil((w.executeAtMs - now) / 1000.0);
				if (sec != w.lastAnnouncedSecond) {
					w.lastAnnouncedSecond = sec;
					I18n.sendActionBar(p,
						"§e⏳ Téléportation (" + w.label + ") : §6" + sec + "s",
						"§e⏳ Teleporting (" + w.label + "): §6" + sec + "s");
				}
			}
		}

		for (var entry : incomingTpaByTarget.entrySet()) {
			if (now >= entry.getValue().expiresAtMs()) {
				incomingTpaByTarget.remove(entry.getKey());
			}
		}
	}

	public void sendTpaRequest(ServerPlayer sender, ServerPlayer target, boolean tpaHere) {
		if (sender.getUUID().equals(target.getUUID())) {
			I18n.sendChat(sender,
				"§c✖ Vous ne pouvez pas vous envoyer une demande à vous-même.",
				"§c✖ You cannot send a teleport request to yourself.");
			return;
		}
		if (ctx.combat().isInCombat(sender.getUUID()) || ctx.duels().isInDuel(sender.getUUID())) {
			I18n.sendChat(sender,
				"§c✖ Action impossible en combat ou en duel !",
				"§c✖ Cannot do this while in combat or in a duel!");
			return;
		}
		int exp = ctx.config().tpaExpireSeconds;
		long expires = System.currentTimeMillis() + (exp * 1000L);
		TpaRequest req = new TpaRequest(sender.getUUID(), sender.getScoreboardName(), target.getUUID(), tpaHere, expires);
		incomingTpaByTarget.put(target.getUUID(), req);

		if (tpaHere) {
			I18n.sendChat(sender,
				"§a✔ Demande de §e/tpahere §aenvoyée à §e" + target.getScoreboardName() + " §7(expire dans " + exp + "s).",
				"§a✔ §e/tpahere §arequest sent to §e" + target.getScoreboardName() + " §7(expires in " + exp + "s).");
			I18n.sendChat(target,
				"§6✦ §e" + sender.getScoreboardName() + " §fvous demande de vous téléporter à lui ! Tapez §a/tpaccept §fou §c/tpdeny §7(" + exp + "s).",
				"§6✦ §e" + sender.getScoreboardName() + " §fis asking you to teleport to them! Type §a/tpaccept §for §c/tpdeny §7(" + exp + "s).");
		} else {
			I18n.sendChat(sender,
				"§a✔ Demande de §e/tpa §aenvoyée à §e" + target.getScoreboardName() + " §7(expire dans " + exp + "s).",
				"§a✔ §e/tpa §arequest sent to §e" + target.getScoreboardName() + " §7(expires in " + exp + "s).");
			I18n.sendChat(target,
				"§6✦ §e" + sender.getScoreboardName() + " §fsouhaite se téléporter à vous ! Tapez §a/tpaccept §fou §c/tpdeny §7(" + exp + "s).",
				"§6✦ §e" + sender.getScoreboardName() + " §fwants to teleport to you! Type §a/tpaccept §for §c/tpdeny §7(" + exp + "s).");
		}
	}

	public void acceptTpa(ServerPlayer target, MinecraftServer server) {
		TpaRequest req = incomingTpaByTarget.remove(target.getUUID());
		if (req == null || System.currentTimeMillis() >= req.expiresAtMs()) {
			I18n.sendChat(target,
				"§c✖ Vous n'avez aucune demande de téléportation en attente.",
				"§c✖ You have no pending teleport requests.");
			return;
		}
		ServerPlayer sender = server.getPlayerList().getPlayer(req.senderUuid());
		if (sender == null) {
			I18n.sendChat(target,
				"§c✖ Le joueur §e" + req.senderName() + " §cn'est plus connecté.",
				"§c✖ Player §e" + req.senderName() + " §cis no longer online.");
			return;
		}
		if (ctx.combat().isInCombat(sender.getUUID()) || ctx.combat().isInCombat(target.getUUID())
			|| ctx.duels().isInDuel(sender.getUUID()) || ctx.duels().isInDuel(target.getUUID())) {
			I18n.sendChat(target,
				"§c✖ Téléportation impossible : l'un des joueurs est en combat ou en duel !",
				"§c✖ Teleport failed: one of the players is in combat or in a duel!");
			return;
		}

		I18n.sendChat(target,
			"§a✔ Demande de téléportation de §e" + sender.getScoreboardName() + " §aacceptée.",
			"§a✔ Accepted teleport request from §e" + sender.getScoreboardName() + "§a.");
		I18n.sendChat(sender,
			"§a✔ §e" + target.getScoreboardName() + " §aa accepté votre demande de téléportation !",
			"§a✔ §e" + target.getScoreboardName() + " §aaccepted your teleport request!");

		if (req.tpaHere()) {
			UUID destUuid = sender.getUUID();
			scheduleTeleportWithWarmup(target, sender.getScoreboardName(), p -> {
				ServerPlayer dest = server.getPlayerList().getPlayer(destUuid);
				if (dest != null && !ctx.duels().isInDuel(dest.getUUID())) {
					ServerLevel originLvl = (ServerLevel) p.level();
					double ox = p.getX(), oy = p.getY(), oz = p.getZ();
					ServerLevel destLvl = (ServerLevel) dest.level();
					double dx = dest.getX(), dy = dest.getY(), dz = dest.getZ();
					ctx.tracking().recordTeleportAnomalyIfNatureDestination(originLvl, ox, oy, oz, destLvl, dx, dy, dz);
					ModUtil.teleportPlayer(p, destLvl, dx, dy, dz, dest.getYRot(), dest.getXRot());
					I18n.sendChat(p,
						"§a✔ Téléporté vers §e" + dest.getScoreboardName() + "§a.",
						"§a✔ Teleported to §e" + dest.getScoreboardName() + "§a.");
				}
			});
		} else {
			UUID destUuid = target.getUUID();
			scheduleTeleportWithWarmup(sender, target.getScoreboardName(), p -> {
				ServerPlayer dest = server.getPlayerList().getPlayer(destUuid);
				if (dest != null && !ctx.duels().isInDuel(dest.getUUID())) {
					ServerLevel originLvl = (ServerLevel) p.level();
					double ox = p.getX(), oy = p.getY(), oz = p.getZ();
					ServerLevel destLvl = (ServerLevel) dest.level();
					double dx = dest.getX(), dy = dest.getY(), dz = dest.getZ();
					ctx.tracking().recordTeleportAnomalyIfNatureDestination(originLvl, ox, oy, oz, destLvl, dx, dy, dz);
					ModUtil.teleportPlayer(p, destLvl, dx, dy, dz, dest.getYRot(), dest.getXRot());
					I18n.sendChat(p,
						"§a✔ Téléporté vers §e" + dest.getScoreboardName() + "§a.",
						"§a✔ Teleported to §e" + dest.getScoreboardName() + "§a.");
				}
			});
		}
	}

	public void denyTpa(ServerPlayer target, MinecraftServer server) {
		TpaRequest req = incomingTpaByTarget.remove(target.getUUID());
		if (req == null || System.currentTimeMillis() >= req.expiresAtMs()) {
			I18n.sendChat(target,
				"§c✖ Vous n'avez aucune demande de téléportation en attente.",
				"§c✖ You have no pending teleport requests.");
			return;
		}
		I18n.sendChat(target,
			"§e✖ Vous avez refusé la demande de téléportation de §6" + req.senderName() + "§e.",
			"§e✖ Declined teleport request from §6" + req.senderName() + "§e.");
		ServerPlayer sender = server.getPlayerList().getPlayer(req.senderUuid());
		if (sender != null) {
			I18n.sendChat(sender,
				"§c✖ §e" + target.getScoreboardName() + " §ca refusé votre demande de téléportation.",
				"§c✖ §e" + target.getScoreboardName() + " §cdeclined your teleport request.");
		}
	}

	public void setHome(ServerPlayer player, String rawName) {
		String homeName = (rawName == null || rawName.isBlank()) ? "home" : rawName.trim().toLowerCase();
		if (!homeName.matches("[a-z0-9_-]{1,20}")) {
			I18n.sendChat(player,
				"§c✖ Nom de home invalide (1 à 20 caractères alphanumériques).",
				"§c✖ Invalid home name (1 to 20 alphanumeric characters).");
			return;
		}
		if (!ctx.claims().canSetHomeAt(player)) {
			I18n.sendChat(player,
				"§c✖ Vous ne pouvez pas définir un home dans le territoire d'une autre faction ou une zone serveur !",
				"§c✖ You cannot set a home inside another faction's territory or a server zone!");
			return;
		}
		PlayerProfile profile = ctx.players().getOrCreate(player);
		int maxHomes = ctx.config().getRankSettings(profile.getRank()).maxHomes;
		boolean overwriting = profile.getHomes().containsKey(homeName);
		if (!overwriting && profile.getHomes().size() >= maxHomes) {
			I18n.sendChat(player,
				"§c✖ Limite de homes atteinte (§e" + profile.getHomes().size() + "/" + maxHomes + "§c) pour votre grade " + profile.getRank().getColoredName(Lang.FR) + "§c. Améliorez votre grade via §e/ranks§c !",
				"§c✖ Home limit reached (§e" + profile.getHomes().size() + "/" + maxHomes + "§c) for your " + profile.getRank().getColoredName(Lang.EN) + " §crank. Upgrade via §e/ranks§c!");
			return;
		}
		LocationData loc = new LocationData(
			ModUtil.dimensionId((ServerLevel) player.level()),
			player.getX(),
			player.getY(),
			player.getZ(),
			player.getYRot(),
			player.getXRot()
		);
		profile.getHomes().put(homeName, loc);
		ctx.db().saveHome(player.getUUID(), homeName, loc);
		I18n.sendChat(player,
			"§a✔ Home §e" + homeName + " §adéfini avec succès (§e" + profile.getHomes().size() + "/" + maxHomes + "§a).",
			"§a✔ Home §e" + homeName + " §aset successfully (§e" + profile.getHomes().size() + "/" + maxHomes + "§a).");
	}

	public void teleportHome(ServerPlayer player, String rawName, MinecraftServer server) {
		String homeName = (rawName == null || rawName.isBlank()) ? "home" : rawName.trim().toLowerCase();
		PlayerProfile profile = ctx.players().getOrCreate(player);
		LocationData loc = profile.getHomes().get(homeName);
		if (loc == null) {
			I18n.sendChat(player,
				"§c✖ Le home §e" + homeName + " §cn'existe pas. Utilisez §e/homes§c.",
				"§c✖ Home §e" + homeName + " §cdoes not exist. Use §e/homes§c.");
			return;
		}
		scheduleTeleportWithWarmup(player, "Home " + homeName, p -> {
			ServerLevel originLvl = (ServerLevel) p.level();
			double ox = p.getX(), oy = p.getY(), oz = p.getZ();
			ServerLevel lvl = ModUtil.findLevel(server, loc.dimension());
			ctx.tracking().recordTeleportAnomalyIfNatureDestination(originLvl, ox, oy, oz, lvl, loc.x(), loc.y(), loc.z());
			ModUtil.teleportPlayer(p, lvl, loc.x(), loc.y(), loc.z(), loc.yaw(), loc.pitch());
			I18n.sendChat(p,
				"§a✔ Téléporté au home §e" + homeName + "§a.",
				"§a✔ Teleported to home §e" + homeName + "§a.");
		});
	}

	public void deleteHome(ServerPlayer player, String rawName) {
		String homeName = (rawName == null || rawName.isBlank()) ? "home" : rawName.trim().toLowerCase();
		PlayerProfile profile = ctx.players().getOrCreate(player);
		if (profile.getHomes().remove(homeName) == null) {
			I18n.sendChat(player,
				"§c✖ Le home §e" + homeName + " §cn'existe pas.",
				"§c✖ Home §e" + homeName + " §cdoes not exist.");
			return;
		}
		ctx.db().deleteHome(player.getUUID(), homeName);
		I18n.sendChat(player,
			"§a✔ Home §e" + homeName + " §asupprimé.",
			"§a✔ Home §e" + homeName + " §adeleted.");
	}

	public void listHomes(ServerPlayer player) {
		PlayerProfile profile = ctx.players().getOrCreate(player);
		int maxHomes = ctx.config().getRankSettings(profile.getRank()).maxHomes;
		if (profile.getHomes().isEmpty()) {
			I18n.sendChat(player,
				"§e⌂ Vous n'avez aucun home défini (§70/" + maxHomes + "§e). Utilisez §6/sethome [nom]§e.",
				"§e⌂ You have no homes set (§70/" + maxHomes + "§e). Use §6/sethome [name]§e.");
			return;
		}
		String joined = String.join("§7, §e", profile.getHomes().keySet());
		I18n.sendChat(player,
			"§6⌂ Vos homes (§e" + profile.getHomes().size() + "/" + maxHomes + "§6) : §e" + joined,
			"§6⌂ Your homes (§e" + profile.getHomes().size() + "/" + maxHomes + "§6): §e" + joined);
	}

	public void recordDeathLocation(ServerPlayer player) {
		if (player == null || !(player.level() instanceof ServerLevel level)) {
			return;
		}
		double safeY = Math.max(level.getMinY() + 1.0, player.getY());
		LocationData loc = new LocationData(
			ModUtil.dimensionId(level),
			player.getX(),
			safeY,
			player.getZ(),
			player.getYRot(),
			player.getXRot()
		);
		PlayerProfile profile = ctx.players().getOrCreate(player);
		profile.recordDeath(loc, System.currentTimeMillis());
		ctx.db().savePlayer(profile);
	}

	public void teleportBack(ServerPlayer player, MinecraftServer server) {
		if (!ctx.ranks().requireRank(player, Rank.PHILOSOPHE)) {
			return;
		}
		PlayerProfile profile = ctx.players().getOrCreate(player);
		LocationData loc = profile.getLastDeathLocation();
		long deathMs = profile.getLastDeathEpochMs();
		if (loc == null || deathMs <= 0L) {
			I18n.sendChat(player,
				"§c✖ Vous n'avez aucun lieu de mort récent enregistré.",
				"§c✖ You have no recent death location recorded.");
			return;
		}
		int maxSec = ctx.config().backMaxSecondsAfterDeath;
		long now = System.currentTimeMillis();
		if (!profile.isBackAvailable(now, maxSec)) {
			int maxMin = Math.max(1, maxSec / 60);
			I18n.sendChat(player,
				"§c✖ Votre dernier lieu de mort a expiré (délai maximum de §e" + maxMin + " min §caprès la mort dépassé).",
				"§c✖ Your last death location has expired (maximum §e" + maxMin + " min §climit after death exceeded).");
			return;
		}

		String label = I18n.pick(player, "Lieu de mort", "Death location");
		scheduleTeleportWithWarmup(player, label, p -> {
			long execNow = System.currentTimeMillis();
			LocationData currentLoc = profile.getLastDeathLocation();
			if (currentLoc == null || !profile.isBackAvailable(execNow, maxSec)) {
				int maxMin = Math.max(1, maxSec / 60);
				I18n.sendChat(p,
					"§c✖ Votre dernier lieu de mort a expiré (délai maximum de §e" + maxMin + " min §caprès la mort dépassé).",
					"§c✖ Your last death location has expired (maximum §e" + maxMin + " min §climit after death exceeded).");
				return;
			}
			ServerLevel originLvl = (ServerLevel) p.level();
			double ox = p.getX(), oy = p.getY(), oz = p.getZ();
			ServerLevel destLvl = ModUtil.findLevel(server, currentLoc.dimension());
			ctx.tracking().recordTeleportAnomalyIfNatureDestination(
				originLvl, ox, oy, oz,
				destLvl, currentLoc.x(), currentLoc.y(), currentLoc.z()
			);
			ModUtil.teleportPlayer(p, destLvl, currentLoc.x(), currentLoc.y(), currentLoc.z(), currentLoc.yaw(), currentLoc.pitch());
			if (ctx.config().backConsumeOnUse) {
				profile.clearLastDeath();
				ctx.db().savePlayer(profile);
				I18n.sendChat(p,
					"§a✔ Téléporté à votre dernier lieu de mort !",
					"§a✔ Teleported to your last death location!");
			} else {
				int remSec = profile.getRemainingBackSeconds(execNow, maxSec);
				String remFmt = formatDurationShort(remSec);
				I18n.sendChat(p,
					"§a✔ Téléporté à votre dernier lieu de mort ! §7(Disponible encore §e" + remFmt + "§7)",
					"§a✔ Teleported to your last death location! §7(Available for §e" + remFmt + "§7)");
			}
		});
	}

	private static String formatDurationShort(int totalSeconds) {
		int mins = totalSeconds / 60;
		int secs = totalSeconds % 60;
		if (mins > 0) {
			return mins + "m " + secs + "s";
		}
		return secs + "s";
	}
}
