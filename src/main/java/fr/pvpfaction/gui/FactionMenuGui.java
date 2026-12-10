package fr.pvpfaction.gui;

import fr.pvpfaction.ModContext;
import fr.pvpfaction.i18n.I18n;
import fr.pvpfaction.i18n.Lang;
import fr.pvpfaction.logic.ClaimPricing;
import fr.pvpfaction.model.Faction;
import fr.pvpfaction.model.FactionRole;
import fr.pvpfaction.model.FactionUpgrade;
import fr.pvpfaction.model.LocationData;
import fr.pvpfaction.model.PlayerProfile;
import fr.pvpfaction.model.RelationType;
import fr.pvpfaction.network.PvpNetworking;
import fr.pvpfaction.util.ModUtil;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;

/**
 * Interactive General Faction Menu (/f menu) & submenus (bilingual FR / EN):
 * - Main Dashboard (Header rename & color selector, interactive Member heads & roles, Quick Actions)
 * - No-Faction Creation & Invitations Screen
 * - Member Management Action Screen (Promote, Demote, Kick, Transfer Leadership)
 * - Treasury (/f money) Quick Deposit / Withdraw Screen
 * - Diplomacy & Territories Screen (Allies, Enemies, Claims, /f claim, /f unclaim, /f seechunks)
 * - 14-Color Faction Palette Selector
 * - 8 Paid Faction Upgrades Shop (debited from /f money treasury by Leader & Officers)
 */
public class FactionMenuGui {
	private record ColorOption(String code, String labelFr, String labelEn, Item icon) {
		public String label(Lang lang) {
			return lang == Lang.EN ? labelEn : labelFr;
		}
	}

	private static final List<ColorOption> COLOR_PALETTE = List.of(
		new ColorOption("§f", "Blanc", "White", Items.DYE.white()),
		new ColorOption("§7", "Gris clair", "Light Gray", Items.DYE.lightGray()),
		new ColorOption("§8", "Gris foncé", "Dark Gray", Items.DYE.gray()),
		new ColorOption("§c", "Rouge clair", "Light Red", Items.DYE.red()),
		new ColorOption("§4", "Rouge sang", "Dark Red", Items.REDSTONE),
		new ColorOption("§6", "Or", "Gold", Items.DYE.orange()),
		new ColorOption("§e", "Jaune", "Yellow", Items.DYE.yellow()),
		new ColorOption("§a", "Vert clair", "Lime", Items.DYE.lime()),
		new ColorOption("§2", "Vert foncé", "Dark Green", Items.DYE.green()),
		new ColorOption("§b", "Cyan / Aqua", "Aqua", Items.DYE.lightBlue()),
		new ColorOption("§3", "Turquoise", "Dark Aqua", Items.DYE.cyan()),
		new ColorOption("§9", "Bleu", "Blue", Items.DYE.blue()),
		new ColorOption("§d", "Rose", "Light Purple", Items.DYE.pink()),
		new ColorOption("§5", "Pourpre", "Dark Purple", Items.DYE.purple())
	);

	private final ModContext ctx;

	public FactionMenuGui(ModContext ctx) {
		this.ctx = ctx;
	}

	private static ChestMenu createInteractiveMenu(
		int syncId,
		Inventory inv,
		SimpleContainer container,
		int rows,
		BiConsumer<Integer, Integer> onSlotClick
	) {
		MenuType<?> type = (rows == 3) ? MenuType.GENERIC_9x3 : MenuType.GENERIC_9x6;
		int slotCount = rows * 9;
		return new ChestMenu(type, syncId, inv, container, rows) {
			@Override
			public void clicked(int slotId, int button, ContainerInput input, Player clicker) {
				if (slotId >= 0 && slotId < slotCount) {
					onSlotClick.accept(slotId, button);
				}
			}

			@Override
			public ItemStack quickMoveStack(Player clicker, int index) {
				return ItemStack.EMPTY;
			}
		};
	}

	public void openMainMenu(ServerPlayer viewer) {
		if (ctx.duels().isInDuel(viewer.getUUID())) {
			I18n.sendActionBar(viewer,
				"§c✖ Menus désactivés pendant un duel !",
				"§c✖ Menus are disabled during a duel!");
			return;
		}
		Faction faction = ctx.factions().getPlayerFaction(viewer.getUUID());
		if (faction == null) {
			openNoFactionMenu(viewer);
			return;
		}
		Lang lang = I18n.langOf(viewer);
		boolean en = (lang == Lang.EN);
		MinecraftServer server = viewer.level().getServer();
		FactionRole viewerRole = faction.getRole(viewer.getUUID());
		boolean isLeader = (viewerRole == FactionRole.LEADER);
		boolean isOfficerOrLeader = (viewerRole != null && viewerRole.isAtLeast(FactionRole.OFFICER));

		SimpleContainer container = new SimpleContainer(54);
		ItemStack border = GuiItemHelper.createIcon(Items.STAINED_GLASS_PANE.gray(), "§8 ");
		for (int s = 0; s < 9; s++) container.setItem(s, border.copy());
		for (int s = 36; s < 54; s++) container.setItem(s, border.copy());

		int onlineCount = server != null ? ctx.factions().getOnlineMemberCount(faction, server) : 1;
		int totalMembers = faction.getMembers().size();
		int maxMembers = faction.getMaxMembersAllowed();
		int curPower = ctx.factions().getTotalFactionPower(faction);
		int maxPower = ctx.factions().getMaxFactionPower(faction);
		int claims = ctx.claims().countFactionClaims(faction.getId());
		int maxClaims = ClaimPricing.calculateMaxClaimsFromPower(curPower, ctx.config());
		int totalGlory = ctx.factions().getTotalFactionGlory(faction);

		// === HEADER: Color Selector (Slot 2), Faction Name & Rename (Slot 4), Upgrades (Slot 6) ===
		List<String> colorLore = new ArrayList<>();
		if (en) {
			colorLore.add("§7Current preview: " + faction.getColorCode() + "[" + faction.getName() + "]");
			colorLore.add("§7Status: " + (faction.isUnlockedColor() ? "§a✔ Unlocked" : "§c🔒 Locked (10,000 $)"));
			colorLore.add("");
			if (!faction.isUnlockedColor()) {
				colorLore.add("§e▶ Click to view the upgrade!");
			} else if (isLeader) {
				colorLore.add("§a▶ Click to pick a color!");
			} else {
				colorLore.add("§8Only the Leader can change the color.");
			}
		} else {
			colorLore.add("§7Aperçu actuel : " + faction.getColorCode() + "[" + faction.getName() + "]");
			colorLore.add("§7Statut : " + (faction.isUnlockedColor() ? "§a✔ Débloqué" : "§c🔒 Non débloqué (10 000 $)"));
			colorLore.add("");
			if (!faction.isUnlockedColor()) {
				colorLore.add("§e▶ Cliquez pour voir l'amélioration !");
			} else if (isLeader) {
				colorLore.add("§a▶ Cliquez pour choisir une couleur !");
			} else {
				colorLore.add("§8Seul le Chef peut changer la couleur.");
			}
		}
		container.setItem(2, GuiItemHelper.createIcon(
			Items.GLOW_INK_SAC,
			en ? "§d§l🎨 Faction Color" : "§d§l🎨 Couleur de la Faction",
			colorLore
		));

		List<String> headerLore = new ArrayList<>();
		if (en) {
			headerLore.add("§7Your role: " + (viewerRole != null ? viewerRole.getColoredName(lang) : "§7Member"));
			headerLore.add("§7Members: §a" + onlineCount + " online §7/ §f" + totalMembers + " §8(Max " + maxMembers + ")");
			headerLore.add("§7Faction Power: §b" + curPower + " / " + maxPower);
			headerLore.add("§7Claims: §e" + claims + " / " + maxClaims + " chunk(s)");
			headerLore.add("§7Treasury: §6" + ModUtil.formatMoney(faction.getBalance()));
			headerLore.add("§7Total Glory: §e" + totalGlory + " pts");
			headerLore.add("");
			if (isLeader) {
				headerLore.add("§a✎ Click here to RENAME the faction!");
			} else {
				headerLore.add("§8Only the Leader can rename the faction.");
			}
		} else {
			headerLore.add("§7Votre rang : " + (viewerRole != null ? viewerRole.getColoredName(lang) : "§7Membre"));
			headerLore.add("§7Effectif : §a" + onlineCount + " en ligne §7/ §f" + totalMembers + " §8(Max " + maxMembers + ")");
			headerLore.add("§7Power Faction : §b" + curPower + " / " + maxPower);
			headerLore.add("§7Claims : §e" + claims + " / " + maxClaims + " chunk(s)");
			headerLore.add("§7Trésorerie : §6" + ModUtil.formatMoney(faction.getBalance()));
			headerLore.add("§7Gloire totale : §e" + totalGlory + " pts");
			headerLore.add("");
			if (isLeader) {
				headerLore.add("§a✎ Cliquez ici pour RENOMMER la faction !");
			} else {
				headerLore.add("§8Seul le Chef peut renommer la faction.");
			}
		}
		container.setItem(4, GuiItemHelper.createIcon(
			Items.NAME_TAG,
			faction.getColorCode() + "§l⚑ " + faction.getName(),
			headerLore
		));

		container.setItem(6, GuiItemHelper.createIcon(
			Items.BEACON,
			en ? "§6§l⚡ Faction Upgrades" : "§6§l⚡ Améliorations de Faction",
			en ? List.of(
				"§7Unlock permanent perks",
				"§7payable from the treasury (§e/f money§7):",
				"§8• §fUp to 20 members & 108 bank slots",
				"§8• §f/sell bonus +6%, Anti Force-Unclaim +50%",
				"§8• §fSecond Home, Haste I & Speed I, 3 min Power",
				"",
				"§e▶ Click to open the upgrade tree!"
			) : List.of(
				"§7Débloquez des avantages permanents",
				"§7payables via la trésorerie (§e/f money§7) :",
				"§8• §fJusqu'à 20 membres & 108 slots de banque",
				"§8• §fBonus /sell +6 %, Anti Force-Unclaim +50 %",
				"§8• §fSecond Home, Haste I & Speed I, Power 3 min",
				"",
				"§e▶ Cliquez pour ouvrir l'arbre d'améliorations !"
			)
		));

		// === INTERACTIVE MEMBER LIST (Slots 9..35, sorted by Role descending, then Online first) ===
		List<Map.Entry<UUID, FactionRole>> sortedMembers = new ArrayList<>(faction.getMembers().entrySet());
		sortedMembers.sort(
			Comparator.<Map.Entry<UUID, FactionRole>>comparingInt(e -> e.getValue().getPowerLevel()).reversed()
				.thenComparing(e -> (server != null && server.getPlayerList().getPlayer(e.getKey()) != null) ? 0 : 1)
		);

		List<UUID> displayedMemberUuids = new ArrayList<>();
		int slotIdx = 9;
		for (var entry : sortedMembers) {
			if (slotIdx >= 36) break;
			UUID mUuid = entry.getKey();
			FactionRole role = entry.getValue();
			PlayerProfile mp = ctx.players().getByUuid(mUuid);
			String mName = mp != null ? mp.getName() : mUuid.toString().substring(0, 8);
			int mGlory = mp != null ? mp.getGlory() : ctx.config().startingGlory;
			int mPower = mp != null ? mp.getPower() : ctx.config().playerStartingPower;
			ServerPlayer onlinePlayer = (server != null) ? server.getPlayerList().getPlayer(mUuid) : null;
			boolean online = (onlinePlayer != null);

			List<String> mLore = new ArrayList<>();
			if (en) {
				mLore.add("§7Status: " + (online ? "§a● Online" : "§8○ Offline"));
				mLore.add("§7Role: " + role.getColoredName(lang));
				mLore.add("§7Personal Power: §b" + mPower + " / " + ctx.config().playerMaxPower);
				mLore.add("§7Glory: §e" + mGlory + " pts");
				if (isOfficerOrLeader && !mUuid.equals(viewer.getUUID()) && viewerRole.getPowerLevel() > role.getPowerLevel()) {
					mLore.add("");
					mLore.add("§e▶ Click to manage (Promote / Demote / Kick)");
				}
			} else {
				mLore.add("§7Statut : " + (online ? "§a● En ligne" : "§8○ Hors-ligne"));
				mLore.add("§7Rôle : " + role.getColoredName(lang));
				mLore.add("§7Power individuel : §b" + mPower + " / " + ctx.config().playerMaxPower);
				mLore.add("§7Gloire : §e" + mGlory + " pts");
				if (isOfficerOrLeader && !mUuid.equals(viewer.getUUID()) && viewerRole.getPowerLevel() > role.getPowerLevel()) {
					mLore.add("");
					mLore.add("§e▶ Cliquez pour gérer (Promouvoir / Rétrograder / Exclure)");
				}
			}
			container.setItem(slotIdx++, GuiItemHelper.createPlayerHead(
				onlinePlayer,
				mUuid,
				mName,
				(online ? "§a● " : "§7○ ") + role.getColoredName(lang) + " §f" + mName,
				mLore
			));
			displayedMemberUuids.add(mUuid);
		}

		// === BOTTOM QUICK ACTIONS BAR (Slots 45..53) ===
		int bankSlots = faction.getTotalBankSlots();
		List<String> bankLore = new ArrayList<>();
		if (en) {
			bankLore.add("§7Unlocked capacity: §e" + bankSlots + " slots");
			if (faction.getBankTier() >= 2) {
				bankLore.add("§a▶ Left-Click: §fOpen Tab 1 (Slots 1-54)");
				bankLore.add("§b▶ Right-Click: §fOpen Tab 2 (Slots 55-108)");
			} else {
				bankLore.add("§e▶ Click to open the shared chest!");
			}
		} else {
			bankLore.add("§7Capacité débloquée : §e" + bankSlots + " slots");
			if (faction.getBankTier() >= 2) {
				bankLore.add("§a▶ Clic Gauche : §fOuvrir l'Onglet 1 (Slots 1-54)");
				bankLore.add("§b▶ Clic Droit : §fOuvrir l'Onglet 2 (Slots 55-108)");
			} else {
				bankLore.add("§e▶ Cliquez pour ouvrir le coffre partagé !");
			}
		}
		container.setItem(45, GuiItemHelper.createIcon(
			Items.ENDER_CHEST,
			en ? "§6§l📦 Faction Bank (/f bank)" : "§6§l📦 Coffre de Faction (/f bank)",
			bankLore
		));

		container.setItem(46, GuiItemHelper.createIcon(
			Items.GOLD_INGOT,
			en ? "§e§l💰 Treasury (/f money)" : "§e§l💰 Trésorerie (/f money)",
			en ? List.of(
				"§7Faction balance: §6§l" + ModUtil.formatMoney(faction.getBalance()),
				"§7Officer withdraw: " + (faction.isOfficerCanWithdraw() ? "§aAllowed" : "§cLeader only"),
				"",
				"§e▶ Click to deposit or withdraw funds!"
			) : List.of(
				"§7Solde de la faction : §6§l" + ModUtil.formatMoney(faction.getBalance()),
				"§7Retrait Officiers : " + (faction.isOfficerCanWithdraw() ? "§aAutorisé" : "§cChef uniquement"),
				"",
				"§e▶ Cliquez pour déposer ou retirer des fonds !"
			)
		));

		LocationData h1 = faction.getHome();
		List<String> h1Lore = new ArrayList<>();
		if (en) {
			h1Lore.add("§7Status: " + (h1 != null ? "§aSet (" + (int) h1.x() + ", " + (int) h1.y() + ", " + (int) h1.z() + ")" : "§cNot set"));
			h1Lore.add("§a▶ Left-Click: §fTeleport (/f home 1)");
			if (isOfficerOrLeader) {
				h1Lore.add("§e▶ Right-Click: §fSet at your location (/f sethome 1)");
			}
		} else {
			h1Lore.add("§7Statut : " + (h1 != null ? "§aDéfini (" + (int) h1.x() + ", " + (int) h1.y() + ", " + (int) h1.z() + ")" : "§cNon défini"));
			h1Lore.add("§a▶ Clic Gauche : §fSe téléporter (/f home 1)");
			if (isOfficerOrLeader) {
				h1Lore.add("§e▶ Clic Droit : §fDéfinir sur votre position (/f sethome 1)");
			}
		}
		container.setItem(48, GuiItemHelper.createIcon(
			Items.COMPASS,
			en ? "§b§l🏠 Faction HQ #1 (/f home 1)" : "§b§l🏠 QG de Faction #1 (/f home 1)",
			h1Lore
		));

		LocationData h2 = faction.getHome2();
		List<String> h2Lore = new ArrayList<>();
		if (!faction.isUnlockedHome2()) {
			h2Lore.add(en ? "§c🔒 Locked (30,000 $ Upgrade)" : "§c🔒 Verrouillé (Amélioration à 30 000 $)");
			h2Lore.add(en ? "§e▶ Click to view the upgrade!" : "§e▶ Cliquez pour voir l'amélioration !");
		} else if (en) {
			h2Lore.add("§7Status: " + (h2 != null ? "§aSet (" + (int) h2.x() + ", " + (int) h2.y() + ", " + (int) h2.z() + ")" : "§cNot set"));
			h2Lore.add("§a▶ Left-Click: §fTeleport (/f home 2)");
			if (isOfficerOrLeader) {
				h2Lore.add("§e▶ Right-Click: §fSet at your location (/f sethome 2)");
			}
		} else {
			h2Lore.add("§7Statut : " + (h2 != null ? "§aDéfini (" + (int) h2.x() + ", " + (int) h2.y() + ", " + (int) h2.z() + ")" : "§cNon défini"));
			h2Lore.add("§a▶ Clic Gauche : §fSe téléporter (/f home 2)");
			if (isOfficerOrLeader) {
				h2Lore.add("§e▶ Clic Droit : §fDéfinir sur votre position (/f sethome 2)");
			}
		}
		container.setItem(49, GuiItemHelper.createIcon(
			Items.RECOVERY_COMPASS,
			en ? "§d§l🏠 Faction HQ #2 (/f home 2)" : "§d§l🏠 QG de Faction #2 (/f home 2)",
			h2Lore
		));

		int alliesCount = ctx.factions().getFactionsWithRelation(faction, RelationType.ALLY).size();
		int enemiesCount = ctx.factions().getFactionsWithRelation(faction, RelationType.ENEMY).size();
		container.setItem(51, GuiItemHelper.createIcon(
			Items.MAP,
			en ? "§a§l🗺 Diplomacy & Territories" : "§a§l🗺 Diplomatie & Territoires",
			en ? List.of(
				"§7Allies: §d" + alliesCount + " §8| §7Enemies: §c" + enemiesCount,
				"§7Owned claims: §e" + claims + " / " + maxClaims,
				"",
				"§e▶ Click to manage claims & alliances!"
			) : List.of(
				"§7Alliés : §d" + alliesCount + " §8| §7Ennemis : §c" + enemiesCount,
				"§7Claims possédés : §e" + claims + " / " + maxClaims,
				"",
				"§e▶ Cliquez pour gérer vos claims & alliances !"
			)
		));

		boolean seeChunksOn = ctx.claims().isSeeChunksActive(viewer.getUUID());
		container.setItem(52, GuiItemHelper.createIcon(
			Items.SPYGLASS,
			en ? "§b§l👁 Chunk Borders (/f seechunks)" : "§b§l👁 Bordures de Chunks (/f seechunks)",
			en ? List.of(
				"§7Current state: " + (seeChunksOn ? "§a✔ ENABLED (30s)" : "§c✖ DISABLED"),
				"",
				"§e▶ Click to toggle particle borders!"
			) : List.of(
				"§7État actuel : " + (seeChunksOn ? "§a✔ ACTIVÉ (30s)" : "§c✖ DÉSACTIVÉ"),
				"",
				"§e▶ Cliquez pour basculer l'affichage des particules !"
			)
		));

		container.setItem(53, GuiItemHelper.createIcon(
			Items.NETHER_STAR,
			en ? "§6§l⚡ Upgrades Shop" : "§6§l⚡ Boutique d'Améliorations",
			en ? "§7Click to upgrade your faction!" : "§7Cliquez pour améliorer votre faction !"
		));

		viewer.openMenu(new SimpleMenuProvider(
			(syncId, inv, p) -> createInteractiveMenu(syncId, inv, container, 6, (slot, mouseBtn) -> {
				if (slot == 2) {
					if (!faction.isUnlockedColor()) {
						openUpgradesGui(viewer);
					} else if (isLeader) {
						openColorSelectorGui(viewer);
					} else {
						I18n.sendChat(viewer,
							"§c✖ Seul le Chef peut choisir la couleur de la faction.",
							"§c✖ Only the Leader can choose the faction color.");
					}
				} else if (slot == 4) {
					if (isLeader) {
						viewer.closeContainer();
						sendTextPrompt(viewer, PvpNetworking.PROMPT_RENAME_FACTION, faction.getName());
					} else {
						I18n.sendChat(viewer,
							"§c✖ Seul le Chef peut renommer la faction.",
							"§c✖ Only the Leader can rename the faction.");
					}
				} else if (slot == 6 || slot == 53) {
					openUpgradesGui(viewer);
				} else if (slot >= 9 && slot < 9 + displayedMemberUuids.size()) {
					UUID clickedMember = displayedMemberUuids.get(slot - 9);
					FactionRole targetRole = faction.getRole(clickedMember);
					if (isOfficerOrLeader && targetRole != null && !clickedMember.equals(viewer.getUUID())
						&& viewerRole.getPowerLevel() > targetRole.getPowerLevel()) {
						openMemberActionGui(viewer, clickedMember);
					}
				} else if (slot == 45) {
					if (mouseBtn == 1 && faction.getBankTier() >= 2) {
						ctx.factions().openFactionBank(viewer, 2);
					} else {
						ctx.factions().openFactionBank(viewer, 1);
					}
				} else if (slot == 46) {
					openTreasuryGui(viewer);
				} else if (slot == 48) {
					if (mouseBtn == 1 && isOfficerOrLeader) {
						ctx.factions().setFactionHome(viewer, 1);
						openMainMenu(viewer);
					} else if (server != null) {
						viewer.closeContainer();
						ctx.factions().teleportFactionHome(viewer, 1, server);
					}
				} else if (slot == 49) {
					if (!faction.isUnlockedHome2()) {
						openUpgradesGui(viewer);
					} else if (mouseBtn == 1 && isOfficerOrLeader) {
						ctx.factions().setFactionHome(viewer, 2);
						openMainMenu(viewer);
					} else if (server != null) {
						viewer.closeContainer();
						ctx.factions().teleportFactionHome(viewer, 2, server);
					}
				} else if (slot == 51) {
					openDiplomacyTerritoriesGui(viewer);
				} else if (slot == 52) {
					ctx.claims().toggleSeeChunks(viewer);
					openMainMenu(viewer);
				}
			}),
			Component.literal((en ? "§8My Faction: " : "§8Ma Faction : ") + faction.getName())
		));
	}

	private void openNoFactionMenu(ServerPlayer viewer) {
		boolean en = I18n.isEn(viewer);
		MinecraftServer server = viewer.level().getServer();
		SimpleContainer container = new SimpleContainer(27);
		ItemStack bg = GuiItemHelper.createIcon(Items.STAINED_GLASS_PANE.gray(), "§8 ");
		for (int i = 0; i < 27; i++) container.setItem(i, bg.copy());

		container.setItem(11, GuiItemHelper.createIcon(
			Items.NAME_TAG,
			en ? "§a§l✚ Create a Faction" : "§a§l✚ Fonder une Faction",
			en ? List.of(
				"§7You do not belong to any faction.",
				"§7Opens a prompt to enter the name",
				"§7of your new faction!",
				"",
				"§a▶ Click to create your faction!"
			) : List.of(
				"§7Vous n'appartenez à aucune faction.",
				"§7Ouvre une fenêtre pour saisir le nom",
				"§7de votre nouvelle faction !",
				"",
				"§a▶ Cliquez pour créer votre faction !"
			)
		));

		List<Faction> invites = ctx.factions().getPendingInvitesForPlayer(viewer.getUUID());
		if (!invites.isEmpty()) {
			Faction firstInvite = invites.getFirst();
			container.setItem(13, GuiItemHelper.createIcon(
				Items.PAPER,
				(en ? "§e§l✉ Invitation: " : "§e§l✉ Invitation : ") + firstInvite.getName(),
				en ? List.of(
					"§7Pending invitations: §e" + invites.size(),
					"§7Invited by faction: §6" + firstInvite.getName(),
					"",
					"§a▶ Click to join §e" + firstInvite.getName() + "§a!"
				) : List.of(
					"§7Invitations en attente : §e" + invites.size(),
					"§7Faction proposée : §6" + firstInvite.getName(),
					"",
					"§a▶ Cliquez pour rejoindre §e" + firstInvite.getName() + " §a!"
				)
			));
		} else {
			container.setItem(13, GuiItemHelper.createIcon(
				Items.BOOK,
				en ? "§7No pending invitations" : "§7Aucune invitation en attente",
				en
					? ("§8Ask a Leader/Officer to run /f invite " + viewer.getScoreboardName())
					: ("§8Demandez à un Chef/Officier de faire /f invite " + viewer.getScoreboardName())
			));
		}

		container.setItem(15, GuiItemHelper.createIcon(
			Items.BANNER.white(),
			en ? "§6§l⚑ Factions Directory" : "§6§l⚑ Annuaire des Factions",
			en ? List.of(
				"§7Browse all factions on the server,",
				"§7their members, Power and territories.",
				"",
				"§e▶ Click to open the directory!"
			) : List.of(
				"§7Consultez toutes les factions du serveur,",
				"§7leurs membres, Power et territoires.",
				"",
				"§e▶ Cliquez pour parcourir la liste !"
			)
		));

		viewer.openMenu(new SimpleMenuProvider(
			(syncId, inv, p) -> createInteractiveMenu(syncId, inv, container, 3, (slot, btn) -> {
				if (slot == 11) {
					viewer.closeContainer();
					sendTextPrompt(viewer, PvpNetworking.PROMPT_CREATE_FACTION, "");
				} else if (slot == 13 && !invites.isEmpty() && server != null) {
					ctx.factions().joinFaction(viewer, invites.getFirst().getName(), server);
					openMainMenu(viewer);
				} else if (slot == 15) {
					ctx.guis().openFactionsListGui(viewer, 0);
				}
			}),
			Component.literal(en ? "§8Faction Menu — No Faction" : "§8Menu Faction — Sans Faction")
		));
	}

	// === MEMBER MANAGEMENT SUBMENU (Promote / Demote / Kick / Transfer Leadership) ===
	public void openMemberActionGui(ServerPlayer actor, UUID targetUuid) {
		Lang lang = I18n.langOf(actor);
		boolean en = (lang == Lang.EN);
		MinecraftServer server = actor.level().getServer();
		Faction faction = ctx.factions().getPlayerFaction(actor.getUUID());
		if (faction == null || !faction.getMembers().containsKey(targetUuid)) {
			openMainMenu(actor);
			return;
		}
		FactionRole actorRole = faction.getRole(actor.getUUID());
		FactionRole targetRole = faction.getRole(targetUuid);
		PlayerProfile targetProf = ctx.players().getByUuid(targetUuid);
		String targetName = targetProf != null ? targetProf.getName() : targetUuid.toString().substring(0, 8);
		ServerPlayer onlineTarget = server != null ? server.getPlayerList().getPlayer(targetUuid) : null;

		SimpleContainer container = new SimpleContainer(27);
		ItemStack bg = GuiItemHelper.createIcon(Items.STAINED_GLASS_PANE.gray(), "§8 ");
		for (int i = 0; i < 27; i++) container.setItem(i, bg.copy());

		container.setItem(4, GuiItemHelper.createPlayerHead(
			onlineTarget,
			targetUuid,
			targetName,
			targetRole.getColoredName(lang) + " §f" + targetName,
			List.of(
				(en ? "§7Power: §b" : "§7Power : §b") + (targetProf != null ? targetProf.getPower() : 10) + " / " + ctx.config().playerMaxPower,
				(en ? "§7Glory: §e" : "§7Gloire : §e") + (targetProf != null ? targetProf.getGlory() : 1000) + " pts"
			)
		));

		container.setItem(10, GuiItemHelper.createIcon(
			Items.EMERALD,
			en ? "§a§l⬆ Promote" : "§a§l⬆ Promouvoir",
			List.of(
				(en ? "§7Current role: " : "§7Rang actuel : ") + targetRole.getColoredName(lang),
				(en ? "§e▶ Click to promote §f" : "§e▶ Cliquez pour promouvoir §f") + targetName
			)
		));

		container.setItem(12, GuiItemHelper.createIcon(
			Items.GOLD_NUGGET,
			en ? "§e§l⬇ Demote" : "§e§l⬇ Rétrograder",
			List.of(
				(en ? "§7Current role: " : "§7Rang actuel : ") + targetRole.getColoredName(lang),
				actorRole == FactionRole.LEADER
					? ((en ? "§e▶ Click to demote §f" : "§e▶ Cliquez pour rétrograder §f") + targetName)
					: (en ? "§c✖ Leader only" : "§c✖ Réservé au Chef")
			)
		));

		container.setItem(14, GuiItemHelper.createIcon(
			Items.BARRIER,
			en ? "§c§l✖ Kick from Faction" : "§c§l✖ Exclure de la Faction (Kick)",
			en ? List.of(
				"§7Immediately removes §f" + targetName + " §7from the faction.",
				"§c▶ Click to kick this member!"
			) : List.of(
				"§7Retire immédiatement §f" + targetName + " §7de la faction.",
				"§c▶ Cliquez pour exclure ce membre !"
			)
		));

		if (actorRole == FactionRole.LEADER && targetRole == FactionRole.OFFICER) {
			container.setItem(16, GuiItemHelper.createIcon(
				Items.GOLDEN_HELMET,
				en ? "§6§l👑 Transfer Leadership" : "§6§l👑 Léguer le rôle de Chef",
				en ? List.of(
					"§7Transfers command to §e" + targetName,
					"§7and demotes you to Officer.",
					"§6▶ Click to transfer leadership!"
				) : List.of(
					"§7Transfère le commandement à §e" + targetName,
					"§7et vous rétrograde au rang d'Officier.",
					"§6▶ Cliquez pour transférer le rôle de Chef !"
				)
			));
		}

		container.setItem(22, GuiItemHelper.createIcon(Items.ARROW, en ? "§e◀ Back to Faction Menu" : "§e◀ Retour au Menu Faction"));

		actor.openMenu(new SimpleMenuProvider(
			(syncId, inv, p) -> createInteractiveMenu(syncId, inv, container, 3, (slot, btn) -> {
				if (server == null) return;
				if (slot == 10) {
					ctx.factions().promoteMember(actor, targetName, server);
					openMemberActionGui(actor, targetUuid);
				} else if (slot == 12) {
					ctx.factions().demoteMember(actor, targetName, server);
					openMemberActionGui(actor, targetUuid);
				} else if (slot == 14) {
					ctx.factions().kickMember(actor, targetName, server);
					openMainMenu(actor);
				} else if (slot == 16 && actorRole == FactionRole.LEADER && targetRole == FactionRole.OFFICER) {
					ctx.factions().transferLeadership(actor, targetName, server);
					openMainMenu(actor);
				} else if (slot == 22) {
					openMainMenu(actor);
				}
			}),
			Component.literal((en ? "§8Manage: " : "§8Gérer : ") + targetName)
		));
	}

	// === TREASURY (/f money) QUICK DEPOSIT / WITHDRAW SUBMENU ===
	public void openTreasuryGui(ServerPlayer viewer) {
		boolean en = I18n.isEn(viewer);
		MinecraftServer server = viewer.level().getServer();
		Faction faction = ctx.factions().getPlayerFaction(viewer.getUUID());
		if (faction == null) {
			openMainMenu(viewer);
			return;
		}
		PlayerProfile profile = ctx.players().getOrCreate(viewer);
		FactionRole role = faction.getRole(viewer.getUUID());

		SimpleContainer container = new SimpleContainer(27);
		ItemStack bg = GuiItemHelper.createIcon(Items.STAINED_GLASS_PANE.gray(), "§8 ");
		for (int i = 0; i < 27; i++) container.setItem(i, bg.copy());

		container.setItem(4, GuiItemHelper.createIcon(
			Items.GOLD_BLOCK,
			(en ? "§6§lTreasury of " : "§6§lTrésorerie de ") + faction.getName(),
			en ? List.of(
				"§7Shared treasury: §6§l" + ModUtil.formatMoney(faction.getBalance()),
				"§7Your personal balance: §a" + ModUtil.formatMoney(profile.getBalance()),
				"§7Officer withdraw: " + (faction.isOfficerCanWithdraw() ? "§aAllowed" : "§cDisabled")
			) : List.of(
				"§7Caisse commune : §6§l" + ModUtil.formatMoney(faction.getBalance()),
				"§7Votre solde personnel : §a" + ModUtil.formatMoney(profile.getBalance()),
				"§7Retrait Officiers : " + (faction.isOfficerCanWithdraw() ? "§aAutorisé" : "§cDésactivé")
			)
		));

		double[] amounts = {1_000.0, 10_000.0, 50_000.0};
		for (int i = 0; i < amounts.length; i++) {
			double amt = amounts[i];
			container.setItem(9 + i, GuiItemHelper.createIcon(
				Items.EMERALD,
				(en ? "§a§l+ Deposit " : "§a§l+ Déposer ") + ModUtil.formatMoney(amt),
				en ? "§7Transfers from your balance into the faction." : "§7Débite votre solde personnel vers la faction."
			));
			container.setItem(15 + i, GuiItemHelper.createIcon(
				Items.REDSTONE,
				(en ? "§c§l- Withdraw " : "§c§l- Retirer ") + ModUtil.formatMoney(amt),
				en ? "§7Withdraws from the treasury to your balance." : "§7Retire de la trésorerie vers votre solde."
			));
		}

		container.setItem(12, GuiItemHelper.createIcon(
			Items.EMERALD_BLOCK,
			(en ? "§a§l+ Deposit All (" : "§a§l+ Tout Déposer (") + ModUtil.formatMoney(profile.getBalance()) + ")",
			en ? "§7Deposits all of your money into the faction." : "§7Verse l'intégralité de votre argent dans la faction."
		));

		if (role == FactionRole.LEADER) {
			container.setItem(20, GuiItemHelper.createIcon(
				Items.LEVER,
				en ? "§e§lOfficer Withdraw Permission" : "§e§lPermission Retrait Officiers",
				en ? List.of(
					"§7Current state: " + (faction.isOfficerCanWithdraw() ? "§a✔ Allowed" : "§c✖ Denied"),
					"§e▶ Click to toggle!"
				) : List.of(
					"§7État actuel : " + (faction.isOfficerCanWithdraw() ? "§a✔ Autorisé" : "§c✖ Interdit"),
					"§e▶ Cliquez pour basculer !"
				)
			));
		}

		container.setItem(22, GuiItemHelper.createIcon(Items.ARROW, en ? "§e◀ Back to Faction Menu" : "§e◀ Retour au Menu Faction"));

		viewer.openMenu(new SimpleMenuProvider(
			(syncId, inv, p) -> createInteractiveMenu(syncId, inv, container, 3, (slot, btn) -> {
				if (server == null) return;
				if (slot >= 9 && slot <= 11) {
					ctx.factions().depositMoney(viewer, amounts[slot - 9], server);
					openTreasuryGui(viewer);
				} else if (slot == 12) {
					double all = Math.floor(profile.getBalance() * 100.0) / 100.0;
					if (all > 0.0) {
						ctx.factions().depositMoney(viewer, all, server);
					}
					openTreasuryGui(viewer);
				} else if (slot >= 15 && slot <= 17) {
					ctx.factions().withdrawMoney(viewer, amounts[slot - 15], server);
					openTreasuryGui(viewer);
				} else if (slot == 20 && role == FactionRole.LEADER) {
					ctx.factions().setOfficerWithdrawPermission(viewer, !faction.isOfficerCanWithdraw());
					openTreasuryGui(viewer);
				} else if (slot == 22) {
					openMainMenu(viewer);
				}
			}),
			Component.literal((en ? "§8Treasury: " : "§8Trésorerie : ") + faction.getName())
		));
	}

	// === DIPLOMACY & TERRITORIES SUBMENU ===
	public void openDiplomacyTerritoriesGui(ServerPlayer viewer) {
		boolean en = I18n.isEn(viewer);
		Faction faction = ctx.factions().getPlayerFaction(viewer.getUUID());
		if (faction == null) {
			openMainMenu(viewer);
			return;
		}
		SimpleContainer container = new SimpleContainer(27);
		ItemStack bg = GuiItemHelper.createIcon(Items.STAINED_GLASS_PANE.gray(), "§8 ");
		for (int i = 0; i < 27; i++) container.setItem(i, bg.copy());

		List<Faction> allies = ctx.factions().getFactionsWithRelation(faction, RelationType.ALLY);
		List<Faction> enemies = ctx.factions().getFactionsWithRelation(faction, RelationType.ENEMY);
		int curPower = ctx.factions().getTotalFactionPower(faction);
		int claims = ctx.claims().countFactionClaims(faction.getId());
		int maxClaims = ClaimPricing.calculateMaxClaimsFromPower(curPower, ctx.config());
		double nextPrice = ClaimPricing.calculateNextClaimPrice(claims, ctx.config());

		List<String> allyLore = new ArrayList<>();
		if (allies.isEmpty()) {
			allyLore.add(en ? "§8No allied factions." : "§8Aucune faction alliée.");
		} else {
			for (Faction a : allies) allyLore.add("§d• " + a.getName());
		}
		allyLore.add("");
		allyLore.add((en ? "§7Command: §d/f ally <faction>" : "§7Commande : §d/f ally <faction>"));
		container.setItem(10, GuiItemHelper.createIcon(Items.DYE.pink(),
			(en ? "§d§l🤝 Allied Factions (" : "§d§l🤝 Factions Alliées (") + allies.size() + ")", allyLore));

		List<String> enemyLore = new ArrayList<>();
		if (enemies.isEmpty()) {
			enemyLore.add(en ? "§8No enemy factions." : "§8Aucune faction ennemie.");
		} else {
			for (Faction e : enemies) enemyLore.add("§c• " + e.getName());
		}
		enemyLore.add("");
		enemyLore.add((en ? "§7Command: §c/f enemy <faction>" : "§7Commande : §c/f enemy <faction>"));
		container.setItem(11, GuiItemHelper.createIcon(Items.IRON_SWORD,
			(en ? "§c§l⚔ Enemy Factions (" : "§c§l⚔ Factions Ennemies (") + enemies.size() + ")", enemyLore));

		container.setItem(13, GuiItemHelper.createIcon(
			Items.GRASS_BLOCK,
			en ? "§a§l⚑ Claim This Chunk (/f claim)" : "§a§l⚑ Revendiquer ce Chunk (/f claim)",
			en ? List.of(
				"§7Current claims: §e" + claims + " / " + maxClaims,
				"§7Next claim cost: §6" + ModUtil.formatMoney(nextPrice),
				"",
				"§a▶ Click to claim the chunk beneath you!"
			) : List.of(
				"§7Claims actuels : §e" + claims + " / " + maxClaims,
				"§7Coût du prochain claim : §6" + ModUtil.formatMoney(nextPrice),
				"",
				"§a▶ Cliquez pour revendiquer le chunk sous vos pieds !"
			)
		));

		container.setItem(14, GuiItemHelper.createIcon(
			Items.BARRIER,
			en ? "§e§l✖ Unclaim This Chunk (/f unclaim)" : "§e§l✖ Libérer ce Chunk (/f unclaim)",
			en ? List.of(
				"§7Refund: §6" + ModUtil.formatMoney(ClaimPricing.calculateUnclaimRefund(ctx.config())),
				"",
				"§e▶ Click to unclaim the current chunk!"
			) : List.of(
				"§7Remboursement : §6" + ModUtil.formatMoney(ClaimPricing.calculateUnclaimRefund(ctx.config())),
				"",
				"§e▶ Cliquez pour libérer le chunk actuel !"
			)
		));

		boolean seeChunks = ctx.claims().isSeeChunksActive(viewer.getUUID());
		container.setItem(16, GuiItemHelper.createIcon(
			Items.SPYGLASS,
			en ? "§b§l👁 Borders /f seechunks" : "§b§l👁 Bordures /f seechunks",
			en ? List.of(
				"§7Status: " + (seeChunks ? "§a✔ Enabled" : "§c✖ Disabled"),
				"§7Left-Click: §fToggle /f seechunks",
				"§7Right-Click: §fShow ASCII map (/f map)"
			) : List.of(
				"§7Statut : " + (seeChunks ? "§a✔ Activé" : "§c✖ Désactivé"),
				"§7Clic Gauche : §fBasculer /f seechunks",
				"§7Clic Droit : §fAfficher la carte ASCII (/f map)"
			)
		));

		container.setItem(22, GuiItemHelper.createIcon(Items.ARROW, en ? "§e◀ Back to Faction Menu" : "§e◀ Retour au Menu Faction"));
		container.setItem(26, GuiItemHelper.createIcon(Items.BANNER.white(),
			en ? "§6§lAll Server Factions" : "§6§lListe de toutes les Factions",
			en ? "§e▶ Click to open the directory" : "§e▶ Cliquez pour ouvrir l'annuaire"));

		viewer.openMenu(new SimpleMenuProvider(
			(syncId, inv, p) -> createInteractiveMenu(syncId, inv, container, 3, (slot, btn) -> {
				if (slot == 13) {
					ctx.claims().claimCurrentChunk(viewer);
					openDiplomacyTerritoriesGui(viewer);
				} else if (slot == 14) {
					ctx.claims().unclaimCurrentChunk(viewer);
					openDiplomacyTerritoriesGui(viewer);
				} else if (slot == 16) {
					if (btn == 1) {
						viewer.closeContainer();
						ctx.claims().sendAsciiMap(viewer);
					} else {
						ctx.claims().toggleSeeChunks(viewer);
						openDiplomacyTerritoriesGui(viewer);
					}
				} else if (slot == 22) {
					openMainMenu(viewer);
				} else if (slot == 26) {
					ctx.guis().openFactionsListGui(viewer, 0);
				}
			}),
			Component.literal(en ? "§8Diplomacy & Territories" : "§8Diplomatie & Territoires")
		));
	}

	// === CUSTOM FACTION COLOR PALETTE SELECTOR (Leader only) ===
	public void openColorSelectorGui(ServerPlayer leader) {
		Lang lang = I18n.langOf(leader);
		boolean en = (lang == Lang.EN);
		MinecraftServer server = leader.level().getServer();
		Faction faction = ctx.factions().getPlayerFaction(leader.getUUID());
		if (faction == null || faction.getRole(leader.getUUID()) != FactionRole.LEADER || !faction.isUnlockedColor()) {
			openMainMenu(leader);
			return;
		}
		SimpleContainer container = new SimpleContainer(27);
		ItemStack bg = GuiItemHelper.createIcon(Items.STAINED_GLASS_PANE.gray(), "§8 ");
		for (int i = 0; i < 27; i++) container.setItem(i, bg.copy());

		int[] slots = {1, 2, 3, 4, 5, 6, 7, 10, 11, 12, 13, 14, 15, 16};
		for (int i = 0; i < COLOR_PALETTE.size() && i < slots.length; i++) {
			ColorOption opt = COLOR_PALETTE.get(i);
			boolean selected = opt.code().equalsIgnoreCase(faction.getColorCode());
			container.setItem(slots[i], GuiItemHelper.createIcon(
				opt.icon(),
				opt.code() + "§l" + opt.label(lang) + (selected ? (en ? " §a(Current)" : " §a(Actuelle)") : ""),
				en ? List.of(
					"§7Chat preview: " + opt.code() + "[" + faction.getName() + "] §r§b[Soldier] §f" + leader.getScoreboardName(),
					"§7Scoreboard preview: §7Faction: " + opt.code() + faction.getName(),
					"",
					(selected ? "§a✔ Currently active color" : "§e▶ Click to apply this color!")
				) : List.of(
					"§7Aperçu Chat : " + opt.code() + "[" + faction.getName() + "] §r§b[Soldat] §f" + leader.getScoreboardName(),
					"§7Aperçu Scoreboard : §7Faction : " + opt.code() + faction.getName(),
					"",
					(selected ? "§a✔ Couleur actuellement active" : "§e▶ Cliquez pour appliquer cette couleur !")
				)
			));
		}

		container.setItem(22, GuiItemHelper.createIcon(Items.ARROW, en ? "§e◀ Back to Faction Menu" : "§e◀ Retour au Menu Faction"));

		leader.openMenu(new SimpleMenuProvider(
			(syncId, inv, p) -> createInteractiveMenu(syncId, inv, container, 3, (slot, btn) -> {
				if (slot == 22) {
					openMainMenu(leader);
					return;
				}
				for (int i = 0; i < COLOR_PALETTE.size() && i < slots.length; i++) {
					if (slots[i] == slot && server != null) {
						ctx.factions().setFactionColor(leader, COLOR_PALETTE.get(i).code(), server);
						openColorSelectorGui(leader);
						return;
					}
				}
			}),
			Component.literal((en ? "§8Faction Color: " : "§8Couleur de Faction : ") + faction.getName())
		));
	}

	// === 8 PAID FACTION UPGRADES SHOP (Payable via /f money treasury by Leader & Officers) ===
	public void openUpgradesGui(ServerPlayer viewer) {
		Lang lang = I18n.langOf(viewer);
		boolean en = (lang == Lang.EN);
		MinecraftServer server = viewer.level().getServer();
		Faction faction = ctx.factions().getPlayerFaction(viewer.getUUID());
		if (faction == null) {
			openMainMenu(viewer);
			return;
		}
		FactionRole role = faction.getRole(viewer.getUUID());
		boolean canBuy = (role != null && role.isAtLeast(FactionRole.OFFICER));

		SimpleContainer container = new SimpleContainer(36);
		ItemStack bg = GuiItemHelper.createIcon(Items.STAINED_GLASS_PANE.gray(), "§8 ");
		for (int i = 0; i < 36; i++) container.setItem(i, bg.copy());

		container.setItem(4, GuiItemHelper.createIcon(
			Items.GOLD_BLOCK,
			(en ? "§6§l⚡ Upgrades of " : "§6§l⚡ Améliorations de ") + faction.getName(),
			en ? List.of(
				"§7Available treasury (§e/f money§7): §6§l" + ModUtil.formatMoney(faction.getBalance()),
				"§7Purchase rights: " + (canBuy ? "§a✔ Leader / Officer allowed" : "§c✖ Leader & Officers only"),
				"",
				"§7Deposit money into the treasury via §e/f money deposit"
			) : List.of(
				"§7Trésorerie disponible (§e/f money§7) : §6§l" + ModUtil.formatMoney(faction.getBalance()),
				"§7Droits d'achat : " + (canBuy ? "§a✔ Chef / Officier autorisé" : "§c✖ Réservé au Chef et aux Officiers"),
				"",
				"§7Déposez de l'argent dans la caisse via §e/f money deposit"
			)
		));

		Item[] icons = {
			Items.PLAYER_HEAD,       // 1. Max Members (6 -> 10 -> 15 -> 20)
			Items.GLOW_INK_SAC,      // 2. Custom Faction Color
			Items.ENDER_CHEST,       // 3. Bank Extension (27 -> 54 -> 108)
			Items.EMERALD,           // 4. Collective /sell (+2% -> +4% -> +6%)
			Items.SHIELD,            // 5. Anti Force-Unclaim (+25% -> +50%)
			Items.EXPERIENCE_BOTTLE, // 6. Accelerated Power Regen (5m -> 4m -> 3m)
			Items.RECOVERY_COMPASS,  // 7. Second Faction Home (/f home 2)
			Items.BEACON             // 8. Passive Territory Buffs (Haste I -> Speed I)
		};
		int[] upgradeSlots = {10, 11, 12, 13, 14, 15, 16, 22};
		FactionUpgrade[] upgrades = FactionUpgrade.values();

		for (int i = 0; i < upgrades.length; i++) {
			FactionUpgrade up = upgrades[i];
			int curTier = up.getCurrentTier(faction);
			int maxTier = up.getMaxTier();
			boolean maxed = up.isMaxed(faction);
			double nextCost = up.getNextTierPrice(faction);

			List<String> lore = new ArrayList<>();
			lore.add((en ? "§7Current tier: §b" : "§7Palier actuel : §b") + curTier + " / " + maxTier);
			lore.add((en ? "§7Active effect: §f" : "§7Effet actif : §f") + up.getCurrentDescription(faction, lang));
			lore.add("");
			String[] allDescs = up.getTierDescriptions(lang);
			double[] allPrices = up.getTierPrices();
			for (int t = 1; t <= maxTier; t++) {
				String prefix = (curTier >= t) ? "§a✔ " : (curTier + 1 == t ? "§e▶ " : "§8🔒 ");
				lore.add(prefix + (en ? "Lvl " : "Niv. ") + t + " (" + ModUtil.formatMoney(allPrices[t - 1]) + ")" + (en ? ": §7" : " : §7") + allDescs[t]);
			}
			lore.add("");
			if (maxed) {
				lore.add(en ? "§6§l✦ MAXIMUM TIER UNLOCKED!" : "§6§l✦ NIVEAU MAXIMUM DÉBLOQUÉ !");
			} else if (!canBuy) {
				lore.add(en ? "§c✖ Only the Leader and Officers can purchase." : "§c✖ Seuls le Chef et les Officiers peuvent acheter.");
			} else if (faction.getBalance() + 1e-6 >= nextCost) {
				lore.add((en ? "§a§l▶ CLICK TO UNLOCK (" : "§a§l▶ CLIQUEZ POUR DÉBLOQUER (") + ModUtil.formatMoney(nextCost) + ")!");
			} else {
				lore.add((en ? "§c✖ Insufficient treasury (Required: §6" : "§c✖ Trésorerie insuffisante (Requis : §6") + ModUtil.formatMoney(nextCost) + "§c)");
			}

			container.setItem(upgradeSlots[i], GuiItemHelper.createIcon(
				icons[i],
				(maxed ? "§6§l✦ " : "§e§l⚡ ") + up.getTitle(lang),
				lore
			));
		}

		container.setItem(31, GuiItemHelper.createIcon(Items.ARROW, en ? "§e◀ Back to Faction Menu" : "§e◀ Retour au Menu Faction"));

		MenuType<?> fourRows = MenuType.GENERIC_9x4;
		viewer.openMenu(new SimpleMenuProvider(
			(syncId, inv, p) -> new ChestMenu(fourRows, syncId, inv, container, 4) {
				@Override
				public void clicked(int slotId, int button, ContainerInput input, Player clicker) {
					if (slotId == 31) {
						openMainMenu(viewer);
						return;
					}
					if (server != null) {
						for (int i = 0; i < upgradeSlots.length; i++) {
							if (upgradeSlots[i] == slotId) {
								if (ctx.factions().purchaseUpgrade(viewer, upgrades[i], server)) {
									openUpgradesGui(viewer);
								}
								return;
							}
						}
					}
				}

				@Override
				public ItemStack quickMoveStack(Player clicker, int index) {
					return ItemStack.EMPTY;
				}
			},
			Component.literal(en ? "§8Faction Upgrades" : "§8Améliorations de Faction")
		));
	}

	private static void sendTextPrompt(ServerPlayer player, int promptType, String initialValue) {
		if (ServerPlayNetworking.canSend(player, PvpNetworking.OpenTextPromptPayload.TYPE)) {
			ServerPlayNetworking.send(player, new PvpNetworking.OpenTextPromptPayload(promptType, initialValue != null ? initialValue : ""));
		} else {
			if (promptType == PvpNetworking.PROMPT_RENAME_FACTION) {
				I18n.sendChat(player,
					"§eUtilisez §6/f rename <nouveau_nom> §epour renommer votre faction.",
					"§eUse §6/f rename <new_name> §eto rename your faction.");
			} else {
				I18n.sendChat(player,
					"§eUtilisez §6/f create <nom> §epour créer votre faction.",
					"§eUse §6/f create <name> §eto create your faction.");
			}
		}
	}
}
