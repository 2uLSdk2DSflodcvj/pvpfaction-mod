package fr.pvpfaction.manager;

import fr.pvpfaction.ModContext;
import fr.pvpfaction.i18n.I18n;
import fr.pvpfaction.i18n.Lang;
import fr.pvpfaction.logic.ChatFormatHelper;
import fr.pvpfaction.logic.ClaimPricing;
import fr.pvpfaction.model.Faction;
import fr.pvpfaction.model.FactionRelation;
import fr.pvpfaction.model.FactionRole;
import fr.pvpfaction.model.FactionUpgrade;
import fr.pvpfaction.model.LocationData;
import fr.pvpfaction.model.PlayerProfile;
import fr.pvpfaction.model.RelationType;
import fr.pvpfaction.storage.AutoSaveContainer;
import fr.pvpfaction.storage.FirstNContainerView;
import fr.pvpfaction.storage.ItemStackSerializer;
import fr.pvpfaction.util.ModUtil;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class FactionManager {
	private final ModContext ctx;
	private final Map<String, Faction> factionsById = new ConcurrentHashMap<>();
	private final Map<UUID, String> playerToFactionId = new ConcurrentHashMap<>();
	private final Map<String, FactionRelation> relationsByPair = new ConcurrentHashMap<>();
	private final Map<UUID, Set<String>> pendingMemberInvites = new ConcurrentHashMap<>();
	private final Map<String, Set<String>> pendingAllyRequests = new ConcurrentHashMap<>();
	private final Map<UUID, Long> pendingDisbandConfirm = new ConcurrentHashMap<>();
	private final Map<String, SimpleContainer> sharedBanks = new ConcurrentHashMap<>();
	private final Map<String, SimpleContainer> sharedBanksTab2 = new ConcurrentHashMap<>();
	private final Map<UUID, Set<UUID>> killerToVictims = new ConcurrentHashMap<>();
	private final Map<UUID, Set<String>> killerToVictimFactions = new ConcurrentHashMap<>();

	public FactionManager(
		ModContext ctx,
		Map<String, Faction> initialFactions,
		Map<String, FactionRelation> initialRelations,
		Map<UUID, Set<UUID>> initialKillerVictims,
		Map<UUID, Set<String>> initialKillerFactions
	) {
		this.ctx = ctx;
		this.factionsById.putAll(initialFactions);
		for (Faction f : initialFactions.values()) {
			for (UUID member : f.getMembers().keySet()) {
				playerToFactionId.put(member, f.getId());
			}
		}
		this.relationsByPair.putAll(initialRelations);
		initialKillerVictims.forEach((k, v) -> {
			Set<UUID> set = ConcurrentHashMap.newKeySet();
			set.addAll(v);
			killerToVictims.put(k, set);
		});
		initialKillerFactions.forEach((k, v) -> {
			Set<String> set = ConcurrentHashMap.newKeySet();
			set.addAll(v);
			killerToVictimFactions.put(k, set);
		});
	}

	public Faction getFactionById(String id) {
		return id == null ? null : factionsById.get(id);
	}

	public Faction getFactionByName(String name) {
		if (name == null) {
			return null;
		}
		for (Faction f : factionsById.values()) {
			if (f.getName().equalsIgnoreCase(name.trim())) {
				return f;
			}
		}
		return null;
	}

	public Faction getPlayerFaction(UUID playerUuid) {
		String id = playerToFactionId.get(playerUuid);
		return id != null ? factionsById.get(id) : null;
	}

	public List<Faction> getAllFactionsSortedByGlory() {
		List<Faction> list = new ArrayList<>(factionsById.values());
		list.sort(Comparator.comparingInt(this::getTotalFactionGlory).reversed().thenComparing(Faction::getName));
		return list;
	}

	public int getTotalFactionGlory(Faction faction) {
		int sum = 0;
		for (UUID member : faction.getMembers().keySet()) {
			PlayerProfile p = ctx.players().getByUuid(member);
			sum += (p != null) ? p.getGlory() : ctx.config().startingGlory;
		}
		return sum;
	}

	public int getTotalFactionPower(Faction faction) {
		int sum = 0;
		for (UUID member : faction.getMembers().keySet()) {
			PlayerProfile p = ctx.players().getByUuid(member);
			sum += (p != null) ? p.getPower() : ctx.config().playerStartingPower;
		}
		return sum;
	}

	public int getMaxFactionPower(Faction faction) {
		return faction.getMembers().size() * ctx.config().playerMaxPower;
	}

	public int getOnlineMemberCount(Faction faction, MinecraftServer server) {
		int online = 0;
		for (UUID member : faction.getMembers().keySet()) {
			if (server.getPlayerList().getPlayer(member) != null) {
				online++;
			}
		}
		return online;
	}

	public RelationType getRelation(String factionId1, String factionId2) {
		if (factionId1 == null || factionId2 == null) {
			return RelationType.NEUTRAL;
		}
		if (factionId1.equals(factionId2)) {
			return RelationType.ALLY;
		}
		FactionRelation rel = relationsByPair.get(FactionRelation.pairKey(factionId1, factionId2));
		return rel != null ? rel.type() : RelationType.NEUTRAL;
	}

	public FactionRelation getRelationEntry(String factionId1, String factionId2) {
		if (factionId1 == null || factionId2 == null || factionId1.equals(factionId2)) {
			return null;
		}
		return relationsByPair.get(FactionRelation.pairKey(factionId1, factionId2));
	}

	public boolean areFriendly(UUID player1, UUID player2) {
		Faction f1 = getPlayerFaction(player1);
		Faction f2 = getPlayerFaction(player2);
		if (f1 == null || f2 == null) {
			return false;
		}
		if (f1.getId().equals(f2.getId())) {
			return true;
		}
		return getRelation(f1.getId(), f2.getId()) == RelationType.ALLY;
	}

	public boolean areEnemies(UUID player1, UUID player2) {
		Faction f1 = getPlayerFaction(player1);
		Faction f2 = getPlayerFaction(player2);
		if (f1 == null || f2 == null || f1.getId().equals(f2.getId())) {
			return false;
		}
		return getRelation(f1.getId(), f2.getId()) == RelationType.ENEMY;
	}

	public boolean isTargetEnemyFaction(UUID actorUuid, Faction targetFaction) {
		Faction actorFaction = getPlayerFaction(actorUuid);
		if (actorFaction == null || targetFaction == null || actorFaction.getId().equals(targetFaction.getId())) {
			return false;
		}
		return getRelation(actorFaction.getId(), targetFaction.getId()) == RelationType.ENEMY;
	}

	public void recordPersistentPvpKill(UUID killerUuid, UUID victimUuid) {
		Faction victimFaction = getPlayerFaction(victimUuid);
		String victimFactionId = victimFaction != null ? victimFaction.getId() : null;
		killerToVictims.computeIfAbsent(killerUuid, k -> ConcurrentHashMap.newKeySet()).add(victimUuid);
		if (victimFactionId != null) {
			killerToVictimFactions.computeIfAbsent(killerUuid, k -> ConcurrentHashMap.newKeySet()).add(victimFactionId);
		}
		ctx.db().recordPvpKill(killerUuid, victimUuid, victimFactionId, System.currentTimeMillis());
	}

	public boolean hasKilledMemberOfFaction(UUID killerUuid, Faction targetFaction) {
		Set<String> killedFactions = killerToVictimFactions.get(killerUuid);
		if (killedFactions != null && killedFactions.contains(targetFaction.getId())) {
			return true;
		}
		Set<UUID> killedPlayers = killerToVictims.get(killerUuid);
		if (killedPlayers != null) {
			for (UUID memberUuid : targetFaction.getMembers().keySet()) {
				if (killedPlayers.contains(memberUuid)) {
					return true;
				}
			}
		}
		return false;
	}

	public void broadcastToFaction(Faction faction, MinecraftServer server, String fr, String en) {
		I18n.broadcastToFaction(faction, server, fr, en);
	}

	public void createFaction(ServerPlayer player, String rawName, MinecraftServer server) {
		if (getPlayerFaction(player.getUUID()) != null) {
			I18n.sendChat(player,
				"§c✖ Vous appartenez déjà à une faction ! Quittez-la d'abord avec §e/f leave§c.",
				"§c✖ You already belong to a faction! Leave it first with §e/f leave§c.");
			return;
		}
		String name = rawName.trim();
		int minLen = ctx.config().minFactionNameLength;
		int maxLen = ctx.config().maxFactionNameLength;
		if (name.length() < minLen || name.length() > maxLen || !name.matches("[a-zA-Z0-9_]+")) {
			I18n.sendChat(player,
				"§c✖ Le nom de faction doit contenir entre " + minLen + " et " + maxLen + " caractères alphanumériques.",
				"§c✖ Faction name must be between " + minLen + " and " + maxLen + " alphanumeric characters.");
			return;
		}
		if (getFactionByName(name) != null) {
			I18n.sendChat(player,
				"§c✖ Une faction nommée §e" + name + " §cexiste déjà !",
				"§c✖ A faction named §e" + name + " §calready exists!");
			return;
		}

		ctx.players().getOrCreate(player);
		String id = UUID.randomUUID().toString();
		Faction faction = new Faction(id, name, player.getUUID(), ctx.config().allowOfficerTreasuryWithdrawByDefault, System.currentTimeMillis());
		factionsById.put(id, faction);
		playerToFactionId.put(player.getUUID(), id);

		ctx.db().saveFaction(faction);
		ctx.db().saveFactionMember(player.getUUID(), id, FactionRole.LEADER);

		I18n.broadcast(server,
			"§6§l[Factions] §e" + player.getScoreboardName() + " §fa fondé la faction §6" + name + " §f!",
			"§6§l[Factions] §e" + player.getScoreboardName() + " §ffounded the faction §6" + name + "§f!"
		);
	}

	public void renameFaction(ServerPlayer player, String newName, MinecraftServer server) {
		Faction f = getPlayerFaction(player.getUUID());
		if (f == null || f.getRole(player.getUUID()) != FactionRole.LEADER) {
			I18n.sendChat(player,
				"§c✖ Seul le Chef de la faction peut la renommer.",
				"§c✖ Only the Faction Leader can rename the faction.");
			return;
		}
		String clean = newName.trim();
		if (clean.length() < ctx.config().minFactionNameLength || clean.length() > ctx.config().maxFactionNameLength || !clean.matches("[a-zA-Z0-9_]+")) {
			I18n.sendChat(player,
				"§c✖ Nom de faction invalide.",
				"§c✖ Invalid faction name.");
			return;
		}
		if (getFactionByName(clean) != null) {
			I18n.sendChat(player,
				"§c✖ Ce nom de faction est déjà pris !",
				"§c✖ That faction name is already taken!");
			return;
		}
		String oldName = f.getName();
		f.setName(clean);
		ctx.db().saveFaction(f);
		I18n.broadcast(server,
			"§6§l[Factions] §fLa faction §e" + oldName + " §fs'appelle désormais §6" + clean + " §f!",
			"§6§l[Factions] §fFaction §e" + oldName + " §fis now known as §6" + clean + "§f!"
		);
	}

	public void disbandFaction(ServerPlayer player, boolean confirmed, MinecraftServer server) {
		Faction f = getPlayerFaction(player.getUUID());
		if (f == null || f.getRole(player.getUUID()) != FactionRole.LEADER) {
			I18n.sendChat(player,
				"§c✖ Seul le Chef peut dissoudre la faction.",
				"§c✖ Only the Leader can disband the faction.");
			return;
		}
		long now = System.currentTimeMillis();
		if (!confirmed) {
			pendingDisbandConfirm.put(player.getUUID(), now + 30_000L);
			I18n.sendChat(player,
				"§c⚠ Attention : la dissolution supprimera tous vos claims et la banque de faction ! Tapez §4/f disband confirm §cdans les 30s pour confirmer.",
				"§c⚠ Warning: disbanding will delete all your claims and faction bank! Type §4/f disband confirm §cwithin 30s to confirm.");
			return;
		}
		Long until = pendingDisbandConfirm.remove(player.getUUID());
		if (until == null || now > until) {
			I18n.sendChat(player,
				"§c✖ Aucune confirmation en attente. Tapez d'abord §e/f disband§c.",
				"§c✖ No pending confirmation. Type §e/f disband §cfirst.");
			return;
		}
		forceDisbandFaction(f, server, player.getScoreboardName());
	}

	public void forceDisbandFaction(Faction f, MinecraftServer server, String actorName) {
		String id = f.getId();
		String name = f.getName();
		factionsById.remove(id);
		sharedBanks.remove(id);
		sharedBanksTab2.remove(id);
		for (UUID member : f.getMembers().keySet()) {
			playerToFactionId.remove(member);
		}
		relationsByPair.entrySet().removeIf(e -> e.getValue().factionA().equals(id) || e.getValue().factionB().equals(id));
		ctx.claims().removeAllClaimsOfFactionInMemory(id);
		ctx.db().deleteFactionCompletely(id);

		I18n.broadcast(server,
			"§6§l[Factions] §cLa faction §e" + name + " §ca été dissoute par §f" + actorName + "§c !",
			"§6§l[Factions] §cFaction §e" + name + " §chas been disbanded by §f" + actorName + "§c!"
		);
	}

	public void invitePlayer(ServerPlayer inviter, ServerPlayer target) {
		Faction f = getPlayerFaction(inviter.getUUID());
		if (f == null || !f.getRole(inviter.getUUID()).isAtLeast(FactionRole.OFFICER)) {
			I18n.sendChat(inviter,
				"§c✖ Seuls le Chef et les Officiers peuvent inviter des joueurs.",
				"§c✖ Only the Leader and Officers can invite players.");
			return;
		}
		if (f.getMembers().size() >= f.getMaxMembersAllowed()) {
			I18n.sendChat(inviter,
				"§c✖ Capacité maximale de membres atteinte (§e" + f.getMembers().size() + "/" + f.getMaxMembersAllowed()
					+ "§c) ! Augmentez la limite dans §e/f menu §7(Améliorations de Faction)§c.",
				"§c✖ Maximum member capacity reached (§e" + f.getMembers().size() + "/" + f.getMaxMembersAllowed()
					+ "§c)! Upgrade capacity in §e/f menu §7(Faction Upgrades)§c.");
			return;
		}
		if (getPlayerFaction(target.getUUID()) != null) {
			I18n.sendChat(inviter,
				"§c✖ §e" + target.getScoreboardName() + " §cappartient déjà à une faction.",
				"§c✖ §e" + target.getScoreboardName() + " §calready belongs to a faction.");
			return;
		}
		pendingMemberInvites.computeIfAbsent(target.getUUID(), k -> ConcurrentHashMap.newKeySet()).add(f.getId());
		I18n.sendChat(inviter,
			"§a✔ Invitation envoyée à §e" + target.getScoreboardName() + "§a.",
			"§a✔ Invitation sent to §e" + target.getScoreboardName() + "§a.");
		I18n.sendChat(target,
			"§6§l[Factions] §e" + inviter.getScoreboardName() + " §fvous invite à rejoindre la faction §6" + f.getName() + " §f! Tapez §a/f join " + f.getName() + "§f.",
			"§6§l[Factions] §e" + inviter.getScoreboardName() + " §finvited you to join faction §6" + f.getName() + "§f! Type §a/f join " + f.getName() + "§f.");
	}

	public void joinFaction(ServerPlayer player, String factionName, MinecraftServer server) {
		if (getPlayerFaction(player.getUUID()) != null) {
			I18n.sendChat(player,
				"§c✖ Vous êtes déjà dans une faction !",
				"§c✖ You are already in a faction!");
			return;
		}
		Faction f = getFactionByName(factionName);
		if (f == null) {
			I18n.sendChat(player,
				"§c✖ Faction introuvable : §e" + factionName,
				"§c✖ Faction not found: §e" + factionName);
			return;
		}
		Set<String> invites = pendingMemberInvites.get(player.getUUID());
		if (invites == null || !invites.contains(f.getId())) {
			I18n.sendChat(player,
				"§c✖ Vous n'avez pas été invité par la faction §e" + f.getName() + "§c.",
				"§c✖ You have not been invited by faction §e" + f.getName() + "§c.");
			return;
		}
		if (f.getMembers().size() >= f.getMaxMembersAllowed()) {
			I18n.sendChat(player,
				"§c✖ La faction §e" + f.getName() + " §ca atteint sa capacité maximale de membres (§e"
					+ f.getMembers().size() + "/" + f.getMaxMembersAllowed() + "§c) !",
				"§c✖ Faction §e" + f.getName() + " §chas reached its maximum member capacity (§e"
					+ f.getMembers().size() + "/" + f.getMaxMembersAllowed() + "§c)!");
			return;
		}
		invites.remove(f.getId());
		ctx.players().getOrCreate(player);
		f.getMembers().put(player.getUUID(), FactionRole.RECRUIT);
		playerToFactionId.put(player.getUUID(), f.getId());
		ctx.db().saveFactionMember(player.getUUID(), f.getId(), FactionRole.RECRUIT);

		broadcastToFaction(f, server,
			"§6[Faction] §a" + player.getScoreboardName() + " §fa rejoint la faction au rang de " + FactionRole.RECRUIT.getColoredName(Lang.FR) + "§f !",
			"§6[Faction] §a" + player.getScoreboardName() + " §fjoined the faction as " + FactionRole.RECRUIT.getColoredName(Lang.EN) + "§f!");
	}

	public List<Faction> getPendingInvitesForPlayer(UUID playerUuid) {
		Set<String> ids = pendingMemberInvites.get(playerUuid);
		if (ids == null || ids.isEmpty()) {
			return List.of();
		}
		List<Faction> res = new ArrayList<>();
		for (String id : ids) {
			Faction f = factionsById.get(id);
			if (f != null) {
				res.add(f);
			}
		}
		return res;
	}

	public List<Faction> getFactionsWithRelation(Faction own, RelationType relationType) {
		List<Faction> res = new ArrayList<>();
		if (own == null) {
			return res;
		}
		for (Faction other : factionsById.values()) {
			if (!other.getId().equals(own.getId()) && getRelation(own.getId(), other.getId()) == relationType) {
				res.add(other);
			}
		}
		res.sort(Comparator.comparing(Faction::getName));
		return res;
	}

	public boolean setFactionColor(ServerPlayer actor, String rawColorCode, MinecraftServer server) {
		Faction f = getPlayerFaction(actor.getUUID());
		if (f == null || f.getRole(actor.getUUID()) != FactionRole.LEADER) {
			I18n.sendChat(actor,
				"§c✖ Seul le Chef de la faction peut modifier la couleur de la faction.",
				"§c✖ Only the Faction Leader can change the faction color.");
			return false;
		}
		if (!f.isUnlockedColor()) {
			I18n.sendChat(actor,
				"§c✖ Vous devez d'abord débloquer l'amélioration §eCouleur de Faction Personnalisée §7(10 000 $) §cdans §e/f menu§c !",
				"§c✖ You must first unlock the §eCustom Faction Color §7(10,000 $) §cupgrade in §e/f menu§c!");
			return false;
		}
		String normalized = ChatFormatHelper.normalizeColorCode(rawColorCode);
		f.setColorCode(normalized);
		ctx.db().saveFaction(f);
		broadcastToFaction(f, server,
			"§6[Faction] §fLa couleur de la faction est désormais : " + normalized + "[" + f.getName() + "] §f!",
			"§6[Faction] §fFaction color is now: " + normalized + "[" + f.getName() + "]§f!");
		for (UUID memberUuid : f.getMembers().keySet()) {
			ServerPlayer online = server.getPlayerList().getPlayer(memberUuid);
			if (online != null) {
				ctx.scoreboard().forceSyncPlayer(online, server);
			}
		}
		return true;
	}

	public boolean purchaseUpgrade(ServerPlayer actor, FactionUpgrade upgrade, MinecraftServer server) {
		Faction f = getPlayerFaction(actor.getUUID());
		if (f == null) {
			I18n.sendChat(actor,
				"§c✖ Vous n'êtes dans aucune faction.",
				"§c✖ You are not in any faction.");
			return false;
		}
		FactionRole role = f.getRole(actor.getUUID());
		if (role == null || !role.isAtLeast(FactionRole.OFFICER)) {
			I18n.sendChat(actor,
				"§c✖ Seuls le Chef et les Officiers peuvent acheter des améliorations de faction !",
				"§c✖ Only the Leader and Officers can purchase faction upgrades!");
			return false;
		}
		if (upgrade.isMaxed(f)) {
			I18n.sendChat(actor,
				"§e⚠ Cette amélioration est déjà au niveau maximum !",
				"§e⚠ This upgrade is already at maximum tier!");
			return false;
		}
		double cost = upgrade.getNextTierPrice(f);
		if (!f.withdraw(cost)) {
			I18n.sendChat(actor,
				"§c✖ Trésorerie de faction (§e/f money§c) insuffisante ! Requis : §6"
					+ ModUtil.formatMoney(cost) + " §c| Trésorerie actuelle : §e" + ModUtil.formatMoney(f.getBalance()) + "§c.",
				"§c✖ Insufficient faction treasury (§e/f money§c)! Required: §6"
					+ ModUtil.formatMoney(cost) + " §c| Current treasury: §e" + ModUtil.formatMoney(f.getBalance()) + "§c.");
			return false;
		}
		String unlockedFr = upgrade.getNextDescription(f, Lang.FR);
		String unlockedEn = upgrade.getNextDescription(f, Lang.EN);
		upgrade.applyNextTier(f);
		ctx.db().saveFaction(f);

		int newTier = upgrade.getCurrentTier(f);
		broadcastToFaction(f, server,
			"§6§l[Amélioration Faction] §e" + actor.getScoreboardName()
				+ " §fa débloqué §a" + upgrade.getTitle(Lang.FR) + " (Niv. " + newTier + "/" + upgrade.getMaxTier() + ") §7— §b"
				+ unlockedFr + " §7(-" + ModUtil.formatMoney(cost) + " trésorerie) !",
			"§6§l[Faction Upgrade] §e" + actor.getScoreboardName()
				+ " §funlocked §a" + upgrade.getTitle(Lang.EN) + " (Tier " + newTier + "/" + upgrade.getMaxTier() + ") §7— §b"
				+ unlockedEn + " §7(-" + ModUtil.formatMoney(cost) + " treasury)!");
		return true;
	}

	public void leaveFaction(ServerPlayer player, MinecraftServer server) {
		Faction f = getPlayerFaction(player.getUUID());
		if (f == null) {
			I18n.sendChat(player,
				"§c✖ Vous n'êtes dans aucune faction.",
				"§c✖ You are not in any faction.");
			return;
		}
		if (f.getRole(player.getUUID()) == FactionRole.LEADER) {
			I18n.sendChat(player,
				"§c✖ Le Chef ne peut pas quitter sa faction ! Léguez d'abord le rôle avec §e/f leader <officier> §cou dissolvez-la avec §e/f disband§c.",
				"§c✖ The Leader cannot leave the faction! Transfer leadership first via §e/f leader <officer> §cor disband via §e/f disband§c.");
			return;
		}
		f.getMembers().remove(player.getUUID());
		playerToFactionId.remove(player.getUUID());
		ctx.db().removeFactionMember(player.getUUID());
		I18n.sendChat(player,
			"§e✔ Vous avez quitté la faction §6" + f.getName() + "§e.",
			"§e✔ You left faction §6" + f.getName() + "§e.");
		broadcastToFaction(f, server,
			"§6[Faction] §c" + player.getScoreboardName() + " §fa quitté la faction.",
			"§6[Faction] §c" + player.getScoreboardName() + " §fleft the faction.");
	}

	public void kickMember(ServerPlayer actor, String targetName, MinecraftServer server) {
		Faction f = getPlayerFaction(actor.getUUID());
		if (f == null) {
			I18n.sendChat(actor, "§c✖ Vous n'êtes dans aucune faction.", "§c✖ You are not in any faction.");
			return;
		}
		FactionRole actorRole = f.getRole(actor.getUUID());
		if (!actorRole.isAtLeast(FactionRole.OFFICER)) {
			I18n.sendChat(actor,
				"§c✖ Seuls le Chef et les Officiers peuvent exclure un membre.",
				"§c✖ Only the Leader and Officers can kick a member.");
			return;
		}
		PlayerProfile targetProf = ctx.players().findByName(targetName);
		if (targetProf == null || !f.getMembers().containsKey(targetProf.getUuid())) {
			I18n.sendChat(actor,
				"§c✖ Ce joueur ne fait pas partie de votre faction.",
				"§c✖ That player is not a member of your faction.");
			return;
		}
		FactionRole targetRole = f.getRole(targetProf.getUuid());
		if (actorRole.getPowerLevel() <= targetRole.getPowerLevel()) {
			I18n.sendChat(actor,
				"§c✖ Vous ne pouvez pas exclure un joueur de rang égal ou supérieur au vôtre !",
				"§c✖ You cannot kick a member of equal or higher rank!");
			return;
		}
		f.getMembers().remove(targetProf.getUuid());
		playerToFactionId.remove(targetProf.getUuid());
		ctx.db().removeFactionMember(targetProf.getUuid());

		ServerPlayer onlineTarget = server.getPlayerList().getPlayer(targetProf.getUuid());
		if (onlineTarget != null) {
			I18n.sendChat(onlineTarget,
				"§c✖ Vous avez été exclu de la faction §e" + f.getName() + " §cpar §e" + actor.getScoreboardName() + "§c.",
				"§c✖ You have been kicked from faction §e" + f.getName() + " §cby §e" + actor.getScoreboardName() + "§c.");
		}
		broadcastToFaction(f, server,
			"§6[Faction] §e" + targetProf.getName() + " §ca été exclu de la faction par §e" + actor.getScoreboardName() + "§c.",
			"§6[Faction] §e" + targetProf.getName() + " §cwas kicked from the faction by §e" + actor.getScoreboardName() + "§c.");
	}

	public void promoteMember(ServerPlayer actor, String targetName, MinecraftServer server) {
		Faction f = getPlayerFaction(actor.getUUID());
		if (f == null) {
			I18n.sendChat(actor, "§c✖ Vous n'êtes dans aucune faction.", "§c✖ You are not in any faction.");
			return;
		}
		FactionRole actorRole = f.getRole(actor.getUUID());
		if (!actorRole.isAtLeast(FactionRole.OFFICER)) {
			I18n.sendChat(actor, "§c✖ Permission insuffisante.", "§c✖ Insufficient permission.");
			return;
		}
		PlayerProfile targetProf = ctx.players().findByName(targetName);
		if (targetProf == null || !f.getMembers().containsKey(targetProf.getUuid())) {
			I18n.sendChat(actor, "§c✖ Ce joueur n'est pas dans votre faction.", "§c✖ That player is not in your faction.");
			return;
		}
		FactionRole current = f.getRole(targetProf.getUuid());
		if (current == FactionRole.RECRUIT) {
			f.getMembers().put(targetProf.getUuid(), FactionRole.MEMBER);
			ctx.db().saveFactionMember(targetProf.getUuid(), f.getId(), FactionRole.MEMBER);
			broadcastToFaction(f, server,
				"§6[Faction] §e" + targetProf.getName() + " §fa été promu au rang de " + FactionRole.MEMBER.getColoredName(Lang.FR) + " §f!",
				"§6[Faction] §e" + targetProf.getName() + " §fwas promoted to " + FactionRole.MEMBER.getColoredName(Lang.EN) + "§f!");
		} else if (current == FactionRole.MEMBER) {
			if (actorRole != FactionRole.LEADER) {
				I18n.sendChat(actor,
					"§c✖ Seul le Chef peut promouvoir un Membre au rang d'Officier !",
					"§c✖ Only the Leader can promote a Member to Officer!");
				return;
			}
			f.getMembers().put(targetProf.getUuid(), FactionRole.OFFICER);
			ctx.db().saveFactionMember(targetProf.getUuid(), f.getId(), FactionRole.OFFICER);
			broadcastToFaction(f, server,
				"§6[Faction] §e" + targetProf.getName() + " §fa été promu au rang d'" + FactionRole.OFFICER.getColoredName(Lang.FR) + " §f!",
				"§6[Faction] §e" + targetProf.getName() + " §fwas promoted to " + FactionRole.OFFICER.getColoredName(Lang.EN) + "§f!");
		} else {
			I18n.sendChat(actor,
				"§c✖ Utilisez §e/f leader <joueur> §cpour léguer le rôle de Chef à un Officier.",
				"§c✖ Use §e/f leader <player> §cto transfer Leadership to an Officer.");
		}
	}

	public void demoteMember(ServerPlayer actor, String targetName, MinecraftServer server) {
		Faction f = getPlayerFaction(actor.getUUID());
		if (f == null || f.getRole(actor.getUUID()) != FactionRole.LEADER) {
			I18n.sendChat(actor,
				"§c✖ Seul le Chef peut rétrograder un membre.",
				"§c✖ Only the Leader can demote a member.");
			return;
		}
		PlayerProfile targetProf = ctx.players().findByName(targetName);
		if (targetProf == null || !f.getMembers().containsKey(targetProf.getUuid())) {
			I18n.sendChat(actor, "§c✖ Ce joueur n'est pas dans votre faction.", "§c✖ That player is not in your faction.");
			return;
		}
		FactionRole current = f.getRole(targetProf.getUuid());
		FactionRole next = switch (current) {
			case OFFICER -> FactionRole.MEMBER;
			case MEMBER -> FactionRole.RECRUIT;
			default -> null;
		};
		if (next == null) {
			I18n.sendChat(actor,
				"§c✖ Ce joueur ne peut pas être rétrogradé davantage.",
				"§c✖ That member cannot be demoted any further.");
			return;
		}
		f.getMembers().put(targetProf.getUuid(), next);
		ctx.db().saveFactionMember(targetProf.getUuid(), f.getId(), next);
		broadcastToFaction(f, server,
			"§6[Faction] §e" + targetProf.getName() + " §fa été rétrogradé au rang de " + next.getColoredName(Lang.FR) + "§f.",
			"§6[Faction] §e" + targetProf.getName() + " §fwas demoted to " + next.getColoredName(Lang.EN) + "§f.");
	}

	public void transferLeadership(ServerPlayer leader, String officerName, MinecraftServer server) {
		Faction f = getPlayerFaction(leader.getUUID());
		if (f == null || f.getRole(leader.getUUID()) != FactionRole.LEADER) {
			I18n.sendChat(leader,
				"§c✖ Seul le Chef actuel peut léguer le commandement.",
				"§c✖ Only the current Leader can transfer leadership.");
			return;
		}
		PlayerProfile targetProf = ctx.players().findByName(officerName);
		if (targetProf == null || f.getRole(targetProf.getUuid()) != FactionRole.OFFICER) {
			I18n.sendChat(leader,
				"§c✖ Vous ne pouvez léguer le rôle de Chef qu'à un §eOfficier §cde votre faction !",
				"§c✖ You can only transfer leadership to an §eOfficer §cof your faction!");
			return;
		}
		f.setLeaderUuid(targetProf.getUuid());
		f.getMembers().put(leader.getUUID(), FactionRole.OFFICER);
		f.getMembers().put(targetProf.getUuid(), FactionRole.LEADER);

		ctx.db().saveFaction(f);
		ctx.db().saveFactionMember(leader.getUUID(), f.getId(), FactionRole.OFFICER);
		ctx.db().saveFactionMember(targetProf.getUuid(), f.getId(), FactionRole.LEADER);

		broadcastToFaction(f, server,
			"§6§l[Faction] §e" + targetProf.getName() + " §fest désormais le nouveau " + FactionRole.LEADER.getColoredName(Lang.FR) + " §fde la faction !",
			"§6§l[Faction] §e" + targetProf.getName() + " §fis now the new " + FactionRole.LEADER.getColoredName(Lang.EN) + " §fof the faction!");
	}

	public void setFactionHome(ServerPlayer player) {
		setFactionHome(player, 1);
	}

	public void setFactionHome(ServerPlayer player, int homeIndex) {
		Faction f = getPlayerFaction(player.getUUID());
		if (f == null || !f.getRole(player.getUUID()).isAtLeast(FactionRole.OFFICER)) {
			I18n.sendChat(player,
				"§c✖ Seuls le Chef et les Officiers peuvent définir un home de faction.",
				"§c✖ Only the Leader and Officers can set a faction home.");
			return;
		}
		if (homeIndex == 2 && !f.isUnlockedHome2()) {
			I18n.sendChat(player,
				"§c✖ Le Second Home (§e/f home 2§c) n'est pas encore débloqué ! Débloquez-le pour §630 000 $ §cdans §e/f menu§c.",
				"§c✖ The Second Home (§e/f home 2§c) is not unlocked yet! Unlock it for §630,000 $ §cin §e/f menu§c.");
			return;
		}
		if (homeIndex != 1 && homeIndex != 2) {
			I18n.sendChat(player,
				"§c✖ Numéro de home invalide (utilisez §e1 §cou §e2§c).",
				"§c✖ Invalid home number (use §e1 §cor §e2§c).");
			return;
		}
		if (!ctx.claims().isChunkOwnedByFaction(player, f.getId())) {
			I18n.sendChat(player,
				"§c✖ Le home de faction doit être placé à l'intérieur d'un chunk revendiqué par votre faction (§e/f claim§c) !",
				"§c✖ Faction home must be set inside a chunk claimed by your faction (§e/f claim§c)!");
			return;
		}
		LocationData loc = new LocationData(
			ModUtil.dimensionId((ServerLevel) player.level()),
			player.getX(), player.getY(), player.getZ(),
			player.getYRot(), player.getXRot()
		);
		if (homeIndex == 2) {
			f.setHome2(loc);
		} else {
			f.setHome(loc);
		}
		ctx.db().saveFaction(f);
		I18n.sendChat(player,
			"§a✔ Point de téléportation de faction (§e/f home " + homeIndex + "§a) défini !",
			"§a✔ Faction teleport point (§e/f home " + homeIndex + "§a) set!");
	}

	public void teleportFactionHome(ServerPlayer player, MinecraftServer server) {
		teleportFactionHome(player, 1, server);
	}

	public void teleportFactionHome(ServerPlayer player, int homeIndex, MinecraftServer server) {
		Faction f = getPlayerFaction(player.getUUID());
		if (f == null) {
			I18n.sendChat(player, "§c✖ Vous n'êtes dans aucune faction.", "§c✖ You are not in any faction.");
			return;
		}
		if (homeIndex == 2 && !f.isUnlockedHome2()) {
			I18n.sendChat(player,
				"§c✖ Votre faction n'a pas encore débloqué le §eSecond Home (/f home 2) §cdans §e/f menu§c !",
				"§c✖ Your faction has not unlocked the §eSecond Home (/f home 2) §cin §e/f menu §cyet!");
			return;
		}
		LocationData home = (homeIndex == 2) ? f.getHome2() : f.getHome();
		if (home == null) {
			I18n.sendChat(player,
				"§c✖ Votre faction n'a pas encore défini de §e/f sethome " + homeIndex + "§c.",
				"§c✖ Your faction has not set §e/f sethome " + homeIndex + " §cyet.");
			return;
		}
		ctx.teleports().scheduleTeleportWithWarmup(player, "Faction " + f.getName() + " #" + homeIndex, p -> {
			ServerLevel lvl = ModUtil.findLevel(server, home.dimension());
			ModUtil.teleportPlayer(p, lvl, home.x(), home.y(), home.z(), home.yaw(), home.pitch());
			I18n.sendChat(p,
				"§a✔ Téléporté au QG #" + homeIndex + " de la faction §e" + f.getName() + "§a.",
				"§a✔ Teleported to Faction §e" + f.getName() + " §aHQ #" + homeIndex + ".");
		});
	}

	private boolean checkAllianceLockNotBlocking(ServerPlayer actor, Faction f1, Faction f2) {
		FactionRelation rel = getRelationEntry(f1.getId(), f2.getId());
		if (rel != null && rel.type() == RelationType.ALLY) {
			long now = System.currentTimeMillis();
			if (now < rel.lockedUntilEpochMs()) {
				long remMs = rel.lockedUntilEpochMs() - now;
				long hours = remMs / 3_600_000L;
				long minutes = (remMs % 3_600_000L) / 60_000L;
				I18n.sendChat(actor,
					"§c✖ Alliance verrouillée ! Impossible de rompre l'alliance avec §e" + f2.getName() + " §cavant encore §6" + hours + "h " + minutes + "min §c(règle des 7 jours minimum).",
					"§c✖ Alliance locked! Cannot break alliance with §e" + f2.getName() + " §cfor another §6" + hours + "h " + minutes + "m §c(7-day minimum lock).");
				return false;
			}
		}
		return true;
	}

	public void requestOrAcceptAlly(ServerPlayer player, String targetFactionName, MinecraftServer server) {
		Faction own = getPlayerFaction(player.getUUID());
		if (own == null || own.getRole(player.getUUID()) != FactionRole.LEADER) {
			I18n.sendChat(player,
				"§c✖ Seul le Chef de faction peut gérer les alliances.",
				"§c✖ Only the Faction Leader can manage alliances.");
			return;
		}
		Faction target = getFactionByName(targetFactionName);
		if (target == null || target.getId().equals(own.getId())) {
			I18n.sendChat(player, "§c✖ Faction cible invalide.", "§c✖ Invalid target faction.");
			return;
		}
		if (getRelation(own.getId(), target.getId()) == RelationType.ALLY) {
			I18n.sendChat(player,
				"§e⚠ Vous êtes déjà alliés avec §6" + target.getName() + "§e.",
				"§e⚠ You are already allied with §6" + target.getName() + "§e.");
			return;
		}

		Set<String> targetRequests = pendingAllyRequests.get(target.getId());
		long hours = ctx.config().allianceLockHours;
		if (targetRequests != null && targetRequests.remove(own.getId())) {
			long lockMs = hours * 3_600_000L;
			long lockedUntil = System.currentTimeMillis() + lockMs;
			FactionRelation rel = new FactionRelation(own.getId(), target.getId(), RelationType.ALLY, lockedUntil);
			relationsByPair.put(FactionRelation.pairKey(own.getId(), target.getId()), rel);
			ctx.db().saveRelation(rel);

			broadcastToFaction(own, server,
				"§d§l[Diplomatie] §fAlliance scellée avec §d" + target.getName() + " §f(verrouillée pendant §e" + hours + "h / 7 jours§f) !",
				"§d§l[Diplomacy] §fAlliance sealed with §d" + target.getName() + " §f(locked for §e" + hours + "h / 7 days§f)!");
			broadcastToFaction(target, server,
				"§d§l[Diplomatie] §fAlliance scellée avec §d" + own.getName() + " §f(verrouillée pendant §e" + hours + "h / 7 jours§f) !",
				"§d§l[Diplomacy] §fAlliance sealed with §d" + own.getName() + " §f(locked for §e" + hours + "h / 7 days§f)!");
		} else {
			pendingAllyRequests.computeIfAbsent(own.getId(), k -> ConcurrentHashMap.newKeySet()).add(target.getId());
			I18n.sendChat(player,
				"§a✔ Proposition d'alliance envoyée à §e" + target.getName() + "§a.",
				"§a✔ Alliance proposal sent to §e" + target.getName() + "§a.");
			broadcastToFaction(target, server,
				"§d§l[Diplomatie] §fLa faction §e" + own.getName() + " §fpropose une alliance (verrouillée 7 jours) ! Le Chef peut accepter via §d/f ally " + own.getName() + "§f.",
				"§d§l[Diplomacy] §fFaction §e" + own.getName() + " §fproposed an alliance (7-day lock)! Your Leader can accept via §d/f ally " + own.getName() + "§f.");
		}
	}

	public void setNeutral(ServerPlayer player, String targetFactionName, MinecraftServer server) {
		Faction own = getPlayerFaction(player.getUUID());
		if (own == null || own.getRole(player.getUUID()) != FactionRole.LEADER) {
			I18n.sendChat(player,
				"§c✖ Seul le Chef de faction peut modifier la diplomatie.",
				"§c✖ Only the Faction Leader can change diplomacy.");
			return;
		}
		Faction target = getFactionByName(targetFactionName);
		if (target == null || target.getId().equals(own.getId())) {
			I18n.sendChat(player, "§c✖ Faction cible invalide.", "§c✖ Invalid target faction.");
			return;
		}
		if (!checkAllianceLockNotBlocking(player, own, target)) {
			return;
		}
		RelationType prev = getRelation(own.getId(), target.getId());
		if (prev == RelationType.NEUTRAL) {
			I18n.sendChat(player,
				"§e⚠ Vous êtes déjà neutres envers §6" + target.getName() + "§e.",
				"§e⚠ You are already neutral toward §6" + target.getName() + "§e.");
			return;
		}
		String key = FactionRelation.pairKey(own.getId(), target.getId());
		relationsByPair.remove(key);
		ctx.db().saveRelation(new FactionRelation(own.getId(), target.getId(), RelationType.NEUTRAL, 0L));

		broadcastToFaction(own, server,
			"§e[Diplomatie] §fVotre faction est désormais §7Neutre §fenvers §e" + target.getName() + "§f.",
			"§e[Diplomacy] §fYour faction is now §7Neutral §ftoward §e" + target.getName() + "§f.");
		broadcastToFaction(target, server,
			"§e[Diplomatie] §fLa faction §e" + own.getName() + " §fa rompu sa relation et passe en §7Neutre§f.",
			"§e[Diplomacy] §fFaction §e" + own.getName() + " §fset relations with you to §7Neutral§f.");
	}

	public void declareEnemy(ServerPlayer player, String targetFactionName, MinecraftServer server) {
		Faction own = getPlayerFaction(player.getUUID());
		if (own == null || own.getRole(player.getUUID()) != FactionRole.LEADER) {
			I18n.sendChat(player,
				"§c✖ Seul le Chef de faction peut déclarer une guerre.",
				"§c✖ Only the Faction Leader can declare war.");
			return;
		}
		Faction target = getFactionByName(targetFactionName);
		if (target == null || target.getId().equals(own.getId())) {
			I18n.sendChat(player, "§c✖ Faction cible invalide.", "§c✖ Invalid target faction.");
			return;
		}
		if (!checkAllianceLockNotBlocking(player, own, target)) {
			return;
		}
		if (getRelation(own.getId(), target.getId()) == RelationType.ENEMY) {
			I18n.sendChat(player,
				"§c⚠ Vous êtes déjà en guerre contre §e" + target.getName() + "§c.",
				"§c⚠ You are already at war with §e" + target.getName() + "§c.");
			return;
		}
		FactionRelation rel = new FactionRelation(own.getId(), target.getId(), RelationType.ENEMY, 0L);
		relationsByPair.put(FactionRelation.pairKey(own.getId(), target.getId()), rel);
		ctx.db().saveRelation(rel);

		I18n.broadcast(server,
			"§4§l[Guerre] §cLa faction §e" + own.getName() + " §ca déclaré la faction §e" + target.getName() + " §ccomme §4ENNEMIE §c!",
			"§4§l[War] §cFaction §e" + own.getName() + " §cdeclared §e" + target.getName() + " §cas an §4ENEMY§c!"
		);
	}

	public void openFactionBank(ServerPlayer player) {
		openFactionBank(player, 1);
	}

	public void openFactionBank(ServerPlayer player, int requestedTab) {
		if (ctx.combat().isInCombat(player.getUUID()) || ctx.duels().isInDuel(player.getUUID())) {
			I18n.sendChat(player,
				"§c✖ Impossible d'accéder à la banque de faction en combat ou en duel !",
				"§c✖ Cannot open faction bank while in combat or in a duel!");
			return;
		}
		Faction f = getPlayerFaction(player.getUUID());
		if (f == null) {
			I18n.sendChat(player, "§c✖ Vous n'êtes dans aucune faction.", "§c✖ You are not in any faction.");
			return;
		}
		FactionRole role = f.getRole(player.getUUID());
		if (role == null || !role.canAccessFactionBank()) {
			I18n.sendChat(player,
				"§c✖ Les Recrues n'ont pas accès à la banque d'objets de la faction !",
				"§c✖ Recruits cannot access the faction item bank!");
			return;
		}

		int bankTier = f.getBankTier();
		int tab = (requestedTab == 2) ? 2 : 1;
		if (tab == 2 && bankTier < 2) {
			I18n.sendChat(player,
				"§c✖ Le 2ème onglet de la banque (108 slots) n'est pas encore débloqué ! Débloquez-le dans §e/f menu§c.",
				"§c✖ Bank Tab 2 (108 slots) is not unlocked yet! Unlock it in §e/f menu§c.");
			tab = 1;
		}

		String factionId = f.getId();
		HolderLookup.Provider reg = player.registryAccess();

		SimpleContainer backingTab1 = sharedBanks.computeIfAbsent(factionId, id -> {
			AutoSaveContainer c = new AutoSaveContainer(54, changed -> {
				Faction cur = factionsById.get(id);
				if (cur != null) {
					cur.setBankBase64(ItemStackSerializer.serializeContainer(changed, reg));
					ctx.db().saveFaction(cur);
				}
			});
			ItemStackSerializer.deserializeIntoContainer(f.getBankBase64(), c, reg);
			c.markReady();
			return c;
		});

		final boolean isTab2 = (tab == 2);
		SimpleContainer activeBacking;
		if (isTab2) {
			activeBacking = sharedBanksTab2.computeIfAbsent(factionId, id -> {
				AutoSaveContainer c = new AutoSaveContainer(54, changed -> {
					Faction cur = factionsById.get(id);
					if (cur != null) {
						cur.setBankTab2Base64(ItemStackSerializer.serializeContainer(changed, reg));
						ctx.db().saveFaction(cur);
					}
				});
				ItemStackSerializer.deserializeIntoContainer(f.getBankTab2Base64(), c, reg);
				c.markReady();
				return c;
			});
		} else {
			activeBacking = backingTab1;
		}

		final int rows = (bankTier == 0) ? 3 : 6;
		final MenuType<?> menuType = (rows == 3) ? MenuType.GENERIC_9x3 : MenuType.GENERIC_9x6;
		final Container viewContainer = (rows == 3) ? new FirstNContainerView(activeBacking, 27) : activeBacking;
		boolean en = I18n.isEn(player);
		final String title;
		if (bankTier >= 2) {
			title = en
				? ("§6Faction Bank [Tab " + tab + "/2]: " + f.getName())
				: ("§6Banque de Faction [Onglet " + tab + "/2] : " + f.getName());
		} else {
			title = en
				? ("§6Faction Bank (" + (rows * 9) + " slots): " + f.getName())
				: ("§6Banque de Faction (" + (rows * 9) + " slots) : " + f.getName());
		}

		player.openMenu(new SimpleMenuProvider(
			(syncId, inv, p) -> new ChestMenu(menuType, syncId, inv, viewContainer, rows) {
				@Override
				public boolean stillValid(Player checkPlayer) {
					if (ctx.combat().isInCombat(checkPlayer.getUUID()) || ctx.duels().isInDuel(checkPlayer.getUUID())) {
						return false;
					}
					Faction currentFaction = getPlayerFaction(checkPlayer.getUUID());
					if (currentFaction == null || !currentFaction.getId().equals(factionId)) {
						return false;
					}
					FactionRole r = currentFaction.getRole(checkPlayer.getUUID());
					return r != null && r.canAccessFactionBank();
				}

				@Override
				public void removed(Player closingPlayer) {
					super.removed(closingPlayer);
					Faction cur = factionsById.get(factionId);
					if (cur != null) {
						if (isTab2) {
							cur.setBankTab2Base64(ItemStackSerializer.serializeContainer(activeBacking, closingPlayer.registryAccess()));
						} else {
							cur.setBankBase64(ItemStackSerializer.serializeContainer(activeBacking, closingPlayer.registryAccess()));
						}
						ctx.db().saveFaction(cur);
					}
				}
			},
			Component.literal(title)
		));
	}

	public void flushAllFactionBanks(HolderLookup.Provider registries) {
		for (var entry : sharedBanks.entrySet()) {
			Faction f = factionsById.get(entry.getKey());
			if (f != null) {
				f.setBankBase64(ItemStackSerializer.serializeContainer(entry.getValue(), registries));
				ctx.db().saveFaction(f);
			}
		}
		for (var entry : sharedBanksTab2.entrySet()) {
			Faction f = factionsById.get(entry.getKey());
			if (f != null) {
				f.setBankTab2Base64(ItemStackSerializer.serializeContainer(entry.getValue(), registries));
				ctx.db().saveFaction(f);
			}
		}
	}

	public void depositMoney(ServerPlayer player, double amount, MinecraftServer server) {
		if (amount <= 0 || Double.isNaN(amount) || Double.isInfinite(amount)) {
			I18n.sendChat(player, "§c✖ Montant invalide.", "§c✖ Invalid amount.");
			return;
		}
		Faction f = getPlayerFaction(player.getUUID());
		if (f == null) {
			I18n.sendChat(player, "§c✖ Vous n'êtes dans aucune faction.", "§c✖ You are not in any faction.");
			return;
		}
		PlayerProfile profile = ctx.players().getOrCreate(player);
		if (!profile.withdrawBalance(amount)) {
			I18n.sendChat(player,
				"§c✖ Solde personnel insuffisant (§e" + ModUtil.formatMoney(profile.getBalance()) + "§c).",
				"§c✖ Insufficient personal balance (§e" + ModUtil.formatMoney(profile.getBalance()) + "§c).");
			return;
		}
		f.deposit(amount);
		ctx.db().savePlayer(profile);
		ctx.db().saveFaction(f);

		broadcastToFaction(f, server,
			"§6[Trésorerie] §e" + player.getScoreboardName() + " §fa déposé §a" + ModUtil.formatMoney(amount) + " §f(Solde : §6" + ModUtil.formatMoney(f.getBalance()) + "§f).",
			"§6[Treasury] §e" + player.getScoreboardName() + " §fdeposited §a" + ModUtil.formatMoney(amount) + " §f(Balance: §6" + ModUtil.formatMoney(f.getBalance()) + "§f).");
	}

	public void withdrawMoney(ServerPlayer player, double amount, MinecraftServer server) {
		if (amount <= 0 || Double.isNaN(amount) || Double.isInfinite(amount)) {
			I18n.sendChat(player, "§c✖ Montant invalide.", "§c✖ Invalid amount.");
			return;
		}
		Faction f = getPlayerFaction(player.getUUID());
		if (f == null) {
			I18n.sendChat(player, "§c✖ Vous n'êtes dans aucune faction.", "§c✖ You are not in any faction.");
			return;
		}
		FactionRole role = f.getRole(player.getUUID());
		boolean allowed = role == FactionRole.LEADER || (role == FactionRole.OFFICER && f.isOfficerCanWithdraw());
		if (!allowed) {
			I18n.sendChat(player,
				"§c✖ Seul le Chef (et les Officiers si autorisés) peut retirer de l'argent de la trésorerie !",
				"§c✖ Only the Leader (and Officers if allowed) can withdraw money from the treasury!");
			return;
		}
		if (!f.withdraw(amount)) {
			I18n.sendChat(player,
				"§c✖ Trésorerie de faction insuffisante (§e" + ModUtil.formatMoney(f.getBalance()) + "§c).",
				"§c✖ Insufficient faction treasury (§e" + ModUtil.formatMoney(f.getBalance()) + "§c).");
			return;
		}
		PlayerProfile profile = ctx.players().getOrCreate(player);
		profile.addBalance(amount);
		ctx.db().savePlayer(profile);
		ctx.db().saveFaction(f);

		broadcastToFaction(f, server,
			"§6[Trésorerie] §e" + player.getScoreboardName() + " §fa retiré §c" + ModUtil.formatMoney(amount) + " §f(Solde : §6" + ModUtil.formatMoney(f.getBalance()) + "§f).",
			"§6[Treasury] §e" + player.getScoreboardName() + " §fwithdrew §c" + ModUtil.formatMoney(amount) + " §f(Balance: §6" + ModUtil.formatMoney(f.getBalance()) + "§f).");
	}

	public void showMoneyBalance(ServerPlayer player) {
		Faction f = getPlayerFaction(player.getUUID());
		if (f == null) {
			I18n.sendChat(player, "§c✖ Vous n'êtes dans aucune faction.", "§c✖ You are not in any faction.");
			return;
		}
		I18n.sendChat(player,
			"§6✦ Trésorerie de §e" + f.getName() + " §6: §a" + ModUtil.formatMoney(f.getBalance()),
			"§6✦ §e" + f.getName() + " §6Treasury: §a" + ModUtil.formatMoney(f.getBalance()));
	}

	public void setOfficerWithdrawPermission(ServerPlayer leader, boolean enabled) {
		Faction f = getPlayerFaction(leader.getUUID());
		if (f == null || f.getRole(leader.getUUID()) != FactionRole.LEADER) {
			I18n.sendChat(leader,
				"§c✖ Seul le Chef peut modifier cette permission.",
				"§c✖ Only the Leader can modify this permission.");
			return;
		}
		f.setOfficerCanWithdraw(enabled);
		ctx.db().saveFaction(f);
		I18n.sendChat(leader,
			"§a✔ Retrait trésorerie pour les Officiers : " + (enabled ? "§aAutorisé" : "§cDésactivé"),
			"§a✔ Officer treasury withdrawal: " + (enabled ? "§aAllowed" : "§cDisabled"));
	}

	public void showFactionInfo(ServerPlayer viewer, String optionalName) {
		Lang lang = I18n.langOf(viewer);
		boolean en = (lang == Lang.EN);
		Faction f = (optionalName == null || optionalName.isBlank())
			? getPlayerFaction(viewer.getUUID())
			: getFactionByName(optionalName);
		if (f == null) {
			I18n.sendChat(viewer, "§c✖ Faction introuvable.", "§c✖ Faction not found.");
			return;
		}
		PlayerProfile leaderProf = ctx.players().getByUuid(f.getLeaderUuid());
		String leaderName = leaderProf != null ? leaderProf.getName() : (en ? "Unknown" : "Inconnu");
		int claimsCount = ctx.claims().countFactionClaims(f.getId());
		int curPower = getTotalFactionPower(f);
		int maxPower = getMaxFactionPower(f);
		int maxClaims = ClaimPricing.calculateMaxClaimsFromPower(curPower, ctx.config());

		List<String> memberFormatted = new ArrayList<>();
		for (var e : f.getMembers().entrySet()) {
			PlayerProfile mp = ctx.players().getByUuid(e.getKey());
			String mName = mp != null ? mp.getName() : e.getKey().toString().substring(0, 8);
			memberFormatted.add(e.getValue().getColoredName(lang) + " §f" + mName);
		}

		ModUtil.sendChat(viewer, "§8§m----------------------------------------");
		I18n.sendChat(viewer,
			"§6§lFaction " + f.getName() + " §7— Chef : §c" + leaderName,
			"§6§lFaction " + f.getName() + " §7— Leader: §c" + leaderName);
		I18n.sendChat(viewer,
			"§7Gloire cumulée : §e" + getTotalFactionGlory(f) + " §8| §7Trésorerie : §a" + ModUtil.formatMoney(f.getBalance()),
			"§7Total Glory: §e" + getTotalFactionGlory(f) + " §8| §7Treasury: §a" + ModUtil.formatMoney(f.getBalance()));
		I18n.sendChat(viewer,
			"§7Power Faction : §b" + curPower + " / " + maxPower + " §8| §7Territoires : §b" + claimsCount + " / " + maxClaims + " chunks",
			"§7Faction Power: §b" + curPower + " / " + maxPower + " §8| §7Claims: §b" + claimsCount + " / " + maxClaims + " chunks");
		I18n.sendChat(viewer,
			"§7Membres (" + f.getMembers().size() + "/" + f.getMaxMembersAllowed() + ") : " + String.join("§7, ", memberFormatted),
			"§7Members (" + f.getMembers().size() + "/" + f.getMaxMembersAllowed() + "): " + String.join("§7, ", memberFormatted));
		ModUtil.sendChat(viewer, "§8§m----------------------------------------");
	}
}
