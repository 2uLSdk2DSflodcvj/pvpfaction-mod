package fr.pvpfaction.gui;

import fr.pvpfaction.ModContext;
import fr.pvpfaction.config.ModConfig;
import fr.pvpfaction.i18n.I18n;
import fr.pvpfaction.i18n.Lang;
import fr.pvpfaction.logic.ClaimPricing;
import fr.pvpfaction.model.BountyEntry;
import fr.pvpfaction.model.Faction;
import fr.pvpfaction.model.FactionRole;
import fr.pvpfaction.model.PlayerProfile;
import fr.pvpfaction.model.Rank;
import fr.pvpfaction.model.RelationType;
import fr.pvpfaction.util.ModUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.IntConsumer;

public class ServerGuiManager {
	private static final DecimalFormat KD_FMT = new DecimalFormat("0.00");
	private final ModContext ctx;
	private final FactionMenuGui factionMenuGui;

	public ServerGuiManager(ModContext ctx) {
		this.ctx = ctx;
		this.factionMenuGui = new FactionMenuGui(ctx);
	}

	public FactionMenuGui factionMenu() {
		return factionMenuGui;
	}

	public void openMyFactionMenuGui(ServerPlayer viewer) {
		factionMenuGui.openMainMenu(viewer);
	}

	private static ChestMenu createReadOnlyMenu(int syncId, net.minecraft.world.entity.player.Inventory inv, SimpleContainer container, int rows, IntConsumer onSlotClick) {
		MenuType<?> type = rows == 3 ? MenuType.GENERIC_9x3 : MenuType.GENERIC_9x6;
		int slotCount = rows * 9;
		return new ChestMenu(type, syncId, inv, container, rows) {
			@Override
			public void clicked(int slotId, int button, ContainerInput input, Player clicker) {
				if (slotId >= 0 && slotId < slotCount) {
					onSlotClick.accept(slotId);
				}
			}

			@Override
			public ItemStack quickMoveStack(Player clicker, int index) {
				return ItemStack.EMPTY;
			}
		};
	}

	// === 1. GUI /ranks ===
	public void openRanksGui(ServerPlayer player) {
		Lang lang = I18n.langOf(player);
		boolean en = (lang == Lang.EN);
		PlayerProfile profile = ctx.players().getOrCreate(player);
		SimpleContainer container = new SimpleContainer(27);
		ItemStack bg = GuiItemHelper.createIcon(Items.STAINED_GLASS_PANE.gray(), "§8 ");
		for (int i = 0; i < 27; i++) {
			container.setItem(i, bg.copy());
		}

		// Slot 4: Current Player Summary
		container.setItem(4, GuiItemHelper.createIcon(
			Items.NETHER_STAR,
			en ? "§6§lYour Progression" : "§6§lVotre Progression",
			en ? List.of(
				"§7Current rank: " + profile.getRank().getColoredName(lang),
				"§7Your balance: §a" + ModUtil.formatMoney(profile.getBalance()),
				"§7Current Glory: §e" + profile.getGlory()
			) : List.of(
				"§7Grade actuel : " + profile.getRank().getColoredName(lang),
				"§7Votre solde : §a" + ModUtil.formatMoney(profile.getBalance()),
				"§7Gloire actuelle : §e" + profile.getGlory()
			)
		));

		ModConfig.RankSettings sEsclave = ctx.config().getRankSettings(Rank.ESCLAVE);
		ModConfig.RankSettings sPaysan = ctx.config().getRankSettings(Rank.PAYSAN);
		ModConfig.RankSettings sSoldat = ctx.config().getRankSettings(Rank.SOLDAT);
		ModConfig.RankSettings sPhilo = ctx.config().getRankSettings(Rank.PHILOSOPHE);

		container.setItem(10, buildRankCard(profile, Rank.ESCLAVE, Items.WOODEN_PICKAXE, sEsclave, lang, en ? List.of(
			"§8• §f" + sEsclave.maxHomes + " max home",
			"§8• §fTeleport warmup: §e" + sEsclave.teleportWarmupSeconds + "s",
			"§8• §fBase commands (/sell, /trade, /duel, /bounty, /f)"
		) : List.of(
			"§8• §f" + sEsclave.maxHomes + " home maximum",
			"§8• §fDélai téléportation : §e" + sEsclave.teleportWarmupSeconds + "s",
			"§8• §fCommandes de base (/sell, /trade, /duel, /bounty, /f)"
		)));
		container.setItem(12, buildRankCard(profile, Rank.PAYSAN, Items.IRON_HOE, sPaysan, lang, en ? List.of(
			"§8• §f" + sPaysan.maxHomes + " max homes",
			"§8• §fTeleport warmup: §e" + sPaysan.teleportWarmupSeconds + "s",
			"§8• §fCommands §a/craft §fand §a/hat",
			"§8• §f/sell bonus: §a+" + (int) Math.round(sPaysan.sellBonusRatio * 100) + " %"
		) : List.of(
			"§8• §f" + sPaysan.maxHomes + " homes maximum",
			"§8• §fDélai téléportation : §e" + sPaysan.teleportWarmupSeconds + "s",
			"§8• §fCommandes §a/craft §fet §a/hat",
			"§8• §fBonus vente /sell : §a+" + (int) Math.round(sPaysan.sellBonusRatio * 100) + " %"
		)));
		container.setItem(14, buildRankCard(profile, Rank.SOLDAT, Items.DIAMOND_SWORD, sSoldat, lang, en ? List.of(
			"§8• §f" + sSoldat.maxHomes + " max homes",
			"§8• §bInstant §fteleportation (0s)",
			"§8• §fCommands §9/tpahere §fand §9/near §7(100 blocks)",
			"§8• §f/sell bonus: §a+" + (int) Math.round(sSoldat.sellBonusRatio * 100) + " %"
		) : List.of(
			"§8• §f" + sSoldat.maxHomes + " homes maximum",
			"§8• §fTéléportation §binstantanée (0s)",
			"§8• §fCommandes §9/tpahere §fet §9/near §7(100 blocs)",
			"§8• §fBonus vente /sell : §a+" + (int) Math.round(sSoldat.sellBonusRatio * 100) + " %"
		)));
		container.setItem(16, buildRankCard(profile, Rank.PHILOSOPHE, Items.ENCHANTED_BOOK, sPhilo, lang, en ? List.of(
			"§8• §f" + sPhilo.maxHomes + " max homes",
			"§8• §bInstant §fteleportation (0s)",
			"§8• §fCommands §6/back §7(10 min)§f, §6/ec§f, §6/eat §7(5 min)§f, §6/bank §7(27 slots)",
			"§8• §f/sell bonus: §a+" + (int) Math.round(sPhilo.sellBonusRatio * 100) + " %"
		) : List.of(
			"§8• §f" + sPhilo.maxHomes + " homes maximum",
			"§8• §fTéléportation §binstantanée (0s)",
			"§8• §fCommandes §6/back §7(10 min)§f, §6/ec§f, §6/eat §7(5 min)§f, §6/bank §7(27 slots)",
			"§8• §fBonus vente /sell : §a+" + (int) Math.round(sPhilo.sellBonusRatio * 100) + " %"
		)));

		Rank next = profile.getRank().next();
		if (next != null) {
			ModConfig.RankSettings nextSettings = ctx.config().getRankSettings(next);
			container.setItem(22, GuiItemHelper.createIcon(
				Items.EMERALD_BLOCK,
				en
					? ("§a§l⬆ BUY RANK " + next.getDisplayName(lang).toUpperCase())
					: ("§a§l⬆ ACHETER LE GRADE " + next.getDisplayName(lang).toUpperCase()),
				en ? List.of(
					"§7Price: §6" + ModUtil.formatMoney(nextSettings.price),
					"§7Your balance: §e" + ModUtil.formatMoney(profile.getBalance()),
					"",
					(profile.getBalance() + 1e-6 >= nextSettings.price
						? "§a▶ Click here to purchase this rank!"
						: "§c✖ Insufficient balance right now.")
				) : List.of(
					"§7Prix : §6" + ModUtil.formatMoney(nextSettings.price),
					"§7Votre solde : §e" + ModUtil.formatMoney(profile.getBalance()),
					"",
					(profile.getBalance() + 1e-6 >= nextSettings.price
						? "§a▶ Cliquez ici pour acheter ce grade !"
						: "§c✖ Solde insuffisant pour l'instant.")
				)
			));
		} else {
			container.setItem(22, GuiItemHelper.createIcon(
				Items.GOLD_BLOCK,
				en ? "§6§l✦ MAXIMUM RANK UNLOCKED" : "§6§l✦ GRADE MAXIMUM DÉBLOQUÉ",
				en ? "§7You have reached the top of the hierarchy!" : "§7Vous avez atteint le sommet de la hiérarchie !"
			));
		}

		player.openMenu(new SimpleMenuProvider(
			(syncId, inv, p) -> createReadOnlyMenu(syncId, inv, container, 3, slot -> {
				if (slot == 22 || (slot == 12 && profile.getRank() == Rank.ESCLAVE)
					|| (slot == 14 && profile.getRank() == Rank.PAYSAN)
					|| (slot == 16 && profile.getRank() == Rank.SOLDAT)) {
					if (ctx.ranks().purchaseNextRank(player)) {
						openRanksGui(player);
					}
				}
			}),
			Component.literal(en ? "§8Ranks & Progression (/ranks)" : "§8Grades & Progression (/ranks)")
		));
	}

	private ItemStack buildRankCard(PlayerProfile viewer, Rank rank, Item icon, ModConfig.RankSettings settings, Lang lang, List<String> perks) {
		boolean en = (lang == Lang.EN);
		boolean unlocked = viewer.getRank().isAtLeast(rank);
		boolean isNext = viewer.getRank().next() == rank;
		ArrayList<String> lore = new ArrayList<>();
		lore.add((en ? "§7Price: " : "§7Prix : ") + (settings.price <= 0 ? (en ? "§aFree" : "§aGratuit") : "§6" + ModUtil.formatMoney(settings.price)));
		lore.add("");
		lore.add(en ? "§ePerks:" : "§eAvantages :");
		lore.addAll(perks);
		lore.add("");
		if (unlocked) {
			lore.add(en ? "§a✔ Already unlocked" : "§a✔ Déjà débloqué");
		} else if (isNext) {
			lore.add(en ? "§e▶ Click to purchase this tier!" : "§e▶ Cliquez pour acheter ce palier !");
		} else {
			lore.add(en ? "§c🔒 Unlock the previous rank first" : "§c🔒 Débloquez d'abord le grade précédent");
		}
		return GuiItemHelper.createIcon(icon, rank.getColoredName(lang), lore);
	}

	// === 2. Bouton Inventaire #2 : GUI Paginé des Factions ===
	public void openFactionsListGui(ServerPlayer viewer, int page) {
		Lang lang = I18n.langOf(viewer);
		boolean en = (lang == Lang.EN);
		List<Faction> all = ctx.factions().getAllFactionsSortedByGlory();
		int perPage = 45;
		int maxPage = Math.max(0, (all.size() - 1) / perPage);
		int safePage = Math.max(0, Math.min(page, maxPage));

		SimpleContainer container = new SimpleContainer(54);
		int start = safePage * perPage;
		int end = Math.min(all.size(), start + perPage);

		for (int i = start; i < end; i++) {
			Faction f = all.get(i);
			PlayerProfile leaderProf = ctx.players().getByUuid(f.getLeaderUuid());
			String leaderName = leaderProf != null ? leaderProf.getName() : (en ? "Unknown" : "Inconnu");
			int totalGlory = ctx.factions().getTotalFactionGlory(f);
			int curPower = ctx.factions().getTotalFactionPower(f);
			int maxPower = ctx.factions().getMaxFactionPower(f);
			int claims = ctx.claims().countFactionClaims(f.getId());
			int maxClaims = ClaimPricing.calculateMaxClaimsFromPower(curPower, ctx.config());

			container.setItem(i - start, GuiItemHelper.createIcon(
				Items.BANNER.white(),
				"§6#" + (i + 1) + " " + f.getColorCode() + f.getName(),
				en ? List.of(
					"§7Leader: §c" + leaderName,
					"§7Members: §f" + f.getMembers().size() + " / " + f.getMaxMembersAllowed(),
					"§7Faction Power: §b" + curPower + " / " + maxPower,
					"§7Territories: §b" + claims + " / " + maxClaims + " chunk(s)",
					"§7Total Glory: §6§l" + totalGlory + " pts",
					"",
					"§e▶ Click to view detailed profile!"
				) : List.of(
					"§7Chef : §c" + leaderName,
					"§7Membres : §f" + f.getMembers().size() + " / " + f.getMaxMembersAllowed(),
					"§7Power Faction : §b" + curPower + " / " + maxPower,
					"§7Territoires : §b" + claims + " / " + maxClaims + " chunk(s)",
					"§7Gloire cumulée : §6§l" + totalGlory + " pts",
					"",
					"§e▶ Cliquez pour voir la fiche détaillée !"
				)
			));
		}

		ItemStack filler = GuiItemHelper.createIcon(Items.STAINED_GLASS_PANE.gray(), "§8 ");
		for (int s = 45; s < 54; s++) {
			container.setItem(s, filler.copy());
		}
		if (safePage > 0) {
			container.setItem(45, GuiItemHelper.createIcon(Items.ARROW, en ? "§e◀ Previous Page" : "§e◀ Page précédente"));
		}
		container.setItem(49, GuiItemHelper.createIcon(
			Items.BOOK,
			en ? "§6§lServer Factions" : "§6§lFactions du Serveur",
			(en ? "§7Total: §e" : "§7Total : §e") + all.size() + " faction(s)",
			(en ? "§7Page: §f" : "§7Page : §f") + (safePage + 1) + "/" + (maxPage + 1)
		));
		if (safePage < maxPage) {
			container.setItem(53, GuiItemHelper.createIcon(Items.ARROW, en ? "§eNext Page ▶" : "§ePage suivante ▶"));
		}

		viewer.openMenu(new SimpleMenuProvider(
			(syncId, inv, p) -> createReadOnlyMenu(syncId, inv, container, 6, slot -> {
				if (slot >= 0 && slot < (end - start)) {
					Faction clicked = all.get(start + slot);
					openFactionDetailGui(viewer, clicked, safePage);
				} else if (slot == 45 && safePage > 0) {
					openFactionsListGui(viewer, safePage - 1);
				} else if (slot == 53 && safePage < maxPage) {
					openFactionsListGui(viewer, safePage + 1);
				}
			}),
			Component.literal("§8Factions (" + (safePage + 1) + "/" + (maxPage + 1) + ")")
		));
	}

	// === 2b. Fiche Détaillée d'une Faction (Membres en ligne/hors-ligne, Diplomatie, Power, Claims & Éligibilité Force Unclaim) ===
	public void openFactionDetailGui(ServerPlayer viewer, Faction targetFaction, int returnPage) {
		Lang lang = I18n.langOf(viewer);
		boolean en = (lang == Lang.EN);
		MinecraftServer server = viewer.level().getServer();
		PlayerProfile viewerProfile = ctx.players().getOrCreate(viewer);
		Faction viewerFaction = ctx.factions().getPlayerFaction(viewer.getUUID());

		SimpleContainer container = new SimpleContainer(54);
		ItemStack border = GuiItemHelper.createIcon(Items.STAINED_GLASS_PANE.gray(), "§8 ");
		for (int s = 0; s < 9; s++) container.setItem(s, border.copy());
		for (int s = 45; s < 54; s++) container.setItem(s, border.copy());

		// Diplomatic relation string
		String relationLabel;
		boolean isOwnFaction = (viewerFaction != null && viewerFaction.getId().equals(targetFaction.getId()));
		RelationType relType = (viewerFaction != null && !isOwnFaction)
			? ctx.factions().getRelation(viewerFaction.getId(), targetFaction.getId())
			: RelationType.NEUTRAL;
		if (isOwnFaction) {
			relationLabel = en ? "§aYour Faction" : "§aVotre Faction";
		} else {
			relationLabel = switch (relType) {
				case ALLY -> en ? "§bAlly" : "§bAllié";
				case ENEMY -> en ? "§cEnemy" : "§cEnnemi";
				case NEUTRAL -> en ? "§fNeutral" : "§fNeutre";
			};
		}

		int onlineCount = server != null ? ctx.factions().getOnlineMemberCount(targetFaction, server) : 0;
		int totalMembers = targetFaction.getMembers().size();
		int curPower = ctx.factions().getTotalFactionPower(targetFaction);
		int maxPower = ctx.factions().getMaxFactionPower(targetFaction);
		int claims = ctx.claims().countFactionClaims(targetFaction.getId());
		int maxClaims = ClaimPricing.calculateMaxClaimsFromPower(curPower, ctx.config());
		int totalGlory = ctx.factions().getTotalFactionGlory(targetFaction);

		// Slot 3: General Faction Summary
		container.setItem(3, GuiItemHelper.createIcon(
			Items.SHIELD,
			"§6§lFaction " + targetFaction.getName(),
			en ? List.of(
				"§7Diplomatic status: " + relationLabel,
				"§7Online: §a" + onlineCount + " §7/ §f" + totalMembers,
				"§7Current Power: §b" + curPower + " §7/ §f" + maxPower,
				"§7Claims: §e" + claims + " §7/ §f" + maxClaims,
				"§7Total Glory: §6" + totalGlory + " pts"
			) : List.of(
				"§7Statut diplomatique : " + relationLabel,
				"§7Connectés : §a" + onlineCount + " §7/ §f" + totalMembers,
				"§7Power actuel : §b" + curPower + " §7/ §f" + maxPower,
				"§7Claims : §e" + claims + " §7/ §f" + maxClaims,
				"§7Gloire cumulée : §6" + totalGlory + " pts"
			)
		));

		// Slot 5: Force Unclaim Eligibility Indicator
		PlayerProfile leaderProfile = ctx.players().getByUuid(targetFaction.getLeaderUuid());
		int leaderGlory = leaderProfile != null ? leaderProfile.getGlory() : ctx.config().startingGlory;
		String leaderName = leaderProfile != null ? leaderProfile.getName() : (en ? "Leader" : "Chef");

		boolean condNotOwnOrAlly = !isOwnFaction && relType != RelationType.ALLY;
		boolean condMoreGlory = viewerProfile.getGlory() > leaderGlory;
		boolean condKilledMember = ctx.factions().hasKilledMemberOfFaction(viewer.getUUID(), targetFaction);
		boolean isEnemy = (relType == RelationType.ENEMY);
		double forceCost = ClaimPricing.calculateForceUnclaimCost(isEnemy, targetFaction.getClaimDefenseTier(), ctx.config());
		int defenseBonusPct = (int) Math.round(targetFaction.getClaimDefenseExtraCostRatio() * 100.0);
		boolean condEnoughMoney = viewerProfile.getBalance() + 1e-6 >= forceCost;
		boolean hasClaimsToRaid = claims > 0;

		boolean eligible = condNotOwnOrAlly && condMoreGlory && condKilledMember && condEnoughMoney && hasClaimsToRaid;

		List<String> fuLore = new ArrayList<>();
		if (isOwnFaction) {
			fuLore.add(en ? "§c✖ This is your own faction." : "§c✖ Il s'agit de votre propre faction.");
		} else if (relType == RelationType.ALLY) {
			fuLore.add(en ? "§c✖ Forbidden against an allied faction." : "§c✖ Impossible contre une faction alliée.");
		} else if (en) {
			fuLore.add((condMoreGlory ? "§a✔ " : "§c✖ ") + "Glory > Leader (" + leaderName + "): §e"
				+ viewerProfile.getGlory() + " §7vs §e" + leaderGlory);
			fuLore.add((condKilledMember ? "§a✔ " : "§c✖ ") + "Recorded PvP kill on a member");
			fuLore.add((condEnoughMoney ? "§a✔ " : "§c✖ ") + "Required cost: §6" + ModUtil.formatMoney(forceCost)
				+ (isEnemy ? " §7(-20% Enemy)" : "")
				+ (defenseBonusPct > 0 ? " §c(+" + defenseBonusPct + "% Reinforced)" : ""));
			fuLore.add((hasClaimsToRaid ? "§a✔ " : "§c✖ ") + "Active claims: §b" + claims + " chunk(s)");
			fuLore.add("");
			fuLore.add(eligible
				? "§a§l✔ ELIGIBLE FOR /f forceunclaim!"
				: "§c§l✖ CONDITIONS NOT MET");
		} else {
			fuLore.add((condMoreGlory ? "§a✔ " : "§c✖ ") + "Gloire > Chef (" + leaderName + ") : §e"
				+ viewerProfile.getGlory() + " §7vs §e" + leaderGlory);
			fuLore.add((condKilledMember ? "§a✔ " : "§c✖ ") + "Kill PvP enregistré sur un membre");
			fuLore.add((condEnoughMoney ? "§a✔ " : "§c✖ ") + "Coût requis : §6" + ModUtil.formatMoney(forceCost)
				+ (isEnemy ? " §7(-20% Ennemi)" : "")
				+ (defenseBonusPct > 0 ? " §c(+" + defenseBonusPct + "% Renforcé)" : ""));
			fuLore.add((hasClaimsToRaid ? "§a✔ " : "§c✖ ") + "Territoires actifs : §b" + claims + " chunk(s)");
			fuLore.add("");
			fuLore.add(eligible
				? "§a§l✔ ÉLIGIBLE AU /f forceunclaim !"
				: "§c§l✖ CONDITIONS NON REMPLIES");
		}
		container.setItem(5, GuiItemHelper.createIcon(
			eligible ? Items.EMERALD_BLOCK : Items.REDSTONE_BLOCK,
			en ? "§6§l/f forceunclaim Status" : "§6§lStatut /f forceunclaim",
			fuLore
		));

		// Slots 9..44: Members sorted by Role power descending
		List<Map.Entry<UUID, FactionRole>> sortedMembers = new ArrayList<>(targetFaction.getMembers().entrySet());
		sortedMembers.sort(Comparator.<Map.Entry<UUID, FactionRole>>comparingInt(e -> e.getValue().getPowerLevel()).reversed());

		int slotIdx = 9;
		for (var entry : sortedMembers) {
			if (slotIdx >= 45) break;
			UUID mUuid = entry.getKey();
			FactionRole role = entry.getValue();
			PlayerProfile mp = ctx.players().getByUuid(mUuid);
			String mName = mp != null ? mp.getName() : mUuid.toString().substring(0, 8);
			int mGlory = mp != null ? mp.getGlory() : ctx.config().startingGlory;
			int mPower = mp != null ? mp.getPower() : ctx.config().playerStartingPower;
			boolean online = (server != null && server.getPlayerList().getPlayer(mUuid) != null);

			container.setItem(slotIdx++, GuiItemHelper.createIcon(
				online ? Items.DYE.lime() : Items.DYE.gray(),
				(online ? "§a● " : "§7○ ") + role.getColoredName(lang) + " §f" + mName,
				en ? List.of(
					"§7Status: " + (online ? "§aOnline" : "§8Offline"),
					"§7Role: " + role.getColoredName(lang),
					"§7Glory: §e" + mGlory + " pts",
					"§7Power: §b" + mPower + " / " + ctx.config().playerMaxPower
				) : List.of(
					"§7Statut : " + (online ? "§aEn ligne" : "§8Hors-ligne"),
					"§7Rang : " + role.getColoredName(lang),
					"§7Gloire : §e" + mGlory + " pts",
					"§7Power : §b" + mPower + " / " + ctx.config().playerMaxPower
				)
			));
		}

		container.setItem(49, GuiItemHelper.createIcon(
			Items.ARROW,
			en ? "§e◀ Back to Factions List" : "§e◀ Retour à la liste des factions",
			en ? "§7Click to return to the previous page." : "§7Cliquez pour revenir à la page précédente."
		));

		viewer.openMenu(new SimpleMenuProvider(
			(syncId, inv, p) -> createReadOnlyMenu(syncId, inv, container, 6, slot -> {
				if (slot == 49) {
					openFactionsListGui(viewer, returnPage);
				}
			}),
			Component.literal((en ? "§8Faction Profile: " : "§8Fiche Faction : ") + targetFaction.getName())
		));
	}

	// === 6. Catalogue Paginé « Grille des tarifs » (/sell) ===
	public void openSellPriceCatalogGui(ServerPlayer viewer, int page) {
		boolean en = I18n.isEn(viewer);
		PlayerProfile profile = ctx.players().getOrCreate(viewer);
		int rankBonusPct = (int) Math.round(ctx.economy().getRankSellBonusRatio(profile) * 100.0);
		int factionBonusPct = (int) Math.round(ctx.economy().getFactionSellBonusRatio(profile) * 100.0);
		double bonusRatio = ctx.economy().getTotalSellBonusRatio(profile);
		double bonusMult = 1.0 + bonusRatio;
		int bonusPct = rankBonusPct + factionBonusPct;

		record CatalogItem(Item item, double baseUnit) {
		}
		List<CatalogItem> catalog = new ArrayList<>();
		for (var e : ctx.config().sellPrices.entrySet()) {
			if (e.getValue() == null || e.getValue() <= 0.0) continue;
			Identifier id = Identifier.tryParse(e.getKey());
			if (id == null) continue;
			Item item = BuiltInRegistries.ITEM.getValue(id);
			if (item != null && item != Items.AIR) {
				catalog.add(new CatalogItem(item, e.getValue()));
			}
		}

		int perPage = 45;
		int maxPage = Math.max(0, (catalog.size() - 1) / perPage);
		int safePage = Math.max(0, Math.min(page, maxPage));

		SimpleContainer container = new SimpleContainer(54);
		int start = safePage * perPage;
		int end = Math.min(catalog.size(), start + perPage);

		for (int i = start; i < end; i++) {
			CatalogItem ci = catalog.get(i);
			double unitWithBonus = ci.baseUnit() * bonusMult;
			double stack64WithBonus = unitWithBonus * 64.0;

			List<String> lore = new ArrayList<>();
			if (en) {
				lore.add("§7Unit price (x1): §a" + ModUtil.formatMoney(unitWithBonus));
				lore.add("§7Stack price (x64): §6§l" + ModUtil.formatMoney(stack64WithBonus));
				if (bonusPct > 0) {
					lore.add("§b✦ Includes your combined bonus: §a+" + bonusPct + "% §7(Rank +" + rankBonusPct + "%, Faction +" + factionBonusPct + "%)");
				} else {
					lore.add("§8Rank up (/ranks) or upgrade your faction (/f menu)!");
				}
			} else {
				lore.add("§7Prix à l'unité (x1) : §a" + ModUtil.formatMoney(unitWithBonus));
				lore.add("§7Prix au stack (x64) : §6§l" + ModUtil.formatMoney(stack64WithBonus));
				if (bonusPct > 0) {
					lore.add("§b✦ Inclut vos bonus cumulés : §a+" + bonusPct + " % §7(Grade +" + rankBonusPct + "%, Faction +" + factionBonusPct + "%)");
				} else {
					lore.add("§8Montez en grade (/ranks) ou améliorez votre faction (/f menu) !");
				}
			}
			// Do not override custom name if we want client-localized vanilla item name, or keep yellow formatting via Component.translatable!
			ItemStack stack = new ItemStack(ci.item());
			Component coloredItemName = Component.literal("§e").append(Component.translatable(ci.item().getDescriptionId()));
			stack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, coloredItemName);
			List<Component> loreComponents = lore.stream().map(line -> (Component) Component.literal(line)).toList();
			stack.set(net.minecraft.core.component.DataComponents.LORE, new net.minecraft.world.item.component.ItemLore(loreComponents));
			container.setItem(i - start, stack);
		}

		ItemStack filler = GuiItemHelper.createIcon(Items.STAINED_GLASS_PANE.gray(), "§8 ");
		for (int s = 45; s < 54; s++) {
			container.setItem(s, filler.copy());
		}
		if (safePage > 0) {
			container.setItem(45, GuiItemHelper.createIcon(Items.ARROW, en ? "§e◀ Previous Page" : "§e◀ Page précédente"));
		}
		container.setItem(49, GuiItemHelper.createIcon(
			Items.CHEST,
			en ? "§a◀ Back to Sell Menu (/sell)" : "§a◀ Retour au menu de vente (/sell)",
			en ? "§7Click to deposit and sell your items." : "§7Cliquez pour déposer et vendre vos objets."
		));
		if (safePage < maxPage) {
			container.setItem(53, GuiItemHelper.createIcon(Items.ARROW, en ? "§eNext Page ▶" : "§ePage suivante ▶"));
		}

		viewer.openMenu(new SimpleMenuProvider(
			(syncId, inv, p) -> createReadOnlyMenu(syncId, inv, container, 6, slot -> {
				if (slot == 45 && safePage > 0) openSellPriceCatalogGui(viewer, safePage - 1);
				else if (slot == 49) ctx.economy().openSellGui(viewer);
				else if (slot == 53 && safePage < maxPage) openSellPriceCatalogGui(viewer, safePage + 1);
			}),
			Component.literal((en ? "§8Price Catalog (" : "§8Grille des Tarifs (") + (safePage + 1) + "/" + (maxPage + 1) + ")")
		));
	}

	// === 3. Bouton Inventaire #5 : Classement Richesse ===
	public void openWealthLeaderboardGui(ServerPlayer viewer, int page) {
		Lang lang = I18n.langOf(viewer);
		boolean en = (lang == Lang.EN);
		PlayerProfile viewerProfile = ctx.players().getOrCreate(viewer);
		List<PlayerProfile> all = ctx.players().getTopByBalance();
		int perPage = 45;
		int maxPage = Math.max(0, (all.size() - 1) / perPage);
		int safePage = Math.max(0, Math.min(page, maxPage));

		SimpleContainer container = new SimpleContainer(54);
		int start = safePage * perPage;
		int end = Math.min(all.size(), start + perPage);

		for (int i = start; i < end; i++) {
			PlayerProfile p = all.get(i);
			int rankPos = i + 1;
			Item icon = switch (rankPos) {
				case 1 -> Items.GOLD_BLOCK;
				case 2 -> Items.IRON_BLOCK;
				case 3 -> Items.EMERALD_BLOCK;
				default -> Items.PLAYER_HEAD;
			};
			container.setItem(i - start, GuiItemHelper.createIcon(
				icon,
				"§6#" + rankPos + " §e" + p.getName(),
				en ? List.of(
					"§7Rank: " + p.getRank().getColoredName(lang),
					"§7Exact balance: §a§l" + ModUtil.formatMoney(p.getBalance()),
					(rankPos <= 10 ? "§d✦ Top 10 Wealth Member" : "§8Global ranking")
				) : List.of(
					"§7Grade : " + p.getRank().getColoredName(lang),
					"§7Solde exact : §a§l" + ModUtil.formatMoney(p.getBalance()),
					(rankPos <= 10 ? "§d✦ Membre du Top 10 Richesse" : "§8Classement général")
				)
			));
		}

		ItemStack filler = GuiItemHelper.createIcon(Items.STAINED_GLASS_PANE.gray(), "§8 ");
		for (int s = 45; s < 54; s++) {
			container.setItem(s, filler.copy());
		}
		if (safePage > 0) {
			container.setItem(45, GuiItemHelper.createIcon(Items.ARROW, en ? "§e◀ Previous Page" : "§e◀ Page précédente"));
		}

		int myPos = ctx.players().getWealthRank1Based(viewer.getUUID());
		container.setItem(49, GuiItemHelper.createIcon(
			Items.SUNFLOWER,
			(en ? "§6§lYour Position: #" : "§6§lVotre Position : #") + (myPos > 0 ? myPos : "?"),
			en ? List.of(
				"§7Your balance: §a" + ModUtil.formatMoney(viewerProfile.getBalance()),
				"§7Ranked players: §f" + all.size()
			) : List.of(
				"§7Votre solde : §a" + ModUtil.formatMoney(viewerProfile.getBalance()),
				"§7Joueurs classés : §f" + all.size()
			)
		));
		if (safePage < maxPage) {
			container.setItem(53, GuiItemHelper.createIcon(Items.ARROW, en ? "§eNext Page ▶" : "§ePage suivante ▶"));
		}

		viewer.openMenu(new SimpleMenuProvider(
			(syncId, inv, p) -> createReadOnlyMenu(syncId, inv, container, 6, slot -> {
				if (slot == 45 && safePage > 0) openWealthLeaderboardGui(viewer, safePage - 1);
				else if (slot == 53 && safePage < maxPage) openWealthLeaderboardGui(viewer, safePage + 1);
			}),
			Component.literal((en ? "§8Wealth Leaderboard (" : "§8Classement Richesse (") + (safePage + 1) + "/" + (maxPage + 1) + ")")
		));
	}

	// === 4. Bouton Inventaire #6 : Classement Gloire (avec accès rapide vers /bounties) ===
	public void openGloryLeaderboardGui(ServerPlayer viewer, int page) {
		boolean en = I18n.isEn(viewer);
		PlayerProfile viewerProfile = ctx.players().getOrCreate(viewer);
		List<PlayerProfile> all = ctx.players().getTopByGlory();
		int perPage = 45;
		int maxPage = Math.max(0, (all.size() - 1) / perPage);
		int safePage = Math.max(0, Math.min(page, maxPage));

		SimpleContainer container = new SimpleContainer(54);
		int start = safePage * perPage;
		int end = Math.min(all.size(), start + perPage);

		for (int i = start; i < end; i++) {
			PlayerProfile p = all.get(i);
			int rankPos = i + 1;
			Item icon = switch (rankPos) {
				case 1 -> Items.DIAMOND_SWORD;
				case 2 -> Items.IRON_SWORD;
				case 3 -> Items.GOLDEN_SWORD;
				default -> Items.PLAYER_HEAD;
			};
			BountyEntry activeBounty = ctx.bounties().getBounty(p.getUuid());
			container.setItem(i - start, GuiItemHelper.createIcon(
				icon,
				"§c#" + rankPos + " §e" + p.getName(),
				en ? List.of(
					"§7Glory: §6§l" + p.getGlory() + " pts",
					"§7Kills / Deaths: §a" + p.getKills() + " §7/ §c" + p.getDeaths() + " §7(Ratio: §b" + KD_FMT.format(p.getKdRatio()) + "§7)",
					(activeBounty != null ? "§4🎯 Active bounty: §6" + ModUtil.formatMoney(activeBounty.totalAmount()) : "§8No active bounty")
				) : List.of(
					"§7Gloire : §6§l" + p.getGlory() + " pts",
					"§7Kills / Morts : §a" + p.getKills() + " §7/ §c" + p.getDeaths() + " §7(Ratio : §b" + KD_FMT.format(p.getKdRatio()) + "§7)",
					(activeBounty != null ? "§4🎯 Prime active : §6" + ModUtil.formatMoney(activeBounty.totalAmount()) : "§8Aucune prime active")
				)
			));
		}

		ItemStack filler = GuiItemHelper.createIcon(Items.STAINED_GLASS_PANE.gray(), "§8 ");
		for (int s = 45; s < 54; s++) {
			container.setItem(s, filler.copy());
		}
		if (safePage > 0) {
			container.setItem(45, GuiItemHelper.createIcon(Items.ARROW, en ? "§e◀ Previous Page" : "§e◀ Page précédente"));
		}

		int myPos = ctx.players().getGloryRank1Based(viewer.getUUID());
		container.setItem(48, GuiItemHelper.createIcon(
			Items.NETHER_STAR,
			(en ? "§6§lYour Position: #" : "§6§lVotre Position : #") + (myPos > 0 ? myPos : "?"),
			en ? List.of(
				"§7Your Glory: §e" + viewerProfile.getGlory() + " pts",
				"§7Kills / Deaths: §a" + viewerProfile.getKills() + " §7/ §c" + viewerProfile.getDeaths()
					+ " §7(K/D: §b" + KD_FMT.format(viewerProfile.getKdRatio()) + "§7)"
			) : List.of(
				"§7Votre Gloire : §e" + viewerProfile.getGlory() + " pts",
				"§7Kills / Morts : §a" + viewerProfile.getKills() + " §7/ §c" + viewerProfile.getDeaths()
					+ " §7(K/D : §b" + KD_FMT.format(viewerProfile.getKdRatio()) + "§7)"
			)
		));

		// Quick access button to active /bounties
		int activeBountiesCount = ctx.bounties().getAllSortedBounties().size();
		container.setItem(50, GuiItemHelper.createIcon(
			Items.SKELETON_SKULL,
			en ? "§4§l🎯 ACTIVE BOUNTIES (/bounties)" : "§4§l🎯 PRIMES ACTIVES (/bounties)",
			en ? List.of(
				"§7Wanted targets: §c" + activeBountiesCount,
				"",
				"§e▶ Click to browse active bounties!"
			) : List.of(
				"§7Cibles recherchées : §c" + activeBountiesCount,
				"",
				"§e▶ Cliquez pour consulter les primes !"
			)
		));

		if (safePage < maxPage) {
			container.setItem(53, GuiItemHelper.createIcon(Items.ARROW, en ? "§eNext Page ▶" : "§ePage suivante ▶"));
		}

		viewer.openMenu(new SimpleMenuProvider(
			(syncId, inv, p) -> createReadOnlyMenu(syncId, inv, container, 6, slot -> {
				if (slot == 45 && safePage > 0) openGloryLeaderboardGui(viewer, safePage - 1);
				else if (slot == 50) openBountiesGui(viewer, 0);
				else if (slot == 53 && safePage < maxPage) openGloryLeaderboardGui(viewer, safePage + 1);
			}),
			Component.literal((en ? "§8Glory Leaderboard (" : "§8Classement Gloire (") + (safePage + 1) + "/" + (maxPage + 1) + ")")
		));
	}

	// === 5. GUI /bounties ===
	public void openBountiesGui(ServerPlayer viewer, int page) {
		boolean en = I18n.isEn(viewer);
		List<BountyEntry> list = ctx.bounties().getAllSortedBounties();
		int perPage = 45;
		int maxPage = Math.max(0, (list.size() - 1) / perPage);
		int safePage = Math.max(0, Math.min(page, maxPage));

		SimpleContainer container = new SimpleContainer(54);
		int start = safePage * perPage;
		int end = Math.min(list.size(), start + perPage);

		for (int i = start; i < end; i++) {
			BountyEntry b = list.get(i);
			PlayerProfile targetProf = ctx.players().getByUuid(b.targetUuid());
			int glory = targetProf != null ? targetProf.getGlory() : ctx.config().startingGlory;
			container.setItem(i - start, GuiItemHelper.createIcon(
				Items.WITHER_SKELETON_SKULL,
				"§c🎯 " + b.targetName(),
				en ? List.of(
					"§7Total bounty: §6§l" + ModUtil.formatMoney(b.totalAmount()),
					"§7Target Glory: §e" + glory + " pts",
					"",
					"§7Eliminate this player in open PvP",
					"§7to claim the entire bounty!"
				) : List.of(
					"§7Prime totale : §6§l" + ModUtil.formatMoney(b.totalAmount()),
					"§7Gloire de la cible : §e" + glory + " pts",
					"",
					"§7Éliminez ce joueur en PvP ouvert pour",
					"§7empocher l'intégralité de la prime !"
				)
			));
		}

		ItemStack filler = GuiItemHelper.createIcon(Items.STAINED_GLASS_PANE.gray(), "§8 ");
		for (int s = 45; s < 54; s++) {
			container.setItem(s, filler.copy());
		}
		if (safePage > 0) {
			container.setItem(45, GuiItemHelper.createIcon(Items.ARROW, en ? "§e◀ Previous Page" : "§e◀ Page précédente"));
		}
		container.setItem(49, GuiItemHelper.createIcon(
			Items.COMPASS,
			en ? "§6◀ Back to Glory Leaderboard" : "§6◀ Retour au Classement Gloire",
			en ? "§7Click to return to Top Glory." : "§7Cliquez pour revenir au Top Gloire."
		));
		if (safePage < maxPage) {
			container.setItem(53, GuiItemHelper.createIcon(Items.ARROW, en ? "§eNext Page ▶" : "§ePage suivante ▶"));
		}

		viewer.openMenu(new SimpleMenuProvider(
			(syncId, inv, p) -> createReadOnlyMenu(syncId, inv, container, 6, slot -> {
				if (slot == 45 && safePage > 0) openBountiesGui(viewer, safePage - 1);
				else if (slot == 49) openGloryLeaderboardGui(viewer, 0);
				else if (slot == 53 && safePage < maxPage) openBountiesGui(viewer, safePage + 1);
			}),
			Component.literal((en ? "§8Active Bounties (" : "§8Primes Actives (") + list.size() + ")")
		));
	}
}
