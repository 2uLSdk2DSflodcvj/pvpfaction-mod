package fr.pvpfaction.manager;

import fr.pvpfaction.ModContext;
import fr.pvpfaction.i18n.I18n;
import fr.pvpfaction.i18n.Lang;
import fr.pvpfaction.logic.EloCalculator;
import fr.pvpfaction.model.PlayerProfile;
import fr.pvpfaction.util.ModUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;

public class GloryManager {
	private final ModContext ctx;

	public GloryManager(ModContext ctx) {
		this.ctx = ctx;
	}

	public void processOpenPvpKill(
		PlayerProfile killerProfile,
		ServerPlayer onlineKiller,
		PlayerProfile victimProfile,
		ServerPlayer onlineVictim,
		MinecraftServer server
	) {
		if (killerProfile.getUuid().equals(victimProfile.getUuid())) {
			return;
		}
		ctx.factions().recordPersistentPvpKill(killerProfile.getUuid(), victimProfile.getUuid());

		boolean wasAlreadyOnStreak = killerProfile.getKillstreak() >= ctx.config().killstreakStartThreshold;
		int victimWealthRank = ctx.players().getWealthRank1Based(victimProfile.getUuid());
		boolean isEnemyFaction = ctx.factions().areEnemies(killerProfile.getUuid(), victimProfile.getUuid());

		EloCalculator.PvpGloryResult res = EloCalculator.calculatePvpGlory(
			killerProfile.getGlory(),
			victimProfile.getGlory(),
			victimWealthRank,
			isEnemyFaction,
			wasAlreadyOnStreak,
			ctx.config()
		);

		double stolenMoney = 0.0;
		double stealRatio = Math.max(0.0, ctx.config().pvpKillMoneyStealRatio);
		if (stealRatio > 0.0 && victimProfile.getBalance() > 0.01) {
			double rawSteal = Math.round(victimProfile.getBalance() * stealRatio * 100.0) / 100.0;
			if (rawSteal > 0.0 && victimProfile.withdrawBalance(rawSteal)) {
				killerProfile.addBalance(rawSteal);
				stolenMoney = rawSteal;
			}
		}

		killerProfile.incrementKills();
		int newStreak = killerProfile.incrementKillstreak();

		victimProfile.incrementDeaths();
		victimProfile.resetKillstreak();

		killerProfile.addGlory(res.killerGain());
		victimProfile.addGlory(-res.victimLoss());
		victimProfile.addPower(-ctx.config().powerLossPerDeath, ctx.config().playerMaxPower);

		ctx.db().savePlayer(killerProfile);
		ctx.db().savePlayer(victimProfile);

		if (onlineKiller != null) {
			boolean en = I18n.isEn(onlineKiller);
			StringBuilder bonusInfo = new StringBuilder();
			if (res.wealthMultiplier() > 1.001) {
				bonusInfo.append(en ? " §6[Top Wealth #" : " §6[Top Richesse #").append(victimWealthRank).append("]");
			}
			if (res.enemyMultiplier() > 1.001) {
				bonusInfo.append(en ? " §c[Enemy +" : " §c[Ennemi +").append((int) ctx.config().enemyKillGloryBonusPercent).append("%]");
			}
			if (res.killstreakMultiplier() > 1.001) {
				bonusInfo.append(en ? " §d[Streak +" : " §d[Série +").append((int) ctx.config().killstreakGloryBonusPercent).append("%]");
			}
			I18n.sendChat(onlineKiller,
				"§a⚔ Élimination sur §e" + victimProfile.getName() + " §a: §6+" + res.killerGain()
					+ " Gloire §7(Série : §c" + newStreak + "§7)" + bonusInfo,
				"§a⚔ Killed §e" + victimProfile.getName() + " §a: §6+" + res.killerGain()
					+ " Glory §7(Streak: §c" + newStreak + "§7)" + bonusInfo);
			if (stolenMoney > 0.0) {
				I18n.sendChat(onlineKiller,
					"§6💰 Vous avez pillé §a+" + ModUtil.formatMoney(stolenMoney) + " §6(5 %) sur le solde de §e" + victimProfile.getName() + "§6 !",
					"§6💰 You looted §a+" + ModUtil.formatMoney(stolenMoney) + " §6(5%) from §e" + victimProfile.getName() + "'s §6balance!");
			}
		}
		if (onlineVictim != null) {
			I18n.sendChat(onlineVictim,
				"§c☠ Éliminé par §e" + killerProfile.getName() + " §c: §4-" + res.victimLoss()
					+ " Gloire §7& §c-" + ctx.config().powerLossPerDeath + " Power §7(Power : §f" + victimProfile.getPower() + "/" + ctx.config().playerMaxPower + "§7).",
				"§c☠ Slain by §e" + killerProfile.getName() + "§c: §4-" + res.victimLoss()
					+ " Glory §7& §c-" + ctx.config().powerLossPerDeath + " Power §7(Power: §f" + victimProfile.getPower() + "/" + ctx.config().playerMaxPower + "§7).");
			if (stolenMoney > 0.0) {
				I18n.sendChat(onlineVictim,
					"§c💸 §e" + killerProfile.getName() + " §cvous a dérobé §4-" + ModUtil.formatMoney(stolenMoney) + " §c(5 % de votre solde) !",
					"§c💸 §e" + killerProfile.getName() + " §cstole §4-" + ModUtil.formatMoney(stolenMoney) + " §c(5% of your balance)!");
			}
		}

		int threshold = Math.max(1, ctx.config().killstreakStartThreshold);
		if (newStreak >= threshold && ((newStreak - threshold) % 2 == 0) && server != null) {
			double autoBounty = getAutoBountyForStreak(newStreak);
			double newTotalBounty = ctx.bounties().addServerAutoBounty(killerProfile, autoBounty);

			I18n.broadcast(server,
				"§4§l⚔ §e" + killerProfile.getName() + " §fest en série de §c§l" + newStreak + " éliminations §r§f! "
					+ "§7(Prime automatique : §6+" + ModUtil.formatMoney(autoBounty) + " §7➔ Total : §6§l" + ModUtil.formatMoney(newTotalBounty) + "§r§7)",
				"§4§l⚔ §e" + killerProfile.getName() + " §fis on a §c§l" + newStreak + "-kill streak§r§f! "
					+ "§7(Auto-bounty: §6+" + ModUtil.formatMoney(autoBounty) + " §7➔ Total: §6§l" + ModUtil.formatMoney(newTotalBounty) + "§r§7)"
			);
			if (onlineKiller != null && newStreak == threshold) {
				I18n.sendChat(onlineKiller,
					"§d✦ Série active ! Vous gagnez désormais §e+" + (int) ctx.config().killstreakGloryBonusPercent + " % de Gloire §dsur vos prochaines éliminations tant que vous survivez !",
					"§d✦ Active streak! You now earn §e+" + (int) ctx.config().killstreakGloryBonusPercent + "% Glory §don subsequent kills as long as you survive!");
			}
		}
	}

	private double getAutoBountyForStreak(int streak) {
		if (streak <= 3) {
			return ctx.config().autoBounty3Kills;
		}
		if (streak == 5) {
			return ctx.config().autoBounty5Kills;
		}
		return ctx.config().autoBounty7PlusKills;
	}

	public void processEnvironmentalOrMobDeath(ServerPlayer victim) {
		PlayerProfile profile = ctx.players().getOrCreate(victim);
		int loss = EloCalculator.calculatePveDeathLoss(profile.getGlory(), ctx.config());
		profile.incrementDeaths();
		profile.resetKillstreak();
		profile.addGlory(-loss);
		profile.addPower(-ctx.config().powerLossPerDeath, ctx.config().playerMaxPower);
		ctx.db().savePlayer(profile);

		I18n.sendChat(victim,
			"§c☠ Vous êtes mort : §4-" + loss + " Gloire §7& §c-" + ctx.config().powerLossPerDeath
				+ " Power §7(Gloire : §e" + profile.getGlory() + " §8| §7Power : §f" + profile.getPower() + "/" + ctx.config().playerMaxPower + "§7).",
			"§c☠ You died: §4-" + loss + " Glory §7& §c-" + ctx.config().powerLossPerDeath
				+ " Power §7(Glory: §e" + profile.getGlory() + " §8| §7Power: §f" + profile.getPower() + "/" + ctx.config().playerMaxPower + "§7).");
	}

	public void processBossKillIfApplicable(LivingEntity deadEntity, ServerPlayer killer, MinecraftServer server) {
		int bonus = 0;
		String bossFr = null;
		String bossEn = null;
		if (deadEntity instanceof EnderDragon) {
			bonus = ctx.config().enderDragonKillGlory;
			bossFr = "l'Ender Dragon";
			bossEn = "the Ender Dragon";
		} else if (deadEntity instanceof WitherBoss) {
			bonus = ctx.config().witherKillGlory;
			bossFr = "le Wither";
			bossEn = "the Wither";
		}
		if (bonus <= 0 || bossFr == null) {
			return;
		}
		PlayerProfile profile = ctx.players().getOrCreate(killer);
		profile.addGlory(bonus);
		ctx.db().savePlayer(profile);

		final int finalBonus = bonus;
		final String finalFr = bossFr;
		final String finalEn = bossEn;
		I18n.broadcast(server, lang -> lang == Lang.EN
			? "§5§l[Achievement] §e" + killer.getScoreboardName() + " §fslayed §d" + finalEn + " §fand earned §6+" + finalBonus + " Glory§f!"
			: "§5§l[Haut Fait] §e" + killer.getScoreboardName() + " §fa achevé §d" + finalFr + " §fet remporte §6+" + finalBonus + " Gloire §f!");
	}
}
