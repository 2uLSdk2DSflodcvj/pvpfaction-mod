package fr.pvpfaction.manager;

import fr.pvpfaction.ModContext;
import fr.pvpfaction.i18n.I18n;
import fr.pvpfaction.i18n.Lang;
import fr.pvpfaction.logic.ClaimPricing;
import fr.pvpfaction.model.Faction;
import fr.pvpfaction.model.PlayerProfile;
import fr.pvpfaction.model.RelationType;
import fr.pvpfaction.network.PvpNetworking;
import fr.pvpfaction.util.ModUtil;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class ScoreboardManager {
	private final ModContext ctx;
	private final Map<UUID, PvpNetworking.ScoreboardSyncPayload> lastSentByPlayer = new ConcurrentHashMap<>();
	private final Map<UUID, Long> lastChunkPosHash = new ConcurrentHashMap<>();
	private int periodicCounter = 0;

	public ScoreboardManager(ModContext ctx) {
		this.ctx = ctx;
	}

	public void clearPlayer(UUID uuid) {
		lastSentByPlayer.remove(uuid);
		lastChunkPosHash.remove(uuid);
	}

	public void toggleScoreboard(ServerPlayer player) {
		PlayerProfile profile = ctx.players().getOrCreate(player);
		boolean next = !profile.isScoreboardEnabled();
		profile.setScoreboardEnabled(next);
		ctx.db().savePlayer(profile);
		forceSyncPlayer(player, player.level().getServer());
		if (next) {
			I18n.sendChat(player,
				"§a✔ Scoreboard latéral activé.",
				"§a✔ Sidebar scoreboard enabled.");
		} else {
			I18n.sendChat(player,
				"§e✖ Scoreboard latéral masqué. Tapez §6/sb §epour le réafficher.",
				"§e✖ Sidebar scoreboard hidden. Type §6/sb §eto show it again.");
		}
	}

	public void forceSyncPlayer(ServerPlayer player, MinecraftServer server) {
		if (server == null || !ServerPlayNetworking.canSend(player, PvpNetworking.ScoreboardSyncPayload.TYPE)) {
			return;
		}
		PvpNetworking.ScoreboardSyncPayload payload = buildPayload(player, server);
		lastSentByPlayer.put(player.getUUID(), payload);
		ServerPlayNetworking.send(player, payload);
	}

	public void tick(MinecraftServer server) {
		periodicCounter++;
		boolean fullCheck = (periodicCounter >= 10);
		if (fullCheck) {
			periodicCounter = 0;
		}

		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (!ServerPlayNetworking.canSend(player, PvpNetworking.ScoreboardSyncPayload.TYPE)) {
				continue;
			}
			BlockPos pos = player.blockPosition();
			long chunkHash = (((long) (pos.getX() >> 4)) << 32) ^ ((pos.getZ() >> 4) & 0xFFFFFFFFL) ^ ((long) player.level().dimension().hashCode() << 16);
			Long prevChunk = lastChunkPosHash.put(player.getUUID(), chunkHash);
			boolean chunkChanged = (prevChunk == null || !prevChunk.equals(chunkHash));

			if (chunkChanged || fullCheck) {
				PvpNetworking.ScoreboardSyncPayload current = buildPayload(player, server);
				PvpNetworking.ScoreboardSyncPayload prevSent = lastSentByPlayer.get(player.getUUID());
				if (!current.equals(prevSent)) {
					lastSentByPlayer.put(player.getUUID(), current);
					ServerPlayNetworking.send(player, current);
				}
			}
		}
	}

	public PvpNetworking.ScoreboardSyncPayload buildPayload(ServerPlayer player, MinecraftServer server) {
		PlayerProfile profile = ctx.players().getOrCreate(player);
		if (!profile.isScoreboardEnabled()) {
			return new PvpNetworking.ScoreboardSyncPayload(false, ctx.config().scoreboardTitle, List.of());
		}

		Lang lang = I18n.langOf(player);
		boolean en = (lang == Lang.EN);
		int maxPlayerPower = ctx.config().playerMaxPower;
		Faction ownFaction = ctx.factions().getPlayerFaction(player.getUUID());

		String factionNameLine;
		String connectedLine;
		String factionPowerLine;
		String claimsLine;

		if (ownFaction == null) {
			factionNameLine = en ? "§7Faction: §8None" : "§7Faction : §8Aucune";
			connectedLine = en ? "§7Online: §80 / 0" : "§7Connectés : §80 / 0";
			factionPowerLine = en ? "§7Faction Power: §80 / 0" : "§7Power Faction : §80 / 0";
			claimsLine = en ? "§7Claims: §80 / 0" : "§7Claims : §80 / 0";
		} else {
			int online = ctx.factions().getOnlineMemberCount(ownFaction, server);
			int totalMembers = ownFaction.getMembers().size();
			int curFacPower = ctx.factions().getTotalFactionPower(ownFaction);
			int maxFacPower = ctx.factions().getMaxFactionPower(ownFaction);
			int ownedClaims = ctx.claims().countFactionClaims(ownFaction.getId());
			int maxClaims = ClaimPricing.calculateMaxClaimsFromPower(curFacPower, ctx.config());

			factionNameLine = (en ? "§7Faction: " : "§7Faction : ") + ownFaction.getColorCode() + ownFaction.getName();
			connectedLine = (en ? "§7Online: §a" : "§7Connectés : §a") + online + " §7/ §f" + totalMembers + " §8(max " + ownFaction.getMaxMembersAllowed() + ")";
			factionPowerLine = (en ? "§7Faction Power: §b" : "§7Power Faction : §b") + curFacPower + " §7/ §f" + maxFacPower;
			claimsLine = (en ? "§7Claims: §e" : "§7Claims : §e") + ownedClaims + " §7/ §f" + maxClaims;
		}

		String zoneFormatted = formatZoneForViewer(player, ownFaction, lang);

		List<String> lines = new ArrayList<>(14);
		lines.add("§8§m                    ");
		lines.add(en ? "§f§lProfile" : "§f§lProfil");
		lines.add((en ? " §7Rank: " : " §7Grade : ") + profile.getRank().getColoredName(lang));
		lines.add((en ? " §7Money: §a" : " §7Argent : §a") + ModUtil.formatMoney(profile.getBalance()));
		lines.add((en ? " §7Glory: §e" : " §7Gloire : §e") + profile.getGlory());
		lines.add((en ? " §7Power: §b" : " §7Power : §b") + profile.getPower() + " §7/ §f" + maxPlayerPower);
		lines.add("");
		lines.add("§f§lFaction");
		lines.add(" " + factionNameLine);
		lines.add(" " + connectedLine);
		lines.add(" " + factionPowerLine);
		lines.add(" " + claimsLine);
		lines.add("");
		lines.add((en ? "§7Zone: " : "§7Zone : ") + zoneFormatted);

		return new PvpNetworking.ScoreboardSyncPayload(true, ctx.config().scoreboardTitle, lines);
	}

	public String formatZoneForViewer(ServerPlayer viewer, Faction viewerFaction) {
		return formatZoneForViewer(viewer, viewerFaction, I18n.langOf(viewer));
	}

	public String formatZoneForViewer(ServerPlayer viewer, Faction viewerFaction, Lang lang) {
		boolean en = (lang == Lang.EN);
		ClaimManager.ResolvedZone zone = ctx.claims().resolveZoneAt((ServerLevel) viewer.level(), viewer.blockPosition());
		return switch (zone.zoneType()) {
			case WILDERNESS -> en ? "§aWilderness" : "§aNature";
			case SAFEZONE -> en ? "§6Server (SafeZone)" : "§6Serveur (SafeZone)";
			case WARZONE -> "§4WarZone";
			case FACTION -> {
				Faction owner = ctx.factions().getFactionById(zone.factionId());
				String ownerName = owner != null ? owner.getName() : "Faction";
				if (viewerFaction != null && viewerFaction.getId().equals(zone.factionId())) {
					yield "§a" + ownerName;
				}
				if (viewerFaction != null) {
					RelationType rel = ctx.factions().getRelation(viewerFaction.getId(), zone.factionId());
					yield switch (rel) {
						case ALLY -> "§d" + ownerName;
						case ENEMY -> "§c" + ownerName;
						case NEUTRAL -> "§e" + ownerName;
					};
				}
				yield "§e" + ownerName;
			}
		};
	}
}
