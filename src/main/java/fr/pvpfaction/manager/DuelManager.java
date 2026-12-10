package fr.pvpfaction.manager;

import fr.pvpfaction.ModContext;
import fr.pvpfaction.i18n.I18n;
import fr.pvpfaction.i18n.Lang;
import fr.pvpfaction.model.PlayerProfile;
import fr.pvpfaction.util.ModUtil;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class DuelManager {
	public record DuelInvite(
		UUID challengerUuid,
		String challengerName,
		UUID targetUuid,
		double bet,
		long expiresAtMs
	) {
	}

	public record ActiveDuel(
		UUID playerA,
		String nameA,
		UUID playerB,
		String nameB,
		double betEach,
		long startedAtMs
	) {
		public UUID getOpponent(UUID player) {
			if (playerA.equals(player)) return playerB;
			if (playerB.equals(player)) return playerA;
			return null;
		}
	}

	public static final String DUEL_KIT_NBT_TAG = "pvpfaction_duel_item";

	private final ModContext ctx;
	private final Map<UUID, Map<UUID, DuelInvite>> pendingInvites = new ConcurrentHashMap<>();
	private final Map<UUID, ActiveDuel> activeDuels = new ConcurrentHashMap<>();

	public DuelManager(ModContext ctx) {
		this.ctx = ctx;
	}

	public boolean isInDuel(UUID playerUuid) {
		return activeDuels.containsKey(playerUuid);
	}

	public ActiveDuel getActiveDuel(UUID playerUuid) {
		return activeDuels.get(playerUuid);
	}

	public boolean areOpponentsInActiveDuel(UUID uuid1, UUID uuid2) {
		ActiveDuel duel = activeDuels.get(uuid1);
		return duel != null && uuid2.equals(duel.getOpponent(uuid1));
	}

	public static boolean isInventoryCompletelyEmpty(ServerPlayer player) {
		for (ItemStack s : player.getInventory().getNonEquipmentItems()) {
			if (!s.isEmpty()) {
				return false;
			}
		}
		for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.OFFHAND}) {
			if (!player.getItemBySlot(slot).isEmpty()) {
				return false;
			}
		}
		if (player.containerMenu != null && !player.containerMenu.getCarried().isEmpty()) {
			return false;
		}
		return true;
	}

	public static void wipeAllEquipmentAndInventory(ServerPlayer player) {
		if (player.containerMenu != null) {
			player.containerMenu.setCarried(ItemStack.EMPTY);
		}
		player.closeContainer();
		var nonEquip = player.getInventory().getNonEquipmentItems();
		for (int i = 0; i < nonEquip.size(); i++) {
			nonEquip.set(i, ItemStack.EMPTY);
		}
		for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.OFFHAND}) {
			player.setItemSlot(slot, ItemStack.EMPTY);
		}
		player.inventoryMenu.broadcastFullState();
	}

	public static boolean isDuelKitStack(ItemStack stack) {
		if (stack.isEmpty()) {
			return false;
		}
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		if (data == null) {
			return false;
		}
		return data.copyTag().getBooleanOr(DUEL_KIT_NBT_TAG, false);
	}

	private static ItemStack tagDuelStack(ItemStack stack) {
		CompoundTag tag = new CompoundTag();
		tag.putBoolean(DUEL_KIT_NBT_TAG, true);
		stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
		return stack;
	}

	private static void addEnchant(HolderLookup.Provider registries, ItemStack stack, ResourceKey<Enchantment> key, int level) {
		Optional<Holder.Reference<Enchantment>> holder = registries.lookupOrThrow(Registries.ENCHANTMENT).get(key);
		holder.ifPresent(h -> stack.enchant(h, level));
	}

	private static ItemStack makeArmorPiece(HolderLookup.Provider registries, Item item, String translationKey) {
		ItemStack s = new ItemStack(item);
		s.set(DataComponents.CUSTOM_NAME, Component.translatable(translationKey));
		addEnchant(registries, s, Enchantments.PROTECTION, 4);
		addEnchant(registries, s, Enchantments.UNBREAKING, 3);
		return tagDuelStack(s);
	}

	public void equipStandardDuelKit(ServerPlayer player) {
		wipeAllEquipmentAndInventory(player);
		HolderLookup.Provider reg = player.registryAccess();

		player.setItemSlot(EquipmentSlot.HEAD, makeArmorPiece(reg, Items.DIAMOND_HELMET, "pvpfaction.duel.helmet"));
		player.setItemSlot(EquipmentSlot.CHEST, makeArmorPiece(reg, Items.DIAMOND_CHESTPLATE, "pvpfaction.duel.chestplate"));
		player.setItemSlot(EquipmentSlot.LEGS, makeArmorPiece(reg, Items.DIAMOND_LEGGINGS, "pvpfaction.duel.leggings"));
		player.setItemSlot(EquipmentSlot.FEET, makeArmorPiece(reg, Items.DIAMOND_BOOTS, "pvpfaction.duel.boots"));

		ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
		sword.set(DataComponents.CUSTOM_NAME, Component.translatable("pvpfaction.duel.sword"));
		addEnchant(reg, sword, Enchantments.SHARPNESS, 5);
		addEnchant(reg, sword, Enchantments.FIRE_ASPECT, 2);
		addEnchant(reg, sword, Enchantments.UNBREAKING, 3);

		ItemStack rod = new ItemStack(Items.FISHING_ROD);
		rod.set(DataComponents.CUSTOM_NAME, Component.translatable("pvpfaction.duel.rod"));
		addEnchant(reg, rod, Enchantments.UNBREAKING, 3);

		ItemStack bow = new ItemStack(Items.BOW);
		bow.set(DataComponents.CUSTOM_NAME, Component.translatable("pvpfaction.duel.bow"));
		addEnchant(reg, bow, Enchantments.POWER, 5);
		addEnchant(reg, bow, Enchantments.FLAME, 1);
		addEnchant(reg, bow, Enchantments.INFINITY, 1);
		addEnchant(reg, bow, Enchantments.UNBREAKING, 3);

		ItemStack gapples = tagDuelStack(new ItemStack(Items.GOLDEN_APPLE, 16));
		ItemStack steaks = tagDuelStack(new ItemStack(Items.COOKED_BEEF, 64));
		ItemStack arrow = tagDuelStack(new ItemStack(Items.ARROW, 1));

		var inv = player.getInventory().getNonEquipmentItems();
		inv.set(0, tagDuelStack(sword));
		inv.set(1, tagDuelStack(rod));
		inv.set(2, tagDuelStack(bow));
		inv.set(3, gapples);
		inv.set(4, steaks);
		inv.set(9, arrow);

		player.removeAllEffects();
		player.clearFire();
		player.setHealth(player.getMaxHealth());
		player.getFoodData().setFoodLevel(20);
		player.getFoodData().setSaturation(20.0F);
		player.inventoryMenu.broadcastFullState();
	}

	public void sendDuelInvite(ServerPlayer challenger, ServerPlayer target, double bet) {
		if (challenger.getUUID().equals(target.getUUID())) {
			I18n.sendChat(challenger,
				"§c✖ Vous ne pouvez pas vous défier vous-même.",
				"§c✖ You cannot challenge yourself.");
			return;
		}
		if (bet < ctx.config().minDuelBet || Double.isNaN(bet) || Double.isInfinite(bet)) {
			I18n.sendChat(challenger,
				"§c✖ Montant de mise invalide.",
				"§c✖ Invalid wager amount.");
			return;
		}
		if (ctx.combat().isInCombat(challenger.getUUID()) || isInDuel(challenger.getUUID())) {
			I18n.sendChat(challenger,
				"§c✖ Vous ne pouvez pas envoyer de duel en étant en combat ou déjà en duel !",
				"§c✖ Cannot send a duel challenge while in combat or already in a duel!");
			return;
		}
		if (ctx.combat().isInCombat(target.getUUID()) || isInDuel(target.getUUID())) {
			I18n.sendChat(challenger,
				"§c✖ Ce joueur est déjà en combat ou en duel !",
				"§c✖ That player is already in combat or in a duel!");
			return;
		}
		if (!isInventoryCompletelyEmpty(challenger)) {
			I18n.sendChat(challenger,
				"§c✖ Votre inventaire, barre d'armure et main secondaire doivent être §l100 % vides§r§c pour envoyer un duel !",
				"§c✖ Your inventory, armor slots, and offhand must be §l100% empty§r§c to send a duel!");
			return;
		}
		PlayerProfile chalProfile = ctx.players().getOrCreate(challenger);
		if (chalProfile.getBalance() + 1e-6 < bet) {
			I18n.sendChat(challenger,
				"§c✖ Vous ne possédez pas §e" + ModUtil.formatMoney(bet) + " §cpour cette mise !",
				"§c✖ You do not have §e" + ModUtil.formatMoney(bet) + " §cfor this wager!");
			return;
		}

		long expires = System.currentTimeMillis() + (ctx.config().duelRequestExpireSeconds * 1000L);
		DuelInvite invite = new DuelInvite(challenger.getUUID(), challenger.getScoreboardName(), target.getUUID(), bet, expires);
		pendingInvites.computeIfAbsent(target.getUUID(), k -> new ConcurrentHashMap<>()).put(challenger.getUUID(), invite);

		I18n.sendChat(challenger,
			"§a✔ Défi en duel envoyé à §e" + target.getScoreboardName() + " §aavec une mise de §6" + ModUtil.formatMoney(bet) + "§a.",
			"§a✔ Duel challenge sent to §e" + target.getScoreboardName() + " §awith a §6" + ModUtil.formatMoney(bet) + " §awager.");
		I18n.sendChat(target,
			"§6§l[Duel] §e" + challenger.getScoreboardName() + " §fvous défie en duel Kit P4U3 avec une mise de §6" + ModUtil.formatMoney(bet) + " §f(Gain total : §a" + ModUtil.formatMoney(bet * 2.0) + "§f) !",
			"§6§l[Duel] §e" + challenger.getScoreboardName() + " §fchallenges you to a Full P4U3 Duel with a §6" + ModUtil.formatMoney(bet) + " §fwager (Total prize: §a" + ModUtil.formatMoney(bet * 2.0) + "§f)!");
		I18n.sendChat(target,
			"§7Vide intégralement ton inventaire/armure/offhand puis tape §a/duel accept " + challenger.getScoreboardName() + " §7ou §c/duel deny " + challenger.getScoreboardName(),
			"§7Completely empty your inventory/armor/offhand then type §a/duel accept " + challenger.getScoreboardName() + " §7or §c/duel deny " + challenger.getScoreboardName());
	}

	public void acceptDuel(ServerPlayer target, ServerPlayer challenger, MinecraftServer server) {
		Map<UUID, DuelInvite> map = pendingInvites.get(target.getUUID());
		DuelInvite invite = map != null ? map.remove(challenger.getUUID()) : null;
		if (invite == null || System.currentTimeMillis() >= invite.expiresAtMs()) {
			I18n.sendChat(target,
				"§c✖ Aucune demande de duel valide de la part de §e" + challenger.getScoreboardName() + "§c.",
				"§c✖ No valid duel request from §e" + challenger.getScoreboardName() + "§c.");
			return;
		}

		if (ctx.combat().isInCombat(challenger.getUUID()) || ctx.combat().isInCombat(target.getUUID())
			|| isInDuel(challenger.getUUID()) || isInDuel(target.getUUID())) {
			I18n.sendChat(target,
				"§c✖ Impossible de lancer le duel : l'un des joueurs est en combat ou déjà en duel.",
				"§c✖ Cannot start duel: one of the players is in combat or already in a duel.");
			return;
		}
		if (challenger.level() != target.level() || challenger.distanceToSqr(target) > 40.0 * 40.0) {
			I18n.sendChat(target,
				"§c✖ Vous devez être à moins de 40 blocs de §e" + challenger.getScoreboardName() + " §cpour démarrer le duel sur place !",
				"§c✖ You must be within 40 blocks of §e" + challenger.getScoreboardName() + " §cto start the duel!");
			return;
		}
		if (!isInventoryCompletelyEmpty(challenger)) {
			I18n.sendChat(target,
				"§c✖ L'inventaire/armure/offhand de §e" + challenger.getScoreboardName() + " §cn'est plus 100 % vide !",
				"§c✖ §e" + challenger.getScoreboardName() + "'s §cinventory/armor/offhand is no longer 100% empty!");
			I18n.sendChat(challenger,
				"§c✖ Duel annulé : votre inventaire/armure/offhand n'est plus 100 % vide !",
				"§c✖ Duel cancelled: your inventory/armor/offhand is no longer 100% empty!");
			return;
		}
		if (!isInventoryCompletelyEmpty(target)) {
			I18n.sendChat(target,
				"§c✖ Votre inventaire, barre d'armure et main secondaire doivent être §l100 % vides§r§c pour accepter un duel !",
				"§c✖ Your inventory, armor slots, and offhand must be §l100% empty§r§c to accept a duel!");
			return;
		}

		double bet = invite.bet();
		PlayerProfile pChal = ctx.players().getOrCreate(challenger);
		PlayerProfile pTarg = ctx.players().getOrCreate(target);
		if (pChal.getBalance() + 1e-6 < bet) {
			I18n.sendChat(target,
				"§c✖ §e" + challenger.getScoreboardName() + " §cn'a plus les fonds suffisants pour la mise !",
				"§c✖ §e" + challenger.getScoreboardName() + " §cno longer has enough funds for the wager!");
			return;
		}
		if (pTarg.getBalance() + 1e-6 < bet) {
			I18n.sendChat(target,
				"§c✖ Vous n'avez pas §e" + ModUtil.formatMoney(bet) + " §cpour couvrir la mise !",
				"§c✖ You do not have §e" + ModUtil.formatMoney(bet) + " §cto cover the wager!");
			return;
		}

		pChal.withdrawBalance(bet);
		pTarg.withdrawBalance(bet);
		ctx.db().savePlayer(pChal);
		ctx.db().savePlayer(pTarg);

		ctx.teleports().cancelWarmup(challenger, null);
		ctx.teleports().cancelWarmup(target, null);

		ActiveDuel active = new ActiveDuel(
			challenger.getUUID(), challenger.getScoreboardName(),
			target.getUUID(), target.getScoreboardName(),
			bet, System.currentTimeMillis()
		);
		activeDuels.put(challenger.getUUID(), active);
		activeDuels.put(target.getUUID(), active);

		equipStandardDuelKit(challenger);
		equipStandardDuelKit(target);

		I18n.broadcast(server,
			"§6§l[Duel] §e" + challenger.getScoreboardName() + " §7affronte §e" + target.getScoreboardName()
				+ " §7en Kit Full P4U3 (Cagnotte : §a" + ModUtil.formatMoney(bet * 2.0) + "§7) !",
			"§6§l[Duel] §e" + challenger.getScoreboardName() + " §7is dueling §e" + target.getScoreboardName()
				+ " §7in Full P4U3 Kit (Prize pool: §a" + ModUtil.formatMoney(bet * 2.0) + "§7)!"
		);
	}

	public void denyDuel(ServerPlayer target, String challengerName, MinecraftServer server) {
		Map<UUID, DuelInvite> map = pendingInvites.get(target.getUUID());
		if (map == null || map.isEmpty()) {
			I18n.sendChat(target,
				"§c✖ Vous n'avez aucune invitation de duel en attente.",
				"§c✖ You have no pending duel invitations.");
			return;
		}
		DuelInvite found = null;
		for (DuelInvite inv : map.values()) {
			if (inv.challengerName().equalsIgnoreCase(challengerName)) {
				found = inv;
				break;
			}
		}
		if (found == null) {
			I18n.sendChat(target,
				"§c✖ Aucune invitation de duel de §e" + challengerName + "§c.",
				"§c✖ No duel invitation from §e" + challengerName + "§c.");
			return;
		}
		map.remove(found.challengerUuid());
		I18n.sendChat(target,
			"§e✖ Duel de §6" + found.challengerName() + " §erefusé.",
			"§e✖ Declined §6" + found.challengerName() + "'s §eduel.");
		ServerPlayer chal = server.getPlayerList().getPlayer(found.challengerUuid());
		if (chal != null) {
			I18n.sendChat(chal,
				"§c✖ §e" + target.getScoreboardName() + " §ca refusé votre défi en duel.",
				"§c✖ §e" + target.getScoreboardName() + " §cdeclined your duel challenge.");
		}
	}

	public void endDuelWithWinner(ActiveDuel duel, UUID winnerUuid, UUID loserUuid, String reasonFr, String reasonEn, MinecraftServer server) {
		if (activeDuels.remove(duel.playerA()) == null && activeDuels.remove(duel.playerB()) == null) {
			return;
		}
		activeDuels.remove(duel.playerA());
		activeDuels.remove(duel.playerB());

		ServerPlayer onlineWinner = server.getPlayerList().getPlayer(winnerUuid);
		ServerPlayer onlineLoser = server.getPlayerList().getPlayer(loserUuid);

		if (onlineWinner != null) {
			wipeAllEquipmentAndInventory(onlineWinner);
			onlineWinner.removeAllEffects();
			onlineWinner.clearFire();
			onlineWinner.setHealth(onlineWinner.getMaxHealth());
			onlineWinner.getFoodData().setFoodLevel(20);
		}
		if (onlineLoser != null) {
			wipeAllEquipmentAndInventory(onlineLoser);
			onlineLoser.removeAllEffects();
			onlineLoser.clearFire();
			onlineLoser.setHealth(onlineLoser.getMaxHealth());
			onlineLoser.getFoodData().setFoodLevel(20);
		}

		double totalPrize = duel.betEach() * 2.0;
		PlayerProfile winnerProfile = ctx.players().getByUuid(winnerUuid);
		String winnerName = winnerUuid.equals(duel.playerA()) ? duel.nameA() : duel.nameB();
		String loserName = loserUuid.equals(duel.playerA()) ? duel.nameA() : duel.nameB();

		if (winnerProfile != null && totalPrize > 0) {
			winnerProfile.addBalance(totalPrize);
			ctx.db().savePlayer(winnerProfile);
		}

		I18n.broadcast(server, lang -> lang == Lang.EN
			? "§6§l[Duel] §a" + winnerName + " §fdefeated §c" + loserName + " §f(" + reasonEn + ") and won §6" + ModUtil.formatMoney(totalPrize) + "§f!"
			: "§6§l[Duel] §a" + winnerName + " §fa vaincu §c" + loserName + " §f(" + reasonFr + ") et remporte §6" + ModUtil.formatMoney(totalPrize) + " §f!");
	}

	public boolean handlePotentialLethalDamage(ServerPlayer dyingPlayer, MinecraftServer server) {
		ActiveDuel duel = activeDuels.get(dyingPlayer.getUUID());
		if (duel == null) {
			return false;
		}
		UUID loserUuid = dyingPlayer.getUUID();
		UUID winnerUuid = duel.getOpponent(loserUuid);
		endDuelWithWinner(duel, winnerUuid, loserUuid, "K.O.", "K.O.", server);
		ctx.teleports().teleportToSpawnImmediate(dyingPlayer, server);
		return true;
	}

	public void handleDisconnect(ServerPlayer quittingPlayer, MinecraftServer server) {
		ActiveDuel duel = activeDuels.get(quittingPlayer.getUUID());
		if (duel == null) {
			return;
		}
		wipeAllEquipmentAndInventory(quittingPlayer);
		UUID loserUuid = quittingPlayer.getUUID();
		UUID winnerUuid = duel.getOpponent(loserUuid);
		endDuelWithWinner(duel, winnerUuid, loserUuid, "déconnexion", "disconnect", server);
	}

	public void forfeitDuel(ServerPlayer player, MinecraftServer server) {
		ActiveDuel duel = activeDuels.get(player.getUUID());
		if (duel == null) {
			I18n.sendChat(player,
				"§c✖ Vous n'êtes pas en duel actuellement.",
				"§c✖ You are not currently in a duel.");
			return;
		}
		UUID loserUuid = player.getUUID();
		UUID winnerUuid = duel.getOpponent(loserUuid);
		endDuelWithWinner(duel, winnerUuid, loserUuid, "abandon", "forfeit", server);
		ctx.teleports().teleportToSpawnImmediate(player, server);
	}

	public void shutdownCleanup(MinecraftServer server) {
		for (ActiveDuel duel : activeDuels.values()) {
			ServerPlayer pA = server.getPlayerList().getPlayer(duel.playerA());
			ServerPlayer pB = server.getPlayerList().getPlayer(duel.playerB());
			if (pA != null) wipeAllEquipmentAndInventory(pA);
			if (pB != null) wipeAllEquipmentAndInventory(pB);
			PlayerProfile profA = ctx.players().getByUuid(duel.playerA());
			PlayerProfile profB = ctx.players().getByUuid(duel.playerB());
			if (profA != null && duel.betEach() > 0) {
				profA.addBalance(duel.betEach());
				ctx.db().savePlayer(profA);
			}
			if (profB != null && duel.betEach() > 0) {
				profB.addBalance(duel.betEach());
				ctx.db().savePlayer(profB);
			}
		}
		activeDuels.clear();
	}

	public boolean isCommandBlockedInDuel(ServerPlayer player, String rawCommand) {
		if (!isInDuel(player.getUUID())) {
			return false;
		}
		String norm = rawCommand.trim().toLowerCase(Locale.ROOT);
		if (norm.startsWith("/")) {
			norm = norm.substring(1).trim();
		}
		return !(norm.equals("duel abandon") || norm.startsWith("admin ") || norm.startsWith("lang"));
	}
}
