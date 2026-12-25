package fr.pvpfaction.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import fr.pvpfaction.ModContext;
import fr.pvpfaction.i18n.I18n;
import fr.pvpfaction.i18n.Lang;
import fr.pvpfaction.i18n.LangPreference;
import fr.pvpfaction.model.Faction;
import fr.pvpfaction.model.PlayerProfile;
import fr.pvpfaction.model.Rank;
import fr.pvpfaction.model.ZoneType;
import fr.pvpfaction.updater.ModUpdaterCore;
import fr.pvpfaction.util.ModUtil;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.server.level.ServerPlayer;

import java.text.DecimalFormat;

public final class ModCommands {
	private static final DecimalFormat KD_FMT = new DecimalFormat("0.00");

	private ModCommands() {
	}

	public static void registerAll(CommandDispatcher<CommandSourceStack> dispatcher) {
		// ========================
		// MOD VERSION (/modversion)
		// ========================
		dispatcher.register(Commands.literal("modversion")
			.executes(c -> {
				String version = ModUpdaterCore.resolveCurrentModVersion();
				ServerPlayer p = c.getSource().getPlayer();
				if (p != null) {
					I18n.sendChat(p,
						"§6⚙ §lPvP 1.8 Faction & Économie §8— §7Version actuelle installée : §av" + version,
						"§6⚙ §lPvP 1.8 Faction & Economy §8— §7Current installed version: §av" + version);
				} else {
					c.getSource().sendSuccess(() -> ModUtil.msg("§6[PvPFaction] §fVersion actuelle installée / Current installed version: §av" + version), false);
				}
				return 1;
			})
		);

		// ========================
		// LANGUAGE (/lang [fr|en|auto])
		// ========================
		dispatcher.register(Commands.literal("lang")
			.executes(c -> {
				ServerPlayer p = c.getSource().getPlayerOrException();
				ModContext ctx = ModContext.get();
				PlayerProfile prof = ctx.players().getOrCreate(p);
				Lang current = I18n.langOf(p);
				I18n.sendChat(p,
					"§6🌐 Langue actuelle : §e" + (current == Lang.EN ? "English" : "Français")
						+ " §7(Mode : §f" + prof.getLangPreference().name() + "§7) — Utilisez §e/lang <fr|en|auto>§7.",
					"§6🌐 Current language: §e" + (current == Lang.EN ? "English" : "Français")
						+ " §7(Mode: §f" + prof.getLangPreference().name() + "§7) — Use §e/lang <fr|en|auto>§7.");
				return 1;
			})
			.then(Commands.literal("fr")
				.executes(c -> setPlayerLangPref(c.getSource().getPlayerOrException(), LangPreference.FR))
			)
			.then(Commands.literal("en")
				.executes(c -> setPlayerLangPref(c.getSource().getPlayerOrException(), LangPreference.EN))
			)
			.then(Commands.literal("auto")
				.executes(c -> setPlayerLangPref(c.getSource().getPlayerOrException(), LangPreference.AUTO))
			)
		);

		// ========================
		// SCOREBOARD & POWER (/sb, /scoreboard, /power)
		// ========================
		dispatcher.register(Commands.literal("sb")
			.executes(c -> {
				ModContext.get().scoreboard().toggleScoreboard(c.getSource().getPlayerOrException());
				return 1;
			})
		);

		dispatcher.register(Commands.literal("power")
			.executes(c -> {
				ServerPlayer p = c.getSource().getPlayerOrException();
				ModContext ctx = ModContext.get();
				PlayerProfile prof = ctx.players().getOrCreate(p);
				Faction f = ctx.factions().getPlayerFaction(p.getUUID());
				int sec = f != null ? f.getPowerRegenIntervalSeconds(ctx.config().powerRegenIntervalSeconds) : ctx.config().powerRegenIntervalSeconds;
				I18n.sendChat(p,
					"§b⚡ Votre Power : §f" + prof.getPower() + " / " + ctx.config().playerMaxPower
						+ " §7(-" + ctx.config().powerLossPerDeath + "/mort, +1 toutes les " + (sec / 60) + " min en ligne)",
					"§b⚡ Your Power: §f" + prof.getPower() + " / " + ctx.config().playerMaxPower
						+ " §7(-" + ctx.config().powerLossPerDeath + "/death, +1 every " + (sec / 60) + " min online)");
				return 1;
			})
		);

		// ========================
		// 3. SPAWN, TPA & HOMES
		// ========================
		dispatcher.register(Commands.literal("spawn")
			.executes(c -> {
				ServerPlayer p = c.getSource().getPlayerOrException();
				ModContext ctx = ModContext.get();
				ctx.teleports().scheduleTeleportWithWarmup(p, "Spawn", sp -> {
					ctx.teleports().teleportToSpawnImmediate(sp, c.getSource().getServer());
					I18n.sendChat(sp, "§a✔ Téléporté au Spawn !", "§a✔ Teleported to Spawn!");
				});
				return 1;
			})
		);

		dispatcher.register(Commands.literal("tpa")
			.then(Commands.argument("joueur", EntityArgument.player())
				.executes(c -> {
					ServerPlayer p = c.getSource().getPlayerOrException();
					ServerPlayer target = EntityArgument.getPlayer(c, "joueur");
					ModContext.get().teleports().sendTpaRequest(p, target, false);
					return 1;
				})
			)
		);

		dispatcher.register(Commands.literal("tpahere")
			.then(Commands.argument("joueur", EntityArgument.player())
				.executes(c -> {
					ServerPlayer p = c.getSource().getPlayerOrException();
					ModContext ctx = ModContext.get();
					if (!ctx.ranks().requireRank(p, Rank.SOLDAT)) {
						return 0;
					}
					ServerPlayer target = EntityArgument.getPlayer(c, "joueur");
					ctx.teleports().sendTpaRequest(p, target, true);
					return 1;
				})
			)
		);

		dispatcher.register(Commands.literal("tpaccept")
			.executes(c -> {
				ServerPlayer p = c.getSource().getPlayerOrException();
				ModContext.get().teleports().acceptTpa(p, c.getSource().getServer());
				return 1;
			})
		);

		dispatcher.register(Commands.literal("tpdeny")
			.executes(c -> {
				ServerPlayer p = c.getSource().getPlayerOrException();
				ModContext.get().teleports().denyTpa(p, c.getSource().getServer());
				return 1;
			})
		);

		dispatcher.register(Commands.literal("sethome")
			.executes(c -> {
				ModContext.get().teleports().setHome(c.getSource().getPlayerOrException(), "home");
				return 1;
			})
			.then(Commands.argument("nom", StringArgumentType.word())
				.executes(c -> {
					ModContext.get().teleports().setHome(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "nom"));
					return 1;
				})
			)
		);

		dispatcher.register(Commands.literal("home")
			.executes(c -> {
				ModContext.get().teleports().teleportHome(c.getSource().getPlayerOrException(), "home", c.getSource().getServer());
				return 1;
			})
			.then(Commands.argument("nom", StringArgumentType.word())
				.executes(c -> {
					ModContext.get().teleports().teleportHome(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "nom"), c.getSource().getServer());
					return 1;
				})
			)
		);

		dispatcher.register(Commands.literal("delhome")
			.executes(c -> {
				ModContext.get().teleports().deleteHome(c.getSource().getPlayerOrException(), "home");
				return 1;
			})
			.then(Commands.argument("nom", StringArgumentType.word())
				.executes(c -> {
					ModContext.get().teleports().deleteHome(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "nom"));
					return 1;
				})
			)
		);

		dispatcher.register(Commands.literal("homes")
			.executes(c -> {
				ModContext.get().teleports().listHomes(c.getSource().getPlayerOrException());
				return 1;
			})
		);

		// ========================
		// 4. DUELS (/duel)
		// ========================
		dispatcher.register(Commands.literal("duel")
			.then(Commands.literal("accept")
				.then(Commands.argument("joueur", EntityArgument.player())
					.executes(c -> {
						ServerPlayer target = c.getSource().getPlayerOrException();
						ServerPlayer challenger = EntityArgument.getPlayer(c, "joueur");
						ModContext.get().duels().acceptDuel(target, challenger, c.getSource().getServer());
						return 1;
					})
				)
			)
			.then(Commands.literal("deny")
				.then(Commands.argument("joueur", StringArgumentType.word())
					.executes(c -> {
						ServerPlayer target = c.getSource().getPlayerOrException();
						ModContext.get().duels().denyDuel(target, StringArgumentType.getString(c, "joueur"), c.getSource().getServer());
						return 1;
					})
				)
			)
			.then(Commands.literal("abandon")
				.executes(c -> {
					ModContext.get().duels().forfeitDuel(c.getSource().getPlayerOrException(), c.getSource().getServer());
					return 1;
				})
			)
			.then(Commands.argument("joueur", EntityArgument.player())
				.then(Commands.argument("mise", DoubleArgumentType.doubleArg(0.0))
					.executes(c -> {
						ServerPlayer challenger = c.getSource().getPlayerOrException();
						ServerPlayer target = EntityArgument.getPlayer(c, "joueur");
						double bet = DoubleArgumentType.getDouble(c, "mise");
						ModContext.get().duels().sendDuelInvite(challenger, target, bet);
						return 1;
					})
				)
			)
		);

		// ========================
		// 5 & 6. FACTIONS & CLAIMS (/f)
		// ========================
		dispatcher.register(Commands.literal("f")
			.executes(c -> {
				ModContext.get().guis().openMyFactionMenuGui(c.getSource().getPlayerOrException());
				return 1;
			})
			.then(Commands.literal("menu")
				.executes(c -> {
					ModContext.get().guis().openMyFactionMenuGui(c.getSource().getPlayerOrException());
					return 1;
				})
			)
			.then(Commands.literal("upgrades")
				.executes(c -> {
					ModContext.get().guis().factionMenu().openUpgradesGui(c.getSource().getPlayerOrException());
					return 1;
				})
			)
			.then(Commands.literal("color")
				.then(Commands.argument("code", StringArgumentType.word())
					.executes(c -> {
						String raw = StringArgumentType.getString(c, "code").replace('&', '§');
						if (raw.length() == 1) {
							raw = "§" + raw;
						}
						ModContext.get().factions().setFactionColor(c.getSource().getPlayerOrException(), raw, c.getSource().getServer());
						return 1;
					})
				)
			)
			.then(Commands.literal("create")
				.then(Commands.argument("nom", StringArgumentType.word())
					.executes(c -> {
						ModContext.get().factions().createFaction(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "nom"), c.getSource().getServer());
						return 1;
					})
				)
			)
			.then(Commands.literal("rename")
				.then(Commands.argument("nouveau_nom", StringArgumentType.word())
					.executes(c -> {
						ModContext.get().factions().renameFaction(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "nouveau_nom"), c.getSource().getServer());
						return 1;
					})
				)
			)
			.then(Commands.literal("disband")
				.executes(c -> {
					ModContext.get().factions().disbandFaction(c.getSource().getPlayerOrException(), false, c.getSource().getServer());
					return 1;
				})
				.then(Commands.literal("confirm")
					.executes(c -> {
						ModContext.get().factions().disbandFaction(c.getSource().getPlayerOrException(), true, c.getSource().getServer());
						return 1;
					})
				)
			)
			.then(Commands.literal("invite")
				.then(Commands.argument("joueur", EntityArgument.player())
					.executes(c -> {
						ModContext.get().factions().invitePlayer(c.getSource().getPlayerOrException(), EntityArgument.getPlayer(c, "joueur"));
						return 1;
					})
				)
			)
			.then(Commands.literal("join")
				.then(Commands.argument("faction", StringArgumentType.word())
					.executes(c -> {
						ModContext.get().factions().joinFaction(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "faction"), c.getSource().getServer());
						return 1;
					})
				)
			)
			.then(Commands.literal("kick")
				.then(Commands.argument("joueur", StringArgumentType.word())
					.executes(c -> {
						ModContext.get().factions().kickMember(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "joueur"), c.getSource().getServer());
						return 1;
					})
				)
			)
			.then(Commands.literal("leave")
				.executes(c -> {
					ModContext.get().factions().leaveFaction(c.getSource().getPlayerOrException(), c.getSource().getServer());
					return 1;
				})
			)
			.then(Commands.literal("promote")
				.then(Commands.argument("joueur", StringArgumentType.word())
					.executes(c -> {
						ModContext.get().factions().promoteMember(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "joueur"), c.getSource().getServer());
						return 1;
					})
				)
			)
			.then(Commands.literal("demote")
				.then(Commands.argument("joueur", StringArgumentType.word())
					.executes(c -> {
						ModContext.get().factions().demoteMember(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "joueur"), c.getSource().getServer());
						return 1;
					})
				)
			)
			.then(Commands.literal("leader")
				.then(Commands.argument("joueur", StringArgumentType.word())
					.executes(c -> {
						ModContext.get().factions().transferLeadership(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "joueur"), c.getSource().getServer());
						return 1;
					})
				)
			)
			.then(Commands.literal("sethome")
				.executes(c -> {
					ModContext.get().factions().setFactionHome(c.getSource().getPlayerOrException(), 1);
					return 1;
				})
				.then(Commands.argument("numero", IntegerArgumentType.integer(1, 2))
					.executes(c -> {
						ModContext.get().factions().setFactionHome(c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "numero"));
						return 1;
					})
				)
			)
			.then(Commands.literal("home")
				.executes(c -> {
					ModContext.get().factions().teleportFactionHome(c.getSource().getPlayerOrException(), 1, c.getSource().getServer());
					return 1;
				})
				.then(Commands.argument("numero", IntegerArgumentType.integer(1, 2))
					.executes(c -> {
						ModContext.get().factions().teleportFactionHome(c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "numero"), c.getSource().getServer());
						return 1;
					})
				)
			)
			.then(Commands.literal("ally")
				.then(Commands.argument("faction", StringArgumentType.word())
					.executes(c -> {
						ModContext.get().factions().requestOrAcceptAlly(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "faction"), c.getSource().getServer());
						return 1;
					})
				)
			)
			.then(Commands.literal("neutral")
				.then(Commands.argument("faction", StringArgumentType.word())
					.executes(c -> {
						ModContext.get().factions().setNeutral(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "faction"), c.getSource().getServer());
						return 1;
					})
				)
			)
			.then(Commands.literal("enemy")
				.then(Commands.argument("faction", StringArgumentType.word())
					.executes(c -> {
						ModContext.get().factions().declareEnemy(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "faction"), c.getSource().getServer());
						return 1;
					})
				)
			)
			.then(Commands.literal("bank")
				.executes(c -> {
					ModContext.get().factions().openFactionBank(c.getSource().getPlayerOrException(), 1);
					return 1;
				})
				.then(Commands.argument("onglet", IntegerArgumentType.integer(1, 2))
					.executes(c -> {
						ModContext.get().factions().openFactionBank(c.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(c, "onglet"));
						return 1;
					})
				)
			)
			.then(Commands.literal("money")
				.executes(c -> {
					ModContext.get().factions().showMoneyBalance(c.getSource().getPlayerOrException());
					return 1;
				})
				.then(Commands.literal("balance")
					.executes(c -> {
						ModContext.get().factions().showMoneyBalance(c.getSource().getPlayerOrException());
						return 1;
					})
				)
				.then(Commands.literal("deposit")
					.then(Commands.argument("montant", DoubleArgumentType.doubleArg(0.01))
						.executes(c -> {
							ModContext.get().factions().depositMoney(c.getSource().getPlayerOrException(), DoubleArgumentType.getDouble(c, "montant"), c.getSource().getServer());
							return 1;
						})
					)
				)
				.then(Commands.literal("withdraw")
					.then(Commands.argument("montant", DoubleArgumentType.doubleArg(0.01))
						.executes(c -> {
							ModContext.get().factions().withdrawMoney(c.getSource().getPlayerOrException(), DoubleArgumentType.getDouble(c, "montant"), c.getSource().getServer());
							return 1;
						})
					)
				)
				.then(Commands.literal("officerwithdraw")
					.then(Commands.argument("autorise", BoolArgumentType.bool())
						.executes(c -> {
							ModContext.get().factions().setOfficerWithdrawPermission(c.getSource().getPlayerOrException(), BoolArgumentType.getBool(c, "autorise"));
							return 1;
						})
					)
				)
			)
			.then(Commands.literal("claim")
				.executes(c -> {
					ModContext.get().claims().claimCurrentChunk(c.getSource().getPlayerOrException());
					return 1;
				})
			)
			.then(Commands.literal("unclaim")
				.executes(c -> {
					ModContext.get().claims().unclaimCurrentChunk(c.getSource().getPlayerOrException());
					return 1;
				})
			)
			.then(Commands.literal("forceunclaim")
				.executes(c -> {
					ModContext.get().claims().forceUnclaimCurrentChunk(c.getSource().getPlayerOrException(), c.getSource().getServer());
					return 1;
				})
			)
			.then(Commands.literal("map")
				.executes(c -> {
					ModContext.get().claims().sendAsciiMap(c.getSource().getPlayerOrException());
					return 1;
				})
			)
			.then(Commands.literal("seechunks")
				.executes(c -> {
					ModContext.get().claims().toggleSeeChunks(c.getSource().getPlayerOrException());
					return 1;
				})
			)
			.then(Commands.literal("info")
				.executes(c -> {
					ModContext.get().factions().showFactionInfo(c.getSource().getPlayerOrException(), null);
					return 1;
				})
				.then(Commands.argument("faction", StringArgumentType.word())
					.executes(c -> {
						ModContext.get().factions().showFactionInfo(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "faction"));
						return 1;
					})
				)
			)
			.then(Commands.literal("list")
				.executes(c -> {
					ModContext.get().guis().openFactionsListGui(c.getSource().getPlayerOrException(), 0);
					return 1;
				})
			)
		);

		// ========================
		// 7 & 8. ÉCONOMIE, TRADE, BOUNTY & GLOIRE
		// ========================
		dispatcher.register(Commands.literal("sell")
			.executes(c -> {
				ModContext.get().economy().openSellGui(c.getSource().getPlayerOrException());
				return 1;
			})
			.then(Commands.literal("hand")
				.executes(c -> {
					ModContext.get().economy().sellHand(c.getSource().getPlayerOrException());
					return 1;
				})
			)
		);

		dispatcher.register(Commands.literal("money")
			.executes(c -> {
				ServerPlayer p = c.getSource().getPlayerOrException();
				PlayerProfile prof = ModContext.get().players().getOrCreate(p);
				I18n.sendChat(p,
					"§6✦ Votre solde : §a" + ModUtil.formatMoney(prof.getBalance()),
					"§6✦ Your balance: §a" + ModUtil.formatMoney(prof.getBalance()));
				return 1;
			})
		);

		dispatcher.register(Commands.literal("baltop")
			.executes(c -> {
				ModContext.get().guis().openWealthLeaderboardGui(c.getSource().getPlayerOrException(), 0);
				return 1;
			})
		);

		dispatcher.register(Commands.literal("glory")
			.executes(c -> {
				ServerPlayer p = c.getSource().getPlayerOrException();
				PlayerProfile prof = ModContext.get().players().getOrCreate(p);
				I18n.sendChat(p,
					"§6⚔ Votre Gloire : §e" + prof.getGlory() + " pts §8| §7K/D : §a" + prof.getKills() + "§7/§c" + prof.getDeaths() + " §7(" + KD_FMT.format(prof.getKdRatio()) + ")",
					"§6⚔ Your Glory: §e" + prof.getGlory() + " pts §8| §7K/D: §a" + prof.getKills() + "§7/§c" + prof.getDeaths() + " §7(" + KD_FMT.format(prof.getKdRatio()) + ")");
				return 1;
			})
		);

		dispatcher.register(Commands.literal("glorytop")
			.executes(c -> {
				ModContext.get().guis().openGloryLeaderboardGui(c.getSource().getPlayerOrException(), 0);
				return 1;
			})
		);

		dispatcher.register(Commands.literal("trade")
			.then(Commands.literal("accept")
				.then(Commands.argument("joueur", StringArgumentType.word())
					.executes(c -> {
						ModContext.get().trades().acceptTrade(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "joueur"), c.getSource().getServer());
						return 1;
					})
				)
			)
			.then(Commands.literal("deny")
				.executes(c -> {
					ModContext.get().trades().denyTrade(c.getSource().getPlayerOrException(), c.getSource().getServer());
					return 1;
				})
			)
			.then(Commands.argument("joueur", EntityArgument.player())
				.executes(c -> {
					ServerPlayer sender = c.getSource().getPlayerOrException();
					ServerPlayer target = EntityArgument.getPlayer(c, "joueur");
					ModContext.get().trades().requestTrade(sender, target, c.getSource().getServer());
					return 1;
				})
			)
		);

		dispatcher.register(Commands.literal("bounty")
			.then(Commands.argument("joueur", EntityArgument.player())
				.then(Commands.argument("montant", DoubleArgumentType.doubleArg(1.0))
					.executes(c -> {
						ServerPlayer sender = c.getSource().getPlayerOrException();
						ServerPlayer target = EntityArgument.getPlayer(c, "joueur");
						double amt = DoubleArgumentType.getDouble(c, "montant");
						ModContext.get().bounties().placeBounty(sender, target, amt, c.getSource().getServer());
						return 1;
					})
				)
			)
		);

		dispatcher.register(Commands.literal("bounties")
			.executes(c -> {
				ModContext.get().guis().openBountiesGui(c.getSource().getPlayerOrException(), 0);
				return 1;
			})
		);

		// ========================
		// 9. GRADES & PERKS (/ranks, /craft, /hat, /near, /ec, /eat, /bank)
		// ========================
		dispatcher.register(Commands.literal("ranks")
			.executes(c -> {
				ModContext.get().guis().openRanksGui(c.getSource().getPlayerOrException());
				return 1;
			})
		);

		dispatcher.register(Commands.literal("craft")
			.executes(c -> {
				ModContext.get().ranks().openPortableCrafting(c.getSource().getPlayerOrException());
				return 1;
			})
		);

		dispatcher.register(Commands.literal("hat")
			.executes(c -> {
				ModContext.get().ranks().wearHat(c.getSource().getPlayerOrException());
				return 1;
			})
		);

		dispatcher.register(Commands.literal("near")
			.executes(c -> {
				ModContext.get().ranks().executeNear(c.getSource().getPlayerOrException());
				return 1;
			})
		);

		dispatcher.register(Commands.literal("ec")
			.executes(c -> {
				ModContext.get().ranks().openPortableEnderChest(c.getSource().getPlayerOrException());
				return 1;
			})
		);

		dispatcher.register(Commands.literal("eat")
			.executes(c -> {
				ModContext.get().ranks().executeEat(c.getSource().getPlayerOrException());
				return 1;
			})
		);

		dispatcher.register(Commands.literal("bank")
			.executes(c -> {
				ModContext.get().ranks().openPersonalBank(c.getSource().getPlayerOrException());
				return 1;
			})
		);

		dispatcher.register(Commands.literal("back")
			.executes(c -> {
				ModContext.get().teleports().teleportBack(c.getSource().getPlayerOrException(), c.getSource().getServer());
				return 1;
			})
		);

		// ========================
		// 11. FONCTIONNALITÉS ADMINISTRATEUR (Permission niveau 4)
		// ========================
		dispatcher.register(Commands.literal("setspawn")
			.requires(Commands.hasPermission(Commands.LEVEL_OWNERS))
			.executes(c -> {
				ServerPlayer admin = c.getSource().getPlayerOrException();
				ModContext.get().teleports().setSpawnLocation(admin);
				I18n.sendChat(admin,
					"§a✔ Point d'apparition global du serveur (/spawn et réapparition) défini à votre position exacte !",
					"§a✔ Server global spawn point (/spawn and respawn) set to your exact location!");
				return 1;
			})
		);

		dispatcher.register(Commands.literal("admin")
			.requires(Commands.hasPermission(Commands.LEVEL_OWNERS))
			.then(Commands.literal("claim")
				.then(Commands.literal("safezone")
					.executes(c -> {
						ModContext.get().claims().adminClaimChunk(c.getSource().getPlayerOrException(), ZoneType.SAFEZONE);
						return 1;
					})
				)
				.then(Commands.literal("warzone")
					.executes(c -> {
						ModContext.get().claims().adminClaimChunk(c.getSource().getPlayerOrException(), ZoneType.WARZONE);
						return 1;
					})
				)
			)
			.then(Commands.literal("unclaim")
				.executes(c -> {
					ModContext.get().claims().adminUnclaimChunk(c.getSource().getPlayerOrException());
					return 1;
				})
			)
			.then(Commands.literal("pos1")
				.executes(c -> {
					ModContext.get().claims().setAdminPos1(c.getSource().getPlayerOrException());
					return 1;
				})
			)
			.then(Commands.literal("pos2")
				.executes(c -> {
					ModContext.get().claims().setAdminPos2(c.getSource().getPlayerOrException());
					return 1;
				})
			)
			.then(Commands.literal("zone")
				.then(Commands.literal("safezone")
					.executes(c -> {
						ModContext.get().claims().createAdminRegionFromSelection(c.getSource().getPlayerOrException(), ZoneType.SAFEZONE);
						return 1;
					})
				)
				.then(Commands.literal("warzone")
					.executes(c -> {
						ModContext.get().claims().createAdminRegionFromSelection(c.getSource().getPlayerOrException(), ZoneType.WARZONE);
						return 1;
					})
				)
			)
			.then(Commands.literal("eco")
				.then(Commands.literal("give")
					.then(Commands.argument("joueur", EntityArgument.player())
						.then(Commands.argument("montant", DoubleArgumentType.doubleArg(0.0))
							.executes(c -> {
								ServerPlayer target = EntityArgument.getPlayer(c, "joueur");
								double amt = DoubleArgumentType.getDouble(c, "montant");
								PlayerProfile p = ModContext.get().players().getOrCreate(target);
								p.addBalance(amt);
								ModContext.get().db().savePlayer(p);
								c.getSource().sendSuccess(() -> ModUtil.msg("§a✔ Ajouté " + ModUtil.formatMoney(amt) + " à " + target.getScoreboardName() + " (Solde : " + ModUtil.formatMoney(p.getBalance()) + ")."), true);
								return 1;
							})
						)
					)
				)
				.then(Commands.literal("take")
					.then(Commands.argument("joueur", EntityArgument.player())
						.then(Commands.argument("montant", DoubleArgumentType.doubleArg(0.0))
							.executes(c -> {
								ServerPlayer target = EntityArgument.getPlayer(c, "joueur");
								double amt = DoubleArgumentType.getDouble(c, "montant");
								PlayerProfile p = ModContext.get().players().getOrCreate(target);
								p.setBalance(Math.max(0.0, p.getBalance() - amt));
								ModContext.get().db().savePlayer(p);
								c.getSource().sendSuccess(() -> ModUtil.msg("§a✔ Retiré " + ModUtil.formatMoney(amt) + " à " + target.getScoreboardName() + " (Solde : " + ModUtil.formatMoney(p.getBalance()) + ")."), true);
								return 1;
							})
						)
					)
				)
				.then(Commands.literal("set")
					.then(Commands.argument("joueur", EntityArgument.player())
						.then(Commands.argument("montant", DoubleArgumentType.doubleArg(0.0))
							.executes(c -> {
								ServerPlayer target = EntityArgument.getPlayer(c, "joueur");
								double amt = DoubleArgumentType.getDouble(c, "montant");
								PlayerProfile p = ModContext.get().players().getOrCreate(target);
								p.setBalance(amt);
								ModContext.get().db().savePlayer(p);
								c.getSource().sendSuccess(() -> ModUtil.msg("§a✔ Solde de " + target.getScoreboardName() + " fixé à " + ModUtil.formatMoney(p.getBalance()) + "."), true);
								return 1;
							})
						)
					)
				)
			)
			.then(Commands.literal("glory")
				.then(Commands.literal("give")
					.then(Commands.argument("joueur", EntityArgument.player())
						.then(Commands.argument("montant", IntegerArgumentType.integer(0))
							.executes(c -> {
								ServerPlayer target = EntityArgument.getPlayer(c, "joueur");
								int amt = IntegerArgumentType.getInteger(c, "montant");
								PlayerProfile p = ModContext.get().players().getOrCreate(target);
								p.addGlory(amt);
								ModContext.get().db().savePlayer(p);
								c.getSource().sendSuccess(() -> ModUtil.msg("§a✔ Ajouté +" + amt + " Gloire à " + target.getScoreboardName() + " (Total : " + p.getGlory() + ")."), true);
								return 1;
							})
						)
					)
				)
				.then(Commands.literal("take")
					.then(Commands.argument("joueur", EntityArgument.player())
						.then(Commands.argument("montant", IntegerArgumentType.integer(0))
							.executes(c -> {
								ServerPlayer target = EntityArgument.getPlayer(c, "joueur");
								int amt = IntegerArgumentType.getInteger(c, "montant");
								PlayerProfile p = ModContext.get().players().getOrCreate(target);
								p.addGlory(-amt);
								ModContext.get().db().savePlayer(p);
								c.getSource().sendSuccess(() -> ModUtil.msg("§a✔ Retiré -" + amt + " Gloire à " + target.getScoreboardName() + " (Total : " + p.getGlory() + ")."), true);
								return 1;
							})
						)
					)
				)
				.then(Commands.literal("set")
					.then(Commands.argument("joueur", EntityArgument.player())
						.then(Commands.argument("montant", IntegerArgumentType.integer(0))
							.executes(c -> {
								ServerPlayer target = EntityArgument.getPlayer(c, "joueur");
								int amt = IntegerArgumentType.getInteger(c, "montant");
								PlayerProfile p = ModContext.get().players().getOrCreate(target);
								p.setGlory(amt);
								ModContext.get().db().savePlayer(p);
								c.getSource().sendSuccess(() -> ModUtil.msg("§a✔ Gloire de " + target.getScoreboardName() + " fixée à " + p.getGlory() + "."), true);
								return 1;
							})
						)
					)
				)
			)
			.then(Commands.literal("rank")
				.then(Commands.argument("joueur", EntityArgument.player())
					.then(Commands.argument("grade", StringArgumentType.word())
						.executes(c -> {
							ServerPlayer target = EntityArgument.getPlayer(c, "joueur");
							String rawRank = StringArgumentType.getString(c, "grade");
							Rank rank = Rank.fromString(rawRank);
							PlayerProfile p = ModContext.get().players().getOrCreate(target);
							p.setRank(rank);
							ModContext.get().db().savePlayer(p);
							I18n.sendChat(target,
								"§6§l[Grades] §fUn administrateur vous a attribué le grade " + rank.getColoredName(Lang.FR) + " §f!",
								"§6§l[Ranks] §fAn administrator granted you the " + rank.getColoredName(Lang.EN) + " §frank!");
							c.getSource().sendSuccess(() -> ModUtil.msg("§a✔ Rank of " + target.getScoreboardName() + " -> " + rank.getDisplayName(I18n.defaultLang()) + "."), true);
							return 1;
						})
					)
				)
			)
			.then(Commands.literal("f")
				.then(Commands.literal("disband")
					.then(Commands.argument("faction", StringArgumentType.word())
						.executes(c -> {
							String fname = StringArgumentType.getString(c, "faction");
							Faction f = ModContext.get().factions().getFactionByName(fname);
							if (f == null) {
								c.getSource().sendFailure(ModUtil.msg("§c✖ Faction not found / introuvable : " + fname));
								return 0;
							}
							ModContext.get().factions().forceDisbandFaction(f, c.getSource().getServer(), c.getSource().getTextName());
							return 1;
						})
					)
				)
			)
			.then(Commands.literal("untag")
				.then(Commands.argument("joueur", EntityArgument.player())
					.executes(c -> {
						ServerPlayer target = EntityArgument.getPlayer(c, "joueur");
						ModContext.get().combat().untag(target.getUUID(), c.getSource().getServer(), true);
						c.getSource().sendSuccess(() -> ModUtil.msg("§a✔ Combat Tag cleared for " + target.getScoreboardName() + "."), true);
						return 1;
					})
				)
			)
			.then(Commands.literal("smuggler")
				.then(Commands.literal("spawn")
					.executes(c -> {
						ServerPlayer admin = c.getSource().getPlayerOrException();
						ModContext.get().tracking().spawnSmugglerAt((net.minecraft.server.level.ServerLevel) admin.level(), admin.getX(), admin.getY(), admin.getZ());
						I18n.sendChat(admin,
							"§5✔ Contrebandier invoqué à votre position !",
							"§5✔ Smuggler summoned at your location!");
						return 1;
					})
				)
			)
			.then(Commands.literal("lang")
				.then(Commands.literal("fr")
					.executes(c -> {
						ModContext ctx = ModContext.get();
						ctx.config().defaultLanguage = "fr";
						ctx.saveConfig();
						c.getSource().sendSuccess(() -> ModUtil.msg("§a✔ Langue par défaut du serveur fixée sur Français (fr)."), true);
						return 1;
					})
				)
				.then(Commands.literal("en")
					.executes(c -> {
						ModContext ctx = ModContext.get();
						ctx.config().defaultLanguage = "en";
						ctx.saveConfig();
						c.getSource().sendSuccess(() -> ModUtil.msg("§a✔ Server default language set to English (en)."), true);
						return 1;
					})
				)
			)
			.then(Commands.literal("power")
				.then(Commands.literal("set")
					.then(Commands.argument("joueur", EntityArgument.player())
						.then(Commands.argument("montant", IntegerArgumentType.integer(0))
							.executes(c -> {
								ServerPlayer target = EntityArgument.getPlayer(c, "joueur");
								int amt = IntegerArgumentType.getInteger(c, "montant");
								ModContext ctx = ModContext.get();
								PlayerProfile p = ctx.players().getOrCreate(target);
								p.setPower(amt, ctx.config().playerMaxPower);
								ctx.db().savePlayer(p);
								c.getSource().sendSuccess(() -> ModUtil.msg("§a✔ Power of " + target.getScoreboardName() + " -> " + p.getPower() + "/" + ctx.config().playerMaxPower + "."), true);
								return 1;
							})
						)
					)
				)
			)
		);
	}

	private static int setPlayerLangPref(ServerPlayer player, LangPreference pref) {
		ModContext ctx = ModContext.get();
		PlayerProfile profile = ctx.players().getOrCreate(player);
		profile.setLangPreference(pref);
		ctx.db().savePlayer(profile);
		ctx.scoreboard().forceSyncPlayer(player, player.level().getServer());
		Lang resolved = I18n.langOf(player);
		I18n.sendChat(player,
			"§a✔ Langue définie sur §eFrançais §7(Mode : " + pref.name() + ")§a !",
			"§a✔ Language set to §eEnglish §7(Mode: " + pref.name() + ")§a!");
		if (pref == LangPreference.AUTO) {
			I18n.sendChat(player,
				"§7(Détection automatique selon la langue de votre jeu Minecraft : §f" + (resolved == Lang.EN ? "English" : "Français") + "§7)",
				"§7(Auto-detected from your Minecraft client language: §f" + (resolved == Lang.EN ? "English" : "Français") + "§7)");
		}
		return 1;
	}
}
