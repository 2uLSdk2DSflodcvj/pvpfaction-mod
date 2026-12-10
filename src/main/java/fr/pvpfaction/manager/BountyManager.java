package fr.pvpfaction.manager;

import fr.pvpfaction.ModContext;
import fr.pvpfaction.i18n.I18n;
import fr.pvpfaction.model.BountyEntry;
import fr.pvpfaction.model.PlayerProfile;
import fr.pvpfaction.util.ModUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class BountyManager {
	private final ModContext ctx;
	private final Map<UUID, BountyEntry> bounties = new ConcurrentHashMap<>();

	public BountyManager(ModContext ctx, Map<UUID, BountyEntry> initial) {
		this.ctx = ctx;
		this.bounties.putAll(initial);
	}

	public BountyEntry getBounty(UUID targetUuid) {
		return bounties.get(targetUuid);
	}

	public List<BountyEntry> getAllSortedBounties() {
		List<BountyEntry> list = new ArrayList<>(bounties.values());
		list.sort(Comparator.comparingDouble(BountyEntry::totalAmount).reversed());
		return list;
	}

	public void placeBounty(ServerPlayer sender, ServerPlayer target, double amount, MinecraftServer server) {
		if (ctx.combat().isInCombat(sender.getUUID()) || ctx.duels().isInDuel(sender.getUUID())) {
			I18n.sendChat(sender,
				"§c✖ Impossible de placer une prime en combat ou en duel !",
				"§c✖ Cannot place a bounty while in combat or in a duel!");
			return;
		}
		if (sender.getUUID().equals(target.getUUID())) {
			I18n.sendChat(sender,
				"§c✖ Vous ne pouvez pas placer une prime sur votre propre tête !",
				"§c✖ You cannot place a bounty on yourself!");
			return;
		}
		if (amount < ctx.config().minBountyAmount || Double.isNaN(amount) || Double.isInfinite(amount)) {
			I18n.sendChat(sender,
				"§c✖ La prime minimale est de §e" + ModUtil.formatMoney(ctx.config().minBountyAmount) + "§c.",
				"§c✖ Minimum bounty amount is §e" + ModUtil.formatMoney(ctx.config().minBountyAmount) + "§c.");
			return;
		}

		PlayerProfile senderProfile = ctx.players().getOrCreate(sender);
		ctx.players().getOrCreate(target);
		if (!senderProfile.withdrawBalance(amount)) {
			I18n.sendChat(sender,
				"§c✖ Solde insuffisant (§e" + ModUtil.formatMoney(senderProfile.getBalance()) + "§c).",
				"§c✖ Insufficient balance (§e" + ModUtil.formatMoney(senderProfile.getBalance()) + "§c).");
			return;
		}
		ctx.db().savePlayer(senderProfile);

		BountyEntry existing = bounties.get(target.getUUID());
		double newTotal = (existing != null ? existing.totalAmount() : 0.0) + amount;
		BountyEntry updated = new BountyEntry(target.getUUID(), target.getScoreboardName(), newTotal, System.currentTimeMillis());
		bounties.put(target.getUUID(), updated);
		ctx.db().saveBounty(updated);

		I18n.broadcast(server,
			"§4§l[Prime] §e" + sender.getScoreboardName() + " §fa ajouté §6" + ModUtil.formatMoney(amount)
				+ " §fsur la tête de §c" + target.getScoreboardName() + " §f(Total : §6§l" + ModUtil.formatMoney(newTotal) + "§r§f) !",
			"§4§l[Bounty] §e" + sender.getScoreboardName() + " §fplaced §6" + ModUtil.formatMoney(amount)
				+ " §fon §c" + target.getScoreboardName() + "'s §fhead (Total: §6§l" + ModUtil.formatMoney(newTotal) + "§r§f)!"
		);
	}

	public double addServerAutoBounty(PlayerProfile targetProfile, double addedAmount) {
		if (addedAmount <= 0.0) {
			return 0.0;
		}
		BountyEntry existing = bounties.get(targetProfile.getUuid());
		double newTotal = (existing != null ? existing.totalAmount() : 0.0) + addedAmount;
		BountyEntry updated = new BountyEntry(targetProfile.getUuid(), targetProfile.getName(), newTotal, System.currentTimeMillis());
		bounties.put(targetProfile.getUuid(), updated);
		ctx.db().saveBounty(updated);
		return newTotal;
	}

	public void tryClaimBounty(PlayerProfile killerProfile, ServerPlayer onlineKiller, PlayerProfile victimProfile, MinecraftServer server) {
		if (killerProfile.getUuid().equals(victimProfile.getUuid())) {
			return;
		}
		if (ctx.factions().areFriendly(killerProfile.getUuid(), victimProfile.getUuid())) {
			return;
		}
		BountyEntry bounty = bounties.remove(victimProfile.getUuid());
		if (bounty == null || bounty.totalAmount() <= 0.0) {
			return;
		}
		ctx.db().deleteBounty(victimProfile.getUuid());

		killerProfile.addBalance(bounty.totalAmount());
		ctx.db().savePlayer(killerProfile);

		I18n.broadcast(server,
			"§6§l[Prime Réclamée] §a" + killerProfile.getName() + " §fa éliminé §c" + victimProfile.getName()
				+ " §fet empoche la prime de §6§l" + ModUtil.formatMoney(bounty.totalAmount()) + " §r§f!",
			"§6§l[Bounty Claimed] §a" + killerProfile.getName() + " §fslain §c" + victimProfile.getName()
				+ " §fand claimed the §6§l" + ModUtil.formatMoney(bounty.totalAmount()) + " §r§fbounty!"
		);
		if (onlineKiller != null) {
			I18n.sendChat(onlineKiller,
				"§a✔ Vous avez empoché la prime de §6" + ModUtil.formatMoney(bounty.totalAmount()) + " §asur §e" + victimProfile.getName() + "§a !",
				"§a✔ You claimed the §6" + ModUtil.formatMoney(bounty.totalAmount()) + " §abounty on §e" + victimProfile.getName() + "§a!");
		}
	}
}
