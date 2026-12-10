package fr.pvpfaction.manager;

import fr.pvpfaction.ModContext;
import fr.pvpfaction.i18n.I18n;
import fr.pvpfaction.i18n.Lang;
import fr.pvpfaction.logic.ClaimPricing;
import fr.pvpfaction.model.AdminRegion;
import fr.pvpfaction.model.ClaimEntry;
import fr.pvpfaction.model.ClaimKey;
import fr.pvpfaction.model.Faction;
import fr.pvpfaction.model.FactionRole;
import fr.pvpfaction.model.PlayerProfile;
import fr.pvpfaction.model.RelationType;
import fr.pvpfaction.model.ZoneType;
import fr.pvpfaction.util.ModUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

public class ClaimManager {
	public record ResolvedZone(ZoneType zoneType, String factionId) {
	}

	private final ModContext ctx;
	private final Map<ClaimKey, ClaimEntry> chunkClaims = new ConcurrentHashMap<>();
	private final List<AdminRegion> adminRegions = new CopyOnWriteArrayList<>();
	private final Map<ClaimKey, Long> forceUnclaimLocks = new ConcurrentHashMap<>();
	private final Map<UUID, String> lastPlayerZoneKey = new ConcurrentHashMap<>();
	private final Map<UUID, BlockPos> adminPos1 = new ConcurrentHashMap<>();
	private final Map<UUID, BlockPos> adminPos2 = new ConcurrentHashMap<>();
	private final Map<UUID, Long> activeSeeChunksUntilMs = new ConcurrentHashMap<>();
	private int seeChunksTickCounter = 0;
	private int passiveBuffTickCounter = 0;

	public ClaimManager(
		ModContext ctx,
		Map<ClaimKey, ClaimEntry> initialClaims,
		List<AdminRegion> initialRegions,
		Map<ClaimKey, Long> initialLocks
	) {
		this.ctx = ctx;
		this.chunkClaims.putAll(initialClaims);
		this.adminRegions.addAll(initialRegions);
		this.forceUnclaimLocks.putAll(initialLocks);
	}

	public ResolvedZone resolveZoneAt(String dimension, int blockX, int blockY, int blockZ) {
		for (AdminRegion region : adminRegions) {
			if (region.contains(dimension, blockX, blockY, blockZ)) {
				return new ResolvedZone(region.zoneType(), null);
			}
		}
		ClaimKey key = new ClaimKey(dimension, blockX >> 4, blockZ >> 4);
		ClaimEntry entry = chunkClaims.get(key);
		if (entry != null) {
			return new ResolvedZone(entry.zoneType(), entry.factionId());
		}
		return new ResolvedZone(ZoneType.WILDERNESS, null);
	}

	public ResolvedZone resolveZoneAt(ServerLevel level, BlockPos pos) {
		return resolveZoneAt(ModUtil.dimensionId(level), pos.getX(), pos.getY(), pos.getZ());
	}

	public boolean isInSafeZone(ServerPlayer player) {
		return resolveZoneAt((ServerLevel) player.level(), player.blockPosition()).zoneType() == ZoneType.SAFEZONE;
	}

	public boolean isChunkOwnedByFaction(ServerPlayer player, String factionId) {
		ClaimKey key = new ClaimKey(ModUtil.dimensionId((ServerLevel) player.level()), player.blockPosition().getX() >> 4, player.blockPosition().getZ() >> 4);
		ClaimEntry entry = chunkClaims.get(key);
		return entry != null && entry.zoneType() == ZoneType.FACTION && factionId.equals(entry.factionId());
	}

	public boolean canSetHomeAt(ServerPlayer player) {
		ResolvedZone zone = resolveZoneAt((ServerLevel) player.level(), player.blockPosition());
		if (zone.zoneType() == ZoneType.WILDERNESS) {
			return true;
		}
		if (zone.zoneType() == ZoneType.FACTION) {
			Faction own = ctx.factions().getPlayerFaction(player.getUUID());
			return own != null && own.getId().equals(zone.factionId());
		}
		return false;
	}

	public int countFactionClaims(String factionId) {
		int count = 0;
		for (ClaimEntry e : chunkClaims.values()) {
			if (e.zoneType() == ZoneType.FACTION && factionId.equals(e.factionId())) {
				count++;
			}
		}
		return count;
	}

	public void removeAllClaimsOfFactionInMemory(String factionId) {
		chunkClaims.entrySet().removeIf(e -> e.getValue().zoneType() == ZoneType.FACTION && factionId.equals(e.getValue().factionId()));
	}

	public boolean canPlayerModifyOrInteractBlock(ServerPlayer player, ServerLevel level, BlockPos pos, boolean sendFeedback) {
		if (ctx.duels().isInDuel(player.getUUID())) {
			if (sendFeedback) {
				I18n.sendActionBar(player,
					"§c✖ Interaction avec les blocs interdite pendant un duel !",
					"§c✖ Block interaction is forbidden during a duel!");
			}
			return false;
		}
		if (player.isCreative() && player.permissions().hasPermission(Permissions.COMMANDS_OWNER)) {
			return true;
		}

		ResolvedZone zone = resolveZoneAt(level, pos);
		switch (zone.zoneType()) {
			case WILDERNESS -> {
				return true;
			}
			case SAFEZONE -> {
				if (sendFeedback) {
					I18n.sendActionBar(player,
						"§c✖ Zone protégée (SafeZone) !",
						"§c✖ Protected area (SafeZone)!");
				}
				return false;
			}
			case WARZONE -> {
				if (sendFeedback) {
					I18n.sendActionBar(player,
						"§c✖ Zone protégée (WarZone) !",
						"§c✖ Protected area (WarZone)!");
				}
				return false;
			}
			case FACTION -> {
				Faction owner = ctx.factions().getFactionById(zone.factionId());
				if (owner == null) {
					return true;
				}
				Faction playerFaction = ctx.factions().getPlayerFaction(player.getUUID());
				if (playerFaction == null || !playerFaction.getId().equals(owner.getId())) {
					if (sendFeedback) {
						I18n.sendActionBar(player,
							"§c✖ Ce territoire appartient à la faction §e" + owner.getName() + "§c !",
							"§c✖ This territory belongs to faction §e" + owner.getName() + "§c!");
					}
					return false;
				}
				FactionRole role = owner.getRole(player.getUUID());
				if (role == null || !role.canBuildInClaim()) {
					if (sendFeedback) {
						I18n.sendActionBar(player,
							"§c✖ Les Recrues ne peuvent ni construire ni ouvrir de conteneurs dans les claims !",
							"§c✖ Recruits cannot build or open containers inside claims!");
					}
					return false;
				}
				return true;
			}
		}
		return true;
	}

	public boolean isBlockProtectedFromExplosion(ServerLevel level, BlockPos pos) {
		ResolvedZone zone = resolveZoneAt(level, pos);
		return zone.zoneType() != ZoneType.WILDERNESS;
	}

	public void claimCurrentChunk(ServerPlayer player) {
		Faction f = ctx.factions().getPlayerFaction(player.getUUID());
		if (f == null) {
			I18n.sendChat(player,
				"§c✖ Vous devez appartenir à une faction pour revendiquer un territoire.",
				"§c✖ You must belong to a faction to claim territory.");
			return;
		}
		FactionRole role = f.getRole(player.getUUID());
		if (role == null || !role.canManageClaims()) {
			I18n.sendChat(player,
				"§c✖ Seuls le Chef et les Officiers peuvent revendiquer des chunks (§e/f claim§c).",
				"§c✖ Only the Leader and Officers can claim chunks (§e/f claim§c).");
			return;
		}

		String dim = ModUtil.dimensionId((ServerLevel) player.level());
		int cx = player.blockPosition().getX() >> 4;
		int cz = player.blockPosition().getZ() >> 4;
		ClaimKey key = new ClaimKey(dim, cx, cz);

		Long lockUntil = forceUnclaimLocks.get(key);
		if (lockUntil != null) {
			long remMs = lockUntil - System.currentTimeMillis();
			if (remMs > 0) {
				long min = remMs / 60_000L;
				long sec = (remMs % 60_000L) / 1000L;
				I18n.sendChat(player,
					"§c✖ Ce chunk a subi un Force Unclaim récemment ! Il est verrouillé contre tout re-claim pendant encore §e" + min + "m " + sec + "s§c.",
					"§c✖ This chunk was Force-Unclaimed recently! It is locked against re-claiming for §e" + min + "m " + sec + "s§c.");
				return;
			} else {
				forceUnclaimLocks.remove(key);
			}
		}

		ClaimEntry existing = chunkClaims.get(key);
		if (existing != null) {
			I18n.sendChat(player,
				"§c✖ Ce chunk est déjà revendiqué !",
				"§c✖ This chunk is already claimed!");
			return;
		}
		Lang lang = I18n.langOf(player);
		for (AdminRegion r : adminRegions) {
			if (r.intersectsChunk(dim, cx, cz)) {
				I18n.sendChat(player,
					"§c✖ Impossible de revendiquer un chunk chevauchant une zone serveur (" + r.zoneType().getLabel(Lang.FR) + ") !",
					"§c✖ Cannot claim a chunk overlapping a server zone (" + r.zoneType().getLabel(Lang.EN) + ")!");
				return;
			}
		}

		int ownedCount = countFactionClaims(f.getId());
		int factionPower = ctx.factions().getTotalFactionPower(f);
		int maxClaims = ClaimPricing.calculateMaxClaimsFromPower(factionPower, ctx.config());
		if (ownedCount >= maxClaims) {
			I18n.sendChat(player,
				"§c✖ Capacité maximale de claims atteinte (§e" + ownedCount + "/" + maxClaims
					+ "§c, Power Faction : §b" + factionPower + "/" + ctx.factions().getMaxFactionPower(f) + "§c) !",
				"§c✖ Max claim capacity reached (§e" + ownedCount + "/" + maxClaims
					+ "§c, Faction Power: §b" + factionPower + "/" + ctx.factions().getMaxFactionPower(f) + "§c)!");
			return;
		}

		double cost = ClaimPricing.calculateNextClaimPrice(ownedCount, ctx.config());
		PlayerProfile profile = ctx.players().getOrCreate(player);

		boolean paidFromFaction = false;
		if (f.getBalance() + 1e-6 >= cost) {
			f.withdraw(cost);
			ctx.db().saveFaction(f);
			paidFromFaction = true;
		} else if (profile.getBalance() + 1e-6 >= cost) {
			profile.withdrawBalance(cost);
			ctx.db().savePlayer(profile);
		} else {
			I18n.sendChat(player,
				"§c✖ Fonds insuffisants ! Ce claim coûte §e" + ModUtil.formatMoney(cost) + " §c(ni la trésorerie de faction ni votre solde personnel ne suffisent).",
				"§c✖ Insufficient funds! This claim costs §e" + ModUtil.formatMoney(cost) + " §c(neither faction treasury nor your personal balance is enough).");
			return;
		}

		ClaimEntry newClaim = new ClaimEntry(key, ZoneType.FACTION, f.getId());
		chunkClaims.put(key, newClaim);
		ctx.db().saveClaim(newClaim);

		String srcFr = paidFromFaction ? "trésorerie de faction" : "votre solde personnel";
		String srcEn = paidFromFaction ? "faction treasury" : "your personal balance";
		I18n.sendChat(player,
			"§a✔ Chunk §e[" + cx + ", " + cz + "] §arevendiqué pour §6" + ModUtil.formatMoney(cost) + " §7(débité via " + srcFr + ", §b" + (ownedCount + 1) + "/" + maxClaims + "§7).",
			"§a✔ Chunk §e[" + cx + ", " + cz + "] §aclaimed for §6" + ModUtil.formatMoney(cost) + " §7(paid via " + srcEn + ", §b" + (ownedCount + 1) + "/" + maxClaims + "§7).");
	}

	public void unclaimCurrentChunk(ServerPlayer player) {
		Faction f = ctx.factions().getPlayerFaction(player.getUUID());
		if (f == null || !f.getRole(player.getUUID()).canManageClaims()) {
			I18n.sendChat(player,
				"§c✖ Seuls le Chef et les Officiers peuvent libérer un chunk.",
				"§c✖ Only the Leader and Officers can unclaim a chunk.");
			return;
		}
		ClaimKey key = new ClaimKey(ModUtil.dimensionId((ServerLevel) player.level()), player.blockPosition().getX() >> 4, player.blockPosition().getZ() >> 4);
		ClaimEntry entry = chunkClaims.get(key);
		if (entry == null || entry.zoneType() != ZoneType.FACTION || !f.getId().equals(entry.factionId())) {
			I18n.sendChat(player,
				"§c✖ Ce chunk n'appartient pas à votre faction.",
				"§c✖ This chunk does not belong to your faction.");
			return;
		}

		chunkClaims.remove(key);
		ctx.db().deleteClaim(key);

		double refund = ClaimPricing.calculateUnclaimRefund(ctx.config());
		f.deposit(refund);
		ctx.db().saveFaction(f);

		I18n.sendChat(player,
			"§a✔ Chunk §e[" + key.chunkX() + ", " + key.chunkZ() + "] §alibéré ! §6" + ModUtil.formatMoney(refund) + " §aont été remboursés dans la trésorerie de faction.",
			"§a✔ Chunk §e[" + key.chunkX() + ", " + key.chunkZ() + "] §aunclaimed! §6" + ModUtil.formatMoney(refund) + " §arefunded to the faction treasury.");
	}

	public void forceUnclaimCurrentChunk(ServerPlayer player, MinecraftServer server) {
		if (ctx.combat().isInCombat(player.getUUID()) || ctx.duels().isInDuel(player.getUUID())) {
			I18n.sendChat(player,
				"§c✖ Impossible d'utiliser /f forceunclaim en combat ou en duel !",
				"§c✖ Cannot use /f forceunclaim while in combat or in a duel!");
			return;
		}
		ClaimKey key = new ClaimKey(ModUtil.dimensionId((ServerLevel) player.level()), player.blockPosition().getX() >> 4, player.blockPosition().getZ() >> 4);
		ClaimEntry entry = chunkClaims.get(key);
		if (entry == null || entry.zoneType() != ZoneType.FACTION || entry.factionId() == null) {
			I18n.sendChat(player,
				"§c✖ Vous ne vous trouvez pas sur le chunk revendiqué d'une faction adverse.",
				"§c✖ You are not standing inside an enemy faction's claimed chunk.");
			return;
		}

		Faction targetFaction = ctx.factions().getFactionById(entry.factionId());
		if (targetFaction == null) {
			chunkClaims.remove(key);
			ctx.db().deleteClaim(key);
			return;
		}

		Faction ownFaction = ctx.factions().getPlayerFaction(player.getUUID());
		if (ownFaction != null && ownFaction.getId().equals(targetFaction.getId())) {
			I18n.sendChat(player,
				"§c✖ Ce chunk appartient à votre propre faction ! Utilisez §e/f unclaim§c.",
				"§c✖ This chunk belongs to your own faction! Use §e/f unclaim§c.");
			return;
		}
		if (ownFaction != null && ctx.factions().getRelation(ownFaction.getId(), targetFaction.getId()) == RelationType.ALLY) {
			I18n.sendChat(player,
				"§c✖ Impossible de Force Unclaim le territoire d'une faction alliée !",
				"§c✖ Cannot Force-Unclaim an allied faction's territory!");
			return;
		}

		PlayerProfile actorProfile = ctx.players().getOrCreate(player);
		PlayerProfile targetLeaderProfile = ctx.players().getByUuid(targetFaction.getLeaderUuid());
		int targetLeaderGlory = targetLeaderProfile != null ? targetLeaderProfile.getGlory() : ctx.config().startingGlory;

		if (actorProfile.getGlory() <= targetLeaderGlory) {
			I18n.sendChat(player,
				"§c✖ Condition non remplie : vous devez avoir §lstrictement plus de Gloire§r§c que le Chef de §e" + targetFaction.getName()
					+ " §c(Votre Gloire : §e" + actorProfile.getGlory() + " §c| Gloire du Chef : §e" + targetLeaderGlory + "§c) !",
				"§c✖ Requirement not met: you must have §lstrictly more Glory§r§c than §e" + targetFaction.getName() + "'s §cLeader"
					+ " (Your Glory: §e" + actorProfile.getGlory() + " §c| Leader's Glory: §e" + targetLeaderGlory + "§c)!");
			return;
		}

		if (!ctx.factions().hasKilledMemberOfFaction(player.getUUID(), targetFaction)) {
			I18n.sendChat(player,
				"§c✖ Condition non remplie : vous devez avoir §ldéjà éliminé au moins un membre§r§c de la faction §e" + targetFaction.getName() + " §cen PvP ouvert !",
				"§c✖ Requirement not met: you must have §lkilled at least one member§r§c of faction §e" + targetFaction.getName() + " §cin open PvP!");
			return;
		}

		boolean isEnemy = ctx.factions().isTargetEnemyFaction(player.getUUID(), targetFaction);
		int defenseTier = targetFaction.getClaimDefenseTier();
		double cost = ClaimPricing.calculateForceUnclaimCost(isEnemy, defenseTier, ctx.config());
		if (!actorProfile.withdrawBalance(cost)) {
			int defPct = (int) Math.round(targetFaction.getClaimDefenseExtraCostRatio() * 100.0);
			I18n.sendChat(player,
				"§c✖ Solde personnel insuffisant ! Coût du Force Unclaim : §e" + ModUtil.formatMoney(cost)
					+ (isEnemy ? " §7(-20 % Ennemi)" : "")
					+ (defPct > 0 ? " §c(+" + defPct + " % Renforcement adverse)" : "") + "§c.",
				"§c✖ Insufficient personal balance! Force Unclaim cost: §e" + ModUtil.formatMoney(cost)
					+ (isEnemy ? " §7(-20% Enemy)" : "")
					+ (defPct > 0 ? " §c(+" + defPct + "% Enemy Reinforcement)" : "") + "§c.");
			return;
		}
		ctx.db().savePlayer(actorProfile);

		chunkClaims.remove(key);
		ctx.db().deleteClaim(key);

		long lockUntilMs = System.currentTimeMillis() + (ctx.config().forceUnclaimLockMinutes * 60_000L);
		forceUnclaimLocks.put(key, lockUntilMs);
		ctx.db().saveClaimLock(key, lockUntilMs);

		I18n.sendChat(player,
			"§a§l✔ FORCE UNCLAIM RÉUSSI ! §aLe chunk §e[" + key.chunkX() + ", " + key.chunkZ() + "] §ade §6"
				+ targetFaction.getName() + " §aest désormais libre et verrouillé pendant §e" + ctx.config().forceUnclaimLockMinutes + " minutes §7(-" + ModUtil.formatMoney(cost) + ") !",
			"§a§l✔ FORCE UNCLAIM SUCCESSFUL! §aChunk §e[" + key.chunkX() + ", " + key.chunkZ() + "] §aof §6"
				+ targetFaction.getName() + " §ais now unclaimed and locked for §e" + ctx.config().forceUnclaimLockMinutes + " minutes §7(-" + ModUtil.formatMoney(cost) + ")!");

		String alertFr = "§4§l[ALERTE PILLAGE] §c" + player.getScoreboardName() + " §fvient de §4FORCE UNCLAIM §fvotre territoire en §e["
			+ (key.chunkX() * 16) + ", " + (key.chunkZ() * 16) + "] §7(Chunk " + key.chunkX() + ", " + key.chunkZ() + ") !";
		String alertEn = "§4§l[RAID ALERT] §c" + player.getScoreboardName() + " §fjust §4FORCE-UNCLAIMED §fyour territory at §e["
			+ (key.chunkX() * 16) + ", " + (key.chunkZ() * 16) + "] §7(Chunk " + key.chunkX() + ", " + key.chunkZ() + ")!";

		for (UUID memberUuid : targetFaction.getMembers().keySet()) {
			ServerPlayer onlineMember = server.getPlayerList().getPlayer(memberUuid);
			if (onlineMember != null) {
				I18n.sendChat(onlineMember, alertFr, alertEn);
				I18n.sendActionBar(onlineMember,
					"§4⚠ ALERTE : Territoire Force Unclaim en [" + key.chunkX() + ", " + key.chunkZ() + "] !",
					"§4⚠ ALERT: Territory Force-Unclaimed at [" + key.chunkX() + ", " + key.chunkZ() + "]!");
				onlineMember.level().playSound(
					null,
					onlineMember.getX(), onlineMember.getY(), onlineMember.getZ(),
					SoundEvents.WITHER_SPAWN,
					SoundSource.PLAYERS,
					1.0F, 0.9F
				);
			}
		}
	}

	public void sendAsciiMap(ServerPlayer player) {
		String dim = ModUtil.dimensionId((ServerLevel) player.level());
		int centerCx = player.blockPosition().getX() >> 4;
		int centerCz = player.blockPosition().getZ() >> 4;
		Faction viewerFaction = ctx.factions().getPlayerFaction(player.getUUID());

		I18n.sendChat(player,
			"§8§m----------§r §6Carte des Territoires §7[" + centerCx + ", " + centerCz + "] §8§m----------",
			"§8§m----------§r §6Territory Map §7[" + centerCx + ", " + centerCz + "] §8§m----------");
		int radiusZ = 4;
		int radiusX = 9;
		for (int dz = -radiusZ; dz <= radiusZ; dz++) {
			StringBuilder row = new StringBuilder("§7");
			for (int dx = -radiusX; dx <= radiusX; dx++) {
				int cx = centerCx + dx;
				int cz = centerCz + dz;
				boolean isCenter = (dx == 0 && dz == 0);
				ResolvedZone zone = resolveZoneAt(dim, (cx << 4) + 8, player.blockPosition().getY(), (cz << 4) + 8);
				String color = switch (zone.zoneType()) {
					case WILDERNESS -> "§8";
					case SAFEZONE -> "§a";
					case WARZONE -> "§4";
					case FACTION -> {
						if (viewerFaction != null && viewerFaction.getId().equals(zone.factionId())) {
							yield "§2";
						} else if (viewerFaction != null) {
							RelationType rel = ctx.factions().getRelation(viewerFaction.getId(), zone.factionId());
							yield switch (rel) {
								case ALLY -> "§d";
								case ENEMY -> "§c";
								case NEUTRAL -> "§e";
							};
						} else {
							yield "§e";
						}
					}
				};
				String symbol = isCenter ? "+" : switch (zone.zoneType()) {
					case WILDERNESS -> "-";
					case SAFEZONE -> "S";
					case WARZONE -> "W";
					case FACTION -> "#";
				};
				row.append(color).append(symbol);
			}
			ModUtil.sendChat(player, row.toString());
		}
		I18n.sendChat(player,
			"§7Légende : §f+ Vous §8- Libre §2# Votre Faction §d# Allié §c# Ennemi §e# Neutre §aS SafeZone §4W WarZone",
			"§7Legend: §f+ You §8- Wild §2# Your Faction §d# Ally §c# Enemy §e# Neutral §aS SafeZone §4W WarZone");
	}

	public void adminClaimChunk(ServerPlayer admin, ZoneType zoneType) {
		ClaimKey key = new ClaimKey(ModUtil.dimensionId((ServerLevel) admin.level()), admin.blockPosition().getX() >> 4, admin.blockPosition().getZ() >> 4);
		ClaimEntry entry = new ClaimEntry(key, zoneType, null);
		chunkClaims.put(key, entry);
		ctx.db().saveClaim(entry);
		I18n.sendChat(admin,
			"§a✔ Chunk §e[" + key.chunkX() + ", " + key.chunkZ() + "] §adéfini en " + zoneType.getColoredLabel(Lang.FR) + "§a.",
			"§a✔ Chunk §e[" + key.chunkX() + ", " + key.chunkZ() + "] §aset to " + zoneType.getColoredLabel(Lang.EN) + "§a.");
	}

	public void adminUnclaimChunk(ServerPlayer admin) {
		ClaimKey key = new ClaimKey(ModUtil.dimensionId((ServerLevel) admin.level()), admin.blockPosition().getX() >> 4, admin.blockPosition().getZ() >> 4);
		chunkClaims.remove(key);
		ctx.db().deleteClaim(key);
		String dim = key.dimension();
		BlockPos pos = admin.blockPosition();
		int removedRegions = 0;
		for (AdminRegion r : adminRegions) {
			if (r.contains(dim, pos.getX(), pos.getY(), pos.getZ())) {
				adminRegions.remove(r);
				ctx.db().deleteAdminRegion(r.id());
				removedRegions++;
			}
		}
		I18n.sendChat(admin,
			"§a✔ Territoire administrateur libéré sur cette position" + (removedRegions > 0 ? " (+" + removedRegions + " région(s) supprimée(s))" : "") + ".",
			"§a✔ Admin territory unclaimed at this position" + (removedRegions > 0 ? " (+" + removedRegions + " region(s) removed)" : "") + ".");
	}

	public void setAdminPos1(ServerPlayer admin) {
		BlockPos pos = admin.blockPosition();
		adminPos1.put(admin.getUUID(), pos);
		I18n.sendChat(admin,
			"§a✔ Position 1 sélectionnée : §e" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ(),
			"§a✔ Position 1 selected: §e" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ());
	}

	public void setAdminPos2(ServerPlayer admin) {
		BlockPos pos = admin.blockPosition();
		adminPos2.put(admin.getUUID(), pos);
		I18n.sendChat(admin,
			"§a✔ Position 2 sélectionnée : §e" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ(),
			"§a✔ Position 2 selected: §e" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ());
	}

	public void createAdminRegionFromSelection(ServerPlayer admin, ZoneType zoneType) {
		BlockPos p1 = adminPos1.get(admin.getUUID());
		BlockPos p2 = adminPos2.get(admin.getUUID());
		if (p1 == null || p2 == null) {
			I18n.sendChat(admin,
				"§c✖ Sélectionnez d'abord §e/admin pos1 §cet §e/admin pos2§c !",
				"§c✖ First select §e/admin pos1 §cand §e/admin pos2§c!");
			return;
		}
		int minX = Math.min(p1.getX(), p2.getX());
		int maxX = Math.max(p1.getX(), p2.getX());
		int minY = Math.min(p1.getY(), p2.getY());
		int maxY = Math.max(p1.getY(), p2.getY());
		int minZ = Math.min(p1.getZ(), p2.getZ());
		int maxZ = Math.max(p1.getZ(), p2.getZ());
		String dim = ModUtil.dimensionId((ServerLevel) admin.level());

		AdminRegion saved = ctx.db().insertAdminRegion(zoneType, dim, minX, minY, minZ, maxX, maxY, maxZ);
		if (saved != null) {
			adminRegions.add(saved);
			I18n.sendChat(admin,
				"§a✔ Région " + zoneType.getColoredLabel(Lang.FR) + " §acréée de §e[" + minX + "," + minY + "," + minZ + "] §aà §e[" + maxX + "," + maxY + "," + maxZ + "]§a !",
				"§a✔ Region " + zoneType.getColoredLabel(Lang.EN) + " §acreated from §e[" + minX + "," + minY + "," + minZ + "] §ato §e[" + maxX + "," + maxY + "," + maxZ + "]§a!");
		}
	}

	public void tickZoneNotifications(MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			ResolvedZone zone = resolveZoneAt((ServerLevel) player.level(), player.blockPosition());
			String key = zone.zoneType().name() + ":" + (zone.factionId() != null ? zone.factionId() : "");
			String prev = lastPlayerZoneKey.put(player.getUUID(), key);
			if (prev != null && !prev.equals(key)) {
				if (!ctx.combat().isInCombat(player.getUUID())) {
					boolean en = I18n.isEn(player);
					String display = switch (zone.zoneType()) {
						case WILDERNESS -> en ? "§2✦ Wilderness" : "§2✦ Zone Libre (Wilderness)";
						case SAFEZONE -> en ? "§a🛡 SafeZone (PvP OFF)" : "§a🛡 Zone Sécurisée (SafeZone - PvP OFF)";
						case WARZONE -> en ? "§4⚔ WarZone (PvP ON)" : "§4⚔ Zone de Guerre (WarZone - PvP ON)";
						case FACTION -> {
							Faction owner = ctx.factions().getFactionById(zone.factionId());
							String fName = owner != null ? owner.getName() : "Faction";
							yield en ? ("§6⚑ Territory of §e" + fName) : ("§6⚑ Territoire de §e" + fName);
						}
					};
					ModUtil.sendActionBar(player, display);
				}
			}
		}

		tickSeeChunksParticles(server);
		tickPassiveTerritoryBuffs(server);
	}

	private void tickPassiveTerritoryBuffs(MinecraftServer server) {
		passiveBuffTickCounter++;
		if (passiveBuffTickCounter < 20) {
			return;
		}
		passiveBuffTickCounter = 0;

		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (ctx.duels().isInDuel(player.getUUID())) {
				continue;
			}
			Faction ownFaction = ctx.factions().getPlayerFaction(player.getUUID());
			if (ownFaction == null || ownFaction.getTerritoryBuffTier() <= 0) {
				continue;
			}
			ResolvedZone zone = resolveZoneAt((ServerLevel) player.level(), player.blockPosition());
			if (zone.zoneType() == ZoneType.FACTION && ownFaction.getId().equals(zone.factionId())) {
				int tier = ownFaction.getTerritoryBuffTier();
				if (tier >= 1) {
					player.addEffect(new MobEffectInstance(MobEffects.HASTE, 80, 0, true, false, true));
				}
				if (tier >= 2) {
					player.addEffect(new MobEffectInstance(MobEffects.SPEED, 80, 0, true, false, true));
				}
			}
		}
	}

	public boolean isSeeChunksActive(UUID playerUuid) {
		Long until = activeSeeChunksUntilMs.get(playerUuid);
		return until != null && until > System.currentTimeMillis();
	}

	public void toggleSeeChunks(ServerPlayer player) {
		long now = System.currentTimeMillis();
		Long until = activeSeeChunksUntilMs.get(player.getUUID());
		if (until != null && until > now) {
			activeSeeChunksUntilMs.remove(player.getUUID());
			I18n.sendChat(player,
				"§e✖ Visualisation des bordures de chunks désactivée.",
				"§e✖ Chunk border visualization disabled.");
		} else {
			activeSeeChunksUntilMs.put(player.getUUID(), now + 30_000L);
			I18n.sendChat(player,
				"§a✔ Visualisation des bordures de chunks activée pendant §e30 secondes§a !",
				"§a✔ Chunk border visualization enabled for §e30 seconds§a!");
			spawnChunkBorderParticlesFor(player);
		}
	}

	private void tickSeeChunksParticles(MinecraftServer server) {
		seeChunksTickCounter++;
		if (seeChunksTickCounter < 10) {
			return;
		}
		seeChunksTickCounter = 0;
		long now = System.currentTimeMillis();

		for (var entry : activeSeeChunksUntilMs.entrySet()) {
			UUID uuid = entry.getKey();
			ServerPlayer viewer = server.getPlayerList().getPlayer(uuid);
			if (now >= entry.getValue()) {
				activeSeeChunksUntilMs.remove(uuid);
				if (viewer != null) {
					I18n.sendActionBar(viewer,
						"§7Visualisation /f seechunks terminée.",
						"§7/f seechunks visualization ended.");
				}
				continue;
			}
			if (viewer != null) {
				spawnChunkBorderParticlesFor(viewer);
			}
		}
	}

	private void spawnChunkBorderParticlesFor(ServerPlayer viewer) {
		ServerLevel level = (ServerLevel) viewer.level();
		BlockPos pPos = viewer.blockPosition();
		int cx = pPos.getX() >> 4;
		int cz = pPos.getZ() >> 4;

		ResolvedZone zone = resolveZoneAt(ModUtil.dimensionId(level), (cx << 4) + 8, pPos.getY(), (cz << 4) + 8);
		Faction viewerFaction = ctx.factions().getPlayerFaction(viewer.getUUID());
		int rgb = switch (zone.zoneType()) {
			case WILDERNESS -> 0xFFFFFF;
			case SAFEZONE -> 0xFFAA00;
			case WARZONE -> 0xAA0000;
			case FACTION -> {
				if (viewerFaction != null && viewerFaction.getId().equals(zone.factionId())) {
					yield 0x22FF44;
				} else if (viewerFaction != null) {
					RelationType rel = ctx.factions().getRelation(viewerFaction.getId(), zone.factionId());
					yield switch (rel) {
						case ALLY -> 0x33CCFF;
						case ENEMY -> 0xFF2222;
						case NEUTRAL -> 0xFFEE55;
					};
				} else {
					yield 0xFFEE55;
				}
			}
		};

		DustParticleOptions dust = new DustParticleOptions(rgb, 1.35F);
		double minX = (cx << 4);
		double maxX = minX + 16.0D;
		double minZ = (cz << 4);
		double maxZ = minZ + 16.0D;
		double baseY = viewer.getY() - 1.0D;

		for (int step = 0; step <= 16; step += 4) {
			boolean isCorner = (step == 0 || step == 16);
			double yTop = isCorner ? (baseY + 7.0D) : (baseY + 4.0D);
			double yStep = isCorner ? 0.75D : 1.25D;

			for (double y = baseY; y <= yTop; y += yStep) {
				level.sendParticles(viewer, dust, true, true, minX + step, y, minZ, 1, 0, 0, 0, 0);
				level.sendParticles(viewer, dust, true, true, minX + step, y, maxZ, 1, 0, 0, 0, 0);
				if (step > 0 && step < 16) {
					level.sendParticles(viewer, dust, true, true, minX, y, minZ + step, 1, 0, 0, 0, 0);
					level.sendParticles(viewer, dust, true, true, maxX, y, minZ + step, 1, 0, 0, 0, 0);
				}
			}
		}
	}
}
