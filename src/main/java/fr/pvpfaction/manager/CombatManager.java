package fr.pvpfaction.manager;

import fr.pvpfaction.ModContext;
import fr.pvpfaction.config.ModConfig;
import fr.pvpfaction.i18n.I18n;
import fr.pvpfaction.model.PlayerProfile;
import fr.pvpfaction.network.PvpNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class CombatManager {
	public record CombatTag(long expiresAtMs, UUID lastAttackerUuid, String lastAttackerName) {
	}

	private final ModContext ctx;
	private final Map<UUID, CombatTag> activeTags = new ConcurrentHashMap<>();
	private int syncTickCounter = 0;

	public CombatManager(ModContext ctx) {
		this.ctx = ctx;
	}

	public boolean isInCombat(UUID playerUuid) {
		CombatTag tag = activeTags.get(playerUuid);
		if (tag == null) {
			return false;
		}
		if (System.currentTimeMillis() >= tag.expiresAtMs()) {
			activeTags.remove(playerUuid);
			return false;
		}
		return true;
	}

	public int getRemainingCombatSeconds(UUID playerUuid) {
		CombatTag tag = activeTags.get(playerUuid);
		if (tag == null) {
			return 0;
		}
		long diff = tag.expiresAtMs() - System.currentTimeMillis();
		if (diff <= 0) {
			activeTags.remove(playerUuid);
			return 0;
		}
		return (int) Math.ceil(diff / 1000.0);
	}

	public CombatTag getTag(UUID playerUuid) {
		return isInCombat(playerUuid) ? activeTags.get(playerUuid) : null;
	}

	public void tagPlayers(ServerPlayer attacker, ServerPlayer victim) {
		if (attacker.getUUID().equals(victim.getUUID())) {
			return;
		}
		if (ctx.duels().isInDuel(attacker.getUUID()) || ctx.duels().isInDuel(victim.getUUID())) {
			return;
		}
		long durationMs = ctx.config().combatTagDurationSeconds * 1000L;
		long expires = System.currentTimeMillis() + durationMs;

		boolean attackerWasTagged = isInCombat(attacker.getUUID());
		boolean victimWasTagged = isInCombat(victim.getUUID());

		activeTags.put(attacker.getUUID(), new CombatTag(expires, victim.getUUID(), victim.getScoreboardName()));
		activeTags.put(victim.getUUID(), new CombatTag(expires, attacker.getUUID(), attacker.getScoreboardName()));

		cancelEgaIfEating(attacker);
		cancelEgaIfEating(victim);

		ctx.teleports().cancelWarmup(attacker, I18n.pick(attacker,
			"§c✖ Téléportation annulée : vous êtes entré en combat !",
			"§c✖ Teleport cancelled: you entered combat!"));
		ctx.teleports().cancelWarmup(victim, I18n.pick(victim,
			"§c✖ Téléportation annulée : vous êtes entré en combat !",
			"§c✖ Teleport cancelled: you entered combat!"));

		int sec = ctx.config().combatTagDurationSeconds;
		if (!attackerWasTagged) {
			I18n.sendChat(attacker,
				"§c⚔ Vous êtes désormais en combat avec §e" + victim.getScoreboardName() + " §cpendant §e" + sec + "s §c! Ne vous déconnectez pas.",
				"§c⚔ You are now in combat with §e" + victim.getScoreboardName() + " §cfor §e" + sec + "s§c! Do not log out.");
		}
		if (!victimWasTagged) {
			I18n.sendChat(victim,
				"§c⚔ Vous êtes désormais en combat avec §e" + attacker.getScoreboardName() + " §cpendant §e" + sec + "s §c! Ne vous déconnectez pas.",
				"§c⚔ You are now in combat with §e" + attacker.getScoreboardName() + " §cfor §e" + sec + "s§c! Do not log out.");
		}

		syncClientState(attacker);
		syncClientState(victim);
	}

	private void cancelEgaIfEating(ServerPlayer player) {
		if (player.isUsingItem() && player.getUseItem().is(Items.ENCHANTED_GOLDEN_APPLE)) {
			player.stopUsingItem();
			playBlockedAlertAndNotify(player, I18n.pick(player,
				"§c§l✖ Consommation annulée : Pomme Cheat interdite en combat !",
				"§c§l✖ Consumption cancelled: Notch Apple forbidden in combat!"));
		}
	}

	public void playBlockedAlertAndNotify(ServerPlayer player, String redActionBarMsg) {
		fr.pvpfaction.util.ModUtil.sendActionBar(player, redActionBarMsg);
		player.connection.send(new ClientboundSoundPacket(
			SoundEvents.NOTE_BLOCK_BASS,
			SoundSource.PLAYERS,
			player.getX(),
			player.getY(),
			player.getZ(),
			1.0F,
			0.5F,
			player.getRandom().nextLong()
		));
	}

	public void untag(UUID playerUuid, MinecraftServer server, boolean notify) {
		CombatTag removed = activeTags.remove(playerUuid);
		if (removed != null && server != null) {
			ServerPlayer p = server.getPlayerList().getPlayer(playerUuid);
			if (p != null) {
				if (notify) {
					I18n.sendActionBar(p, "§a✔ Vous n'êtes plus en combat.", "§a✔ You are no longer in combat.");
					I18n.sendChat(p, "§a✔ Vous n'êtes plus en état de combat.", "§a✔ You are out of combat.");
				}
				syncClientState(p);
			}
		}
	}

	public void clearOnDeath(UUID playerUuid, ServerPlayer onlinePlayer) {
		activeTags.remove(playerUuid);
		if (onlinePlayer != null) {
			syncClientState(onlinePlayer);
		}
	}

	public void tick(MinecraftServer server) {
		syncTickCounter++;
		if (syncTickCounter < 20) {
			return;
		}
		syncTickCounter = 0;

		long now = System.currentTimeMillis();
		for (var entry : activeTags.entrySet()) {
			UUID uuid = entry.getKey();
			CombatTag tag = entry.getValue();
			ServerPlayer player = server.getPlayerList().getPlayer(uuid);
			if (now >= tag.expiresAtMs()) {
				activeTags.remove(uuid);
				if (player != null) {
					I18n.sendActionBar(player, "§a✔ Vous n'êtes plus en combat.", "§a✔ You are no longer in combat.");
					I18n.sendChat(player, "§a✔ Vous n'êtes plus en état de combat.", "§a✔ You are out of combat.");
					syncClientState(player);
				}
			} else if (player != null) {
				int sec = (int) Math.ceil((tag.expiresAtMs() - now) / 1000.0);
				I18n.sendActionBar(player, "§c⚔ En combat : §e" + sec + "s", "§c⚔ In combat: §e" + sec + "s");
				syncClientState(player);
			}
		}
	}

	public int getRemainingEgaCooldownSeconds(UUID playerUuid) {
		PlayerProfile profile = ctx.players().getIfLoaded(playerUuid);
		if (profile == null) {
			return 0;
		}
		long cooldownMs = ctx.config().enchantedGoldenAppleCooldownSeconds * 1000L;
		long elapsed = System.currentTimeMillis() - profile.getLastEgaEpochMs();
		if (elapsed >= cooldownMs) {
			return 0;
		}
		return (int) Math.ceil((cooldownMs - elapsed) / 1000.0);
	}

	public boolean checkCanUseEnchantedGoldenApple(ServerPlayer player, boolean sendFeedback) {
		if (ctx.duels().isInDuel(player.getUUID())) {
			if (sendFeedback) {
				I18n.sendActionBar(player,
					"§c✖ Pomme Dorée Enchantée interdite en duel !",
					"§c✖ Enchanted Golden Apple is forbidden in duels!");
			}
			return false;
		}
		if (isInCombat(player.getUUID())) {
			if (sendFeedback) {
				int rem = getRemainingCombatSeconds(player.getUUID());
				playBlockedAlertAndNotify(player, I18n.pick(player,
					"§c§l✖ Pomme Cheat interdite en combat (" + rem + "s) !",
					"§c§l✖ Notch Apple forbidden in combat (" + rem + "s)!"));
			}
			return false;
		}
		int cdSec = getRemainingEgaCooldownSeconds(player.getUUID());
		if (cdSec > 0) {
			if (sendFeedback) {
				I18n.sendActionBar(player,
					"§e⏳ Pomme Cheat en recharge : encore §6" + cdSec + "s§e.",
					"§e⏳ Notch Apple on cooldown: §6" + cdSec + "s §eremaining.");
			}
			return false;
		}
		return true;
	}

	public void onEnchantedGoldenAppleConsumed(ServerPlayer player, ItemStack stack) {
		PlayerProfile profile = ctx.players().getOrCreate(player);
		profile.setLastEgaEpochMs(System.currentTimeMillis());
		ctx.db().savePlayer(profile);
		int ticks = ctx.config().enchantedGoldenAppleCooldownSeconds * 20;
		if (ticks > 0) {
			player.getCooldowns().addCooldown(stack, ticks);
		}
		int cd = ctx.config().enchantedGoldenAppleCooldownSeconds;
		I18n.sendActionBar(player,
			"§6✦ Pomme Dorée Enchantée consommée (Recharge : " + cd + "s)",
			"§6✦ Enchanted Golden Apple consumed (Cooldown: " + cd + "s)");
		syncClientState(player);
	}

	public void syncClientState(ServerPlayer player) {
		if (ServerPlayNetworking.canSend(player, PvpNetworking.CombatStateSyncPayload.TYPE)) {
			int combatSec = getRemainingCombatSeconds(player.getUUID());
			int egaSec = getRemainingEgaCooldownSeconds(player.getUUID());
			ServerPlayNetworking.send(player, new PvpNetworking.CombatStateSyncPayload(combatSec, egaSec));
		}
	}

	public boolean isCommandBlockedInCombat(ServerPlayer player, String rawCommand) {
		if (!isInCombat(player.getUUID())) {
			return false;
		}
		String normalized = rawCommand.trim().toLowerCase(Locale.ROOT);
		if (normalized.startsWith("/")) {
			normalized = normalized.substring(1).trim();
		}
		ModConfig cfg = ctx.config();
		for (String blocked : cfg.blockedCommandsInCombat) {
			String b = blocked.toLowerCase(Locale.ROOT).trim();
			if (normalized.equals(b) || normalized.startsWith(b + " ")) {
				return true;
			}
		}
		return false;
	}

	public void handleDisconnect(ServerPlayer quittingPlayer, MinecraftServer server) {
		if (ctx.duels().isInDuel(quittingPlayer.getUUID())) {
			ctx.duels().handleDisconnect(quittingPlayer, server);
			activeTags.remove(quittingPlayer.getUUID());
			return;
		}

		CombatTag tag = getTag(quittingPlayer.getUUID());
		if (tag == null) {
			return;
		}
		activeTags.remove(quittingPlayer.getUUID());

		ctx.teleports().recordDeathLocation(quittingPlayer);
		ServerLevel level = (ServerLevel) quittingPlayer.level();
		dropEverythingOnGround(quittingPlayer, level);
		quittingPlayer.setHealth(0.0F);

		UUID killerUuid = tag.lastAttackerUuid();
		PlayerProfile victimProfile = ctx.players().getOrCreate(quittingPlayer);
		PlayerProfile killerProfile = killerUuid != null ? ctx.players().getByUuid(killerUuid) : null;

		I18n.broadcast(server,
			"§4§l[Déco-Combat] §c" + quittingPlayer.getScoreboardName()
				+ " §7s'est déconnecté en combat face à §e" + tag.lastAttackerName()
				+ " §7et a été exécuté sur place !",
			"§4§l[Combat-Log] §c" + quittingPlayer.getScoreboardName()
				+ " §7logged out during combat against §e" + tag.lastAttackerName()
				+ " §7and was executed on the spot!"
		);

		if (killerProfile != null) {
			ServerPlayer onlineKiller = server.getPlayerList().getPlayer(killerUuid);
			ctx.glory().processOpenPvpKill(killerProfile, onlineKiller, victimProfile, null, server);
			ctx.bounties().tryClaimBounty(killerProfile, onlineKiller, victimProfile, server);
		} else {
			victimProfile.incrementDeaths();
			victimProfile.resetKillstreak();
			victimProfile.addPower(-ctx.config().powerLossPerDeath, ctx.config().playerMaxPower);
			ctx.db().savePlayer(victimProfile);
		}
	}

	private void dropEverythingOnGround(ServerPlayer player, ServerLevel level) {
		var nonEquip = player.getInventory().getNonEquipmentItems();
		for (int i = 0; i < nonEquip.size(); i++) {
			ItemStack stack = nonEquip.get(i);
			if (!stack.isEmpty()) {
				spawnDrop(level, player.getX(), player.getY() + 0.5, player.getZ(), stack.copy());
				nonEquip.set(i, ItemStack.EMPTY);
			}
		}
		for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.OFFHAND}) {
			ItemStack eq = player.getItemBySlot(slot);
			if (!eq.isEmpty()) {
				spawnDrop(level, player.getX(), player.getY() + 0.5, player.getZ(), eq.copy());
				player.setItemSlot(slot, ItemStack.EMPTY);
			}
		}
	}

	private void spawnDrop(ServerLevel level, double x, double y, double z, ItemStack stack) {
		ItemEntity entity = new ItemEntity(level, x, y, z, stack);
		entity.setDefaultPickUpDelay();
		level.addFreshEntity(entity);
	}

	public boolean canPlayersPvp(ServerPlayer attacker, ServerPlayer victim, boolean sendFeedback) {
		if (attacker.getUUID().equals(victim.getUUID())) {
			return false;
		}

		boolean attackerInDuel = ctx.duels().isInDuel(attacker.getUUID());
		boolean victimInDuel = ctx.duels().isInDuel(victim.getUUID());
		if (attackerInDuel || victimInDuel) {
			if (ctx.duels().areOpponentsInActiveDuel(attacker.getUUID(), victim.getUUID())) {
				return true;
			}
			if (sendFeedback) {
				I18n.sendActionBar(attacker,
					"§c✖ Ce joueur est isolé dans un duel en cours !",
					"§c✖ This player is isolated in an active duel!");
			}
			return false;
		}

		if (ctx.claims().isInSafeZone(attacker) || ctx.claims().isInSafeZone(victim)) {
			if (sendFeedback) {
				I18n.sendActionBar(attacker,
					"§c✖ Le PvP est désactivé dans la SafeZone !",
					"§c✖ PvP is disabled inside the SafeZone!");
			}
			return false;
		}

		if (ctx.factions().areFriendly(attacker.getUUID(), victim.getUUID())) {
			if (sendFeedback) {
				I18n.sendActionBar(attacker,
					"§e⚠ Friendly Fire désactivé (Faction / Allié).",
					"§e⚠ Friendly Fire is disabled (Faction / Ally).");
			}
			return false;
		}

		return true;
	}
}
