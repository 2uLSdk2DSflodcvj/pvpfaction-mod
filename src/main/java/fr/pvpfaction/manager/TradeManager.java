package fr.pvpfaction.manager;

import fr.pvpfaction.ModContext;
import fr.pvpfaction.gui.GuiItemHelper;
import fr.pvpfaction.i18n.I18n;
import fr.pvpfaction.i18n.Lang;
import fr.pvpfaction.model.PlayerProfile;
import fr.pvpfaction.util.ModUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class TradeManager {
	public record TradeInvite(UUID senderUuid, String senderName, UUID targetUuid, long expiresAtMs) {
	}

	private static final int[] LEFT_ITEM_SLOTS = {
		0, 1, 2, 3,
		9, 10, 11, 12,
		18, 19, 20, 21
	};
	private static final int[] RIGHT_ITEM_SLOTS = {
		5, 6, 7, 8,
		14, 15, 16, 17,
		23, 24, 25, 26
	};

	private final ModContext ctx;
	private final Map<UUID, TradeInvite> incomingInvites = new ConcurrentHashMap<>();
	private final Map<UUID, TradeSession> activeTrades = new ConcurrentHashMap<>();

	public TradeManager(ModContext ctx) {
		this.ctx = ctx;
	}

	public boolean isInTrade(UUID playerUuid) {
		return activeTrades.containsKey(playerUuid);
	}

	public void requestTrade(ServerPlayer sender, ServerPlayer target, MinecraftServer server) {
		if (sender.getUUID().equals(target.getUUID())) {
			I18n.sendChat(sender,
				"§c✖ Vous ne pouvez pas échanger avec vous-même.",
				"§c✖ You cannot trade with yourself.");
			return;
		}
		if (ctx.combat().isInCombat(sender.getUUID()) || ctx.combat().isInCombat(target.getUUID())
			|| ctx.duels().isInDuel(sender.getUUID()) || ctx.duels().isInDuel(target.getUUID())) {
			I18n.sendChat(sender,
				"§c✖ Impossible d'échanger en combat ou en duel !",
				"§c✖ Cannot trade while in combat or in a duel!");
			return;
		}
		if (isInTrade(sender.getUUID()) || isInTrade(target.getUUID())) {
			I18n.sendChat(sender,
				"§c✖ L'un des joueurs est déjà en plein échange.",
				"§c✖ One of the players is already in an active trade.");
			return;
		}

		// If target already invited sender, immediately open the trade!
		TradeInvite reverse = incomingInvites.get(sender.getUUID());
		if (reverse != null && reverse.senderUuid().equals(target.getUUID()) && System.currentTimeMillis() < reverse.expiresAtMs()) {
			incomingInvites.remove(sender.getUUID());
			startTradeSession(target, sender);
			return;
		}

		long expires = System.currentTimeMillis() + (ctx.config().tradeRequestExpireSeconds * 1000L);
		incomingInvites.put(target.getUUID(), new TradeInvite(sender.getUUID(), sender.getScoreboardName(), target.getUUID(), expires));

		I18n.sendChat(sender,
			"§a✔ Demande d'échange envoyée à §e" + target.getScoreboardName() + "§a.",
			"§a✔ Trade request sent to §e" + target.getScoreboardName() + "§a.");
		I18n.sendChat(target,
			"§6§l[Échange] §e" + sender.getScoreboardName() + " §fvous propose un échange sécurisé (Objets contre Argent) ! Tapez §a/trade " + sender.getScoreboardName() + " §fou §a/trade accept " + sender.getScoreboardName() + "§f.",
			"§6§l[Trade] §e" + sender.getScoreboardName() + " §foffers a secure trade (Items for Money)! Type §a/trade " + sender.getScoreboardName() + " §for §a/trade accept " + sender.getScoreboardName() + "§f.");
	}

	public void acceptTrade(ServerPlayer target, String senderName, MinecraftServer server) {
		TradeInvite inv = incomingInvites.remove(target.getUUID());
		if (inv == null || System.currentTimeMillis() >= inv.expiresAtMs() || (senderName != null && !inv.senderName().equalsIgnoreCase(senderName))) {
			I18n.sendChat(target,
				"§c✖ Aucune demande d'échange en attente.",
				"§c✖ No pending trade request.");
			return;
		}
		ServerPlayer sender = server.getPlayerList().getPlayer(inv.senderUuid());
		if (sender == null) {
			I18n.sendChat(target,
				"§c✖ Ce joueur s'est déconnecté.",
				"§c✖ That player disconnected.");
			return;
		}
		if (ctx.combat().isInCombat(sender.getUUID()) || ctx.combat().isInCombat(target.getUUID())
			|| ctx.duels().isInDuel(sender.getUUID()) || ctx.duels().isInDuel(target.getUUID())) {
			I18n.sendChat(target,
				"§c✖ Échange impossible : l'un des joueurs est en combat ou en duel.",
				"§c✖ Cannot trade: one of the players is in combat or in a duel.");
			return;
		}
		startTradeSession(sender, target);
	}

	public void denyTrade(ServerPlayer target, MinecraftServer server) {
		TradeInvite inv = incomingInvites.remove(target.getUUID());
		if (inv == null) {
			I18n.sendChat(target,
				"§c✖ Aucune demande d'échange en attente.",
				"§c✖ No pending trade request.");
			return;
		}
		I18n.sendChat(target,
			"§e✖ Échange refusé.",
			"§e✖ Trade declined.");
		ServerPlayer sender = server.getPlayerList().getPlayer(inv.senderUuid());
		if (sender != null) {
			I18n.sendChat(sender,
				"§c✖ §e" + target.getScoreboardName() + " §ca refusé votre demande d'échange.",
				"§c✖ §e" + target.getScoreboardName() + " §cdeclined your trade request.");
		}
	}

	private void startTradeSession(ServerPlayer playerA, ServerPlayer playerB) {
		TradeSession session = new TradeSession(playerA, playerB);
		activeTrades.put(playerA.getUUID(), session);
		activeTrades.put(playerB.getUUID(), session);
		session.openForBoth();
	}

	private static boolean isSlotIn(int slot, int[] arr) {
		for (int s : arr) {
			if (s == slot) return true;
		}
		return false;
	}

	public class TradeSession {
		private final ServerPlayer playerA;
		private final ServerPlayer playerB;
		private final SimpleContainer board = new SimpleContainer(54);
		private double moneyA = 0.0;
		private double moneyB = 0.0;
		private boolean readyA = false;
		private boolean readyB = false;
		private boolean closedOrCompleted = false;

		public TradeSession(ServerPlayer playerA, ServerPlayer playerB) {
			this.playerA = playerA;
			this.playerB = playerB;
			renderControls();
		}

		private boolean hasAnyItemsOnLeft() {
			for (int s : LEFT_ITEM_SLOTS) {
				if (!board.getItem(s).isEmpty()) return true;
			}
			return false;
		}

		private boolean hasAnyItemsOnRight() {
			for (int s : RIGHT_ITEM_SLOTS) {
				if (!board.getItem(s).isEmpty()) return true;
			}
			return false;
		}

		private void resetReadyStates() {
			this.readyA = false;
			this.readyB = false;
		}

		private void renderControls() {
			Lang langA = I18n.langOf(playerA);
			Lang langB = I18n.langOf(playerB);
			boolean enA = langA == Lang.EN;
			boolean enB = langB == Lang.EN;

			ItemStack sep = GuiItemHelper.createIcon(Items.STAINED_GLASS_PANE.black(), "§8|");
			for (int row = 0; row < 6; row++) {
				board.setItem(row * 9 + 4, sep.copy());
			}
			ItemStack bg = GuiItemHelper.createIcon(Items.STAINED_GLASS_PANE.gray(), "§8 ");
			for (int s = 27; s < 54; s++) {
				if (s % 9 != 4) {
					board.setItem(s, bg.copy());
				}
			}

			// Player A money controls (slots 27, 28, 29, 30 and display at 36)
			board.setItem(27, GuiItemHelper.createIcon(Items.GOLD_NUGGET, "§a+100 $",
				enA ? "§7Click to add 100 $" : "§7Cliquez pour ajouter 100 $",
				enA ? "§7Right-click: -100 $" : "§7Clic droit : -100 $"));
			board.setItem(28, GuiItemHelper.createIcon(Items.GOLD_INGOT, "§a+1 000 $",
				enA ? "§7Click to add 1,000 $" : "§7Cliquez pour ajouter 1 000 $",
				enA ? "§7Right-click: -1,000 $" : "§7Clic droit : -1 000 $"));
			board.setItem(29, GuiItemHelper.createIcon(Items.GOLD_BLOCK, "§a+10 000 $",
				enA ? "§7Click to add 10,000 $" : "§7Cliquez pour ajouter 10 000 $",
				enA ? "§7Right-click: -10,000 $" : "§7Clic droit : -10 000 $"));
			board.setItem(30, GuiItemHelper.createIcon(Items.REDSTONE,
				enA ? "§cReset $ Offer" : "§cRéinitialiser l'offre $",
				enA ? "§7Resets your money offer to 0 $" : "§7Remet votre offre d'argent à 0 $"));

			board.setItem(36, GuiItemHelper.createIcon(
				Items.SUNFLOWER,
				(enA ? "§6Offer by " : "§6Offre de ") + playerA.getScoreboardName() + (enA ? ": §e" : " : §e") + ModUtil.formatMoney(moneyA),
				enA ? "§7Rule: Items on one side ↔ Money on the other only." : "§7Règle : Objets d'un côté ↔ Argent de l'autre uniquement."
			));
			board.setItem(45, GuiItemHelper.createIcon(
				readyA ? Items.DYED_TERRACOTTA.lime() : Items.DYED_TERRACOTTA.yellow(),
				readyA
					? (enA ? "§a§l✔ " + playerA.getScoreboardName() + ": READY" : "§a§l✔ " + playerA.getScoreboardName() + " : PRÊT")
					: (enA ? "§e⏳ " + playerA.getScoreboardName() + ": Waiting" : "§e⏳ " + playerA.getScoreboardName() + " : En attente"),
				enA ? "§7Click to confirm / unconfirm." : "§7Cliquez pour valider / annuler votre validation."
			));

			// Player B money controls (slots 32, 33, 34, 35 and display at 44)
			board.setItem(32, GuiItemHelper.createIcon(Items.GOLD_NUGGET, "§a+100 $",
				enB ? "§7Click to add 100 $" : "§7Cliquez pour ajouter 100 $",
				enB ? "§7Right-click: -100 $" : "§7Clic droit : -100 $"));
			board.setItem(33, GuiItemHelper.createIcon(Items.GOLD_INGOT, "§a+1 000 $",
				enB ? "§7Click to add 1,000 $" : "§7Cliquez pour ajouter 1 000 $",
				enB ? "§7Right-click: -1,000 $" : "§7Clic droit : -1 000 $"));
			board.setItem(34, GuiItemHelper.createIcon(Items.GOLD_BLOCK, "§a+10 000 $",
				enB ? "§7Click to add 10,000 $" : "§7Cliquez pour ajouter 10 000 $",
				enB ? "§7Right-click: -10,000 $" : "§7Clic droit : -10 000 $"));
			board.setItem(35, GuiItemHelper.createIcon(Items.REDSTONE,
				enB ? "§cReset $ Offer" : "§cRéinitialiser l'offre $",
				enB ? "§7Resets your money offer to 0 $" : "§7Remet votre offre d'argent à 0 $"));

			board.setItem(44, GuiItemHelper.createIcon(
				Items.SUNFLOWER,
				(enB ? "§6Offer by " : "§6Offre de ") + playerB.getScoreboardName() + (enB ? ": §e" : " : §e") + ModUtil.formatMoney(moneyB),
				enB ? "§7Rule: Items on one side ↔ Money on the other only." : "§7Règle : Objets d'un côté ↔ Argent de l'autre uniquement."
			));
			board.setItem(53, GuiItemHelper.createIcon(
				readyB ? Items.DYED_TERRACOTTA.lime() : Items.DYED_TERRACOTTA.yellow(),
				readyB
					? (enB ? "§a§l✔ " + playerB.getScoreboardName() + ": READY" : "§a§l✔ " + playerB.getScoreboardName() + " : PRÊT")
					: (enB ? "§e⏳ " + playerB.getScoreboardName() + ": Waiting" : "§e⏳ " + playerB.getScoreboardName() + " : En attente"),
				enB ? "§7Click to confirm / unconfirm." : "§7Cliquez pour confirm / annuler."
			));
			if (!enB) {
				board.setItem(53, GuiItemHelper.createIcon(
					readyB ? Items.DYED_TERRACOTTA.lime() : Items.DYED_TERRACOTTA.yellow(),
					readyB ? "§a§l✔ " + playerB.getScoreboardName() + " : PRÊT" : "§e⏳ " + playerB.getScoreboardName() + " : En attente",
					"§7Cliquez pour valider / annuler votre validation."
				));
			}

			// Status indicator in center slot 49
			boolean centerEn = enA && enB;
			boolean mixed = enA != enB;
			if (mixed) {
				board.setItem(49, GuiItemHelper.createIcon(
					Items.PAPER,
					"§b§lÉchange Sécurisé / Secure Trade",
					List.of(
						"§7L: §e" + playerA.getScoreboardName() + " §8| §7R: §e" + playerB.getScoreboardName(),
						"",
						"§c§lFR: §fObjet(s) ↔ §6Argent §funiquement.",
						"§c§lEN: §fItem(s) ↔ §6Money §fonly."
					)
				));
			} else if (centerEn) {
				board.setItem(49, GuiItemHelper.createIcon(
					Items.PAPER,
					"§b§lSecure Trade",
					List.of(
						"§7Left: §e" + playerA.getScoreboardName(),
						"§7Right: §e" + playerB.getScoreboardName(),
						"",
						"§c§lStrict Restriction:",
						"§fOnly §eItem(s) §ffor §6Money§f.",
						"§7Cannot offer items on both sides."
					)
				));
			} else {
				board.setItem(49, GuiItemHelper.createIcon(
					Items.PAPER,
					"§b§lÉchange Sécurisé",
					List.of(
						"§7Gauche : §e" + playerA.getScoreboardName(),
						"§7Droite : §e" + playerB.getScoreboardName(),
						"",
						"§c§lRestriction stricte :",
						"§fUniquement §eObjet(s) §fcontre §6Argent§f.",
						"§7Impossible de proposer des objets des deux côtés."
					)
				));
			}
		}

		private void adjustMoney(boolean isA, double delta) {
			ServerPlayer actor = isA ? playerA : playerB;
			PlayerProfile profile = ctx.players().getOrCreate(actor);
			if (delta > 0) {
				// Cannot offer money on the SAME side that already offers items, nor if the other side already offers money!
				if (isA && hasAnyItemsOnLeft()) {
					I18n.sendChat(actor,
						"§c✖ Vous proposez déjà des objets ! En échange Objets ↔ Argent, c'est l'autre joueur qui propose l'argent.",
						"§c✖ You are already offering items! In an Items ↔ Money trade, the other player offers the money.");
					return;
				}
				if (!isA && hasAnyItemsOnRight()) {
					I18n.sendChat(actor,
						"§c✖ Vous proposez déjà des objets ! En échange Objets ↔ Argent, c'est l'autre joueur qui propose l'argent.",
						"§c✖ You are already offering items! In an Items ↔ Money trade, the other player offers the money.");
					return;
				}
				if (isA && moneyB > 0) {
					I18n.sendChat(actor,
						"§c✖ L'autre joueur propose déjà de l'argent ! Vous devez proposer des objets.",
						"§c✖ The other player is already offering money! You must offer items.");
					return;
				}
				if (!isA && moneyA > 0) {
					I18n.sendChat(actor,
						"§c✖ L'autre joueur propose déjà de l'argent ! Vous devez proposer des objets.",
						"§c✖ The other player is already offering money! You must offer items.");
					return;
				}
			}
			double current = isA ? moneyA : moneyB;
			double next = Math.max(0.0, Math.min(profile.getBalance(), current + delta));
			if (isA) {
				moneyA = next;
			} else {
				moneyB = next;
			}
			resetReadyStates();
			renderControls();
		}

		private boolean canPlaceItemInSide(boolean isLeftSide, ServerPlayer actor) {
			if (isLeftSide) {
				if (hasAnyItemsOnRight()) {
					I18n.sendChat(actor,
						"§c✖ Restriction stricte : impossible de proposer des objets des deux côtés simultanément (Objets contre Argent uniquement) !",
						"§c✖ Strict restriction: you cannot offer items on both sides simultaneously (Items for Money only)!");
					return false;
				}
				if (moneyA > 0.0) {
					I18n.sendChat(actor,
						"§c✖ Remettez d'abord votre offre d'argent à 0 $ avant de proposer des objets !",
						"§c✖ Reset your money offer to 0 $ first before offering items!");
					return false;
				}
				return true;
			} else {
				if (hasAnyItemsOnLeft()) {
					I18n.sendChat(actor,
						"§c✖ Restriction stricte : impossible de proposer des objets des deux côtés simultanément (Objets contre Argent uniquement) !",
						"§c✖ Strict restriction: you cannot offer items on both sides simultaneously (Items for Money only)!");
					return false;
				}
				if (moneyB > 0.0) {
					I18n.sendChat(actor,
						"§c✖ Remettez d'abord votre offre d'argent à 0 $ avant de proposer des objets !",
						"§c✖ Reset your money offer to 0 $ first before offering items!");
					return false;
				}
				return true;
			}
		}

		private void toggleReady(boolean isA) {
			ServerPlayer actor = isA ? playerA : playerB;
			boolean itemsLeft = hasAnyItemsOnLeft();
			boolean itemsRight = hasAnyItemsOnRight();

			// Strictly enforce Items <-> Money transaction!
			if (itemsLeft && itemsRight) {
				I18n.sendChat(actor,
					"§c✖ Transaction invalide : impossible d'échanger des objets des deux côtés !",
					"§c✖ Invalid transaction: cannot trade items on both sides!");
				return;
			}
			boolean validLeftItemsForRightMoney = itemsLeft && !itemsRight && moneyA == 0.0 && moneyB > 0.0;
			boolean validRightItemsForLeftMoney = itemsRight && !itemsLeft && moneyB == 0.0 && moneyA > 0.0;
			if (!validLeftItemsForRightMoney && !validRightItemsForLeftMoney) {
				I18n.sendChat(actor,
					"§c✖ L'échange doit obligatoirement comporter des §eObjet(s) d'un côté §cet de l'§6Argent (> 0 $) de l'autre côté§c !",
					"§c✖ The trade must include §eItem(s) on one side §cand §6Money (> 0 $) on the other side§c!");
				return;
			}

			if (isA) {
				readyA = !readyA;
			} else {
				readyB = !readyB;
			}
			renderControls();

			if (readyA && readyB) {
				completeTrade();
			}
		}

		private synchronized void completeTrade() {
			if (closedOrCompleted) return;
			boolean itemsLeft = hasAnyItemsOnLeft();
			boolean itemsRight = hasAnyItemsOnRight();
			boolean validLeftItemsForRightMoney = itemsLeft && !itemsRight && moneyA == 0.0 && moneyB > 0.0;
			boolean validRightItemsForLeftMoney = itemsRight && !itemsLeft && moneyB == 0.0 && moneyA > 0.0;
			if (!validLeftItemsForRightMoney && !validRightItemsForLeftMoney) {
				resetReadyStates();
				renderControls();
				return;
			}

			PlayerProfile profA = ctx.players().getOrCreate(playerA);
			PlayerProfile profB = ctx.players().getOrCreate(playerB);
			if (profA.getBalance() + 1e-6 < moneyA || profB.getBalance() + 1e-6 < moneyB) {
				I18n.sendChat(playerA,
					"§c✖ Échange annulé : solde insuffisant.",
					"§c✖ Trade cancelled: insufficient balance.");
				I18n.sendChat(playerB,
					"§c✖ Échange annulé : solde insuffisant.",
					"§c✖ Trade cancelled: insufficient balance.");
				cancelAndRefund();
				return;
			}

			closedOrCompleted = true;
			activeTrades.remove(playerA.getUUID());
			activeTrades.remove(playerB.getUUID());

			if (validLeftItemsForRightMoney) {
				// Player B pays moneyB to Player A; Player B receives Left items
				profB.withdrawBalance(moneyB);
				profA.addBalance(moneyB);
				for (int s : LEFT_ITEM_SLOTS) {
					ItemStack st = board.getItem(s);
					board.setItem(s, ItemStack.EMPTY);
					ModUtil.giveOrDrop(playerB, st);
				}
				I18n.sendChat(playerA,
					"§a✔ Échange réussi ! Vous avez reçu §6" + ModUtil.formatMoney(moneyB) + " §ade §e" + playerB.getScoreboardName() + "§a.",
					"§a✔ Trade completed! You received §6" + ModUtil.formatMoney(moneyB) + " §afrom §e" + playerB.getScoreboardName() + "§a.");
				I18n.sendChat(playerB,
					"§a✔ Échange réussi ! Vous avez acheté les objets de §e" + playerA.getScoreboardName() + " §apour §6" + ModUtil.formatMoney(moneyB) + "§a.",
					"§a✔ Trade completed! You bought §e" + playerA.getScoreboardName() + "§a's items for §6" + ModUtil.formatMoney(moneyB) + "§a.");
			} else {
				// Player A pays moneyA to Player B; Player A receives Right items
				profA.withdrawBalance(moneyA);
				profB.addBalance(moneyA);
				for (int s : RIGHT_ITEM_SLOTS) {
					ItemStack st = board.getItem(s);
					board.setItem(s, ItemStack.EMPTY);
					ModUtil.giveOrDrop(playerA, st);
				}
				I18n.sendChat(playerB,
					"§a✔ Échange réussi ! Vous avez reçu §6" + ModUtil.formatMoney(moneyA) + " §ade §e" + playerA.getScoreboardName() + "§a.",
					"§a✔ Trade completed! You received §6" + ModUtil.formatMoney(moneyA) + " §afrom §e" + playerA.getScoreboardName() + "§a.");
				I18n.sendChat(playerA,
					"§a✔ Échange réussi ! Vous avez acheté les objets de §e" + playerB.getScoreboardName() + " §apour §6" + ModUtil.formatMoney(moneyA) + "§a.",
					"§a✔ Trade completed! You bought §e" + playerB.getScoreboardName() + "§a's items for §6" + ModUtil.formatMoney(moneyA) + "§a.");
			}

			ctx.db().savePlayer(profA);
			ctx.db().savePlayer(profB);

			playerA.closeContainer();
			playerB.closeContainer();
		}

		public synchronized void cancelAndRefund() {
			if (closedOrCompleted) return;
			closedOrCompleted = true;
			activeTrades.remove(playerA.getUUID());
			activeTrades.remove(playerB.getUUID());

			for (int s : LEFT_ITEM_SLOTS) {
				ItemStack st = board.getItem(s);
				board.setItem(s, ItemStack.EMPTY);
				ModUtil.giveOrDrop(playerA, st);
			}
			for (int s : RIGHT_ITEM_SLOTS) {
				ItemStack st = board.getItem(s);
				board.setItem(s, ItemStack.EMPTY);
				ModUtil.giveOrDrop(playerB, st);
			}
			I18n.sendChat(playerA,
				"§e✖ Échange annulé. Vos objets ont été restitués.",
				"§e✖ Trade cancelled. Your items have been returned.");
			I18n.sendChat(playerB,
				"§e✖ Échange annulé. Vos objets ont été restitués.",
				"§e✖ Trade cancelled. Your items have been returned.");
			playerA.closeContainer();
			playerB.closeContainer();
		}

		public void openForBoth() {
			openMenuFor(playerA, true);
			openMenuFor(playerB, false);
		}

		private void openMenuFor(ServerPlayer viewer, boolean isViewerA) {
			viewer.openMenu(new SimpleMenuProvider(
				(syncId, inv, p) -> new ChestMenu(MenuType.GENERIC_9x6, syncId, inv, board, 6) {
					@Override
					public void clicked(int slotId, int button, ContainerInput input, Player clicker) {
						if (slotId >= 0 && slotId < 54) {
							if (input == ContainerInput.PICKUP_ALL || input == ContainerInput.QUICK_CRAFT || input == ContainerInput.CLONE || input == ContainerInput.THROW) {
								return;
							}
							boolean leftSlot = isSlotIn(slotId, LEFT_ITEM_SLOTS);
							boolean rightSlot = isSlotIn(slotId, RIGHT_ITEM_SLOTS);

							if (leftSlot) {
								if (!isViewerA) return;
								ItemStack carried = getCarried();
								if (!carried.isEmpty() && (!canPlaceItemInSide(true, viewer) || DuelManager.isDuelKitStack(carried))) {
									return;
								}
								resetReadyStates();
								super.clicked(slotId, button, input, clicker);
								renderControls();
								broadcastChanges();
								return;
							}
							if (rightSlot) {
								if (isViewerA) return;
								ItemStack carried = getCarried();
								if (!carried.isEmpty() && (!canPlaceItemInSide(false, viewer) || DuelManager.isDuelKitStack(carried))) {
									return;
								}
								resetReadyStates();
								super.clicked(slotId, button, input, clicker);
								renderControls();
								broadcastChanges();
								return;
							}

							// Control buttons
							double sign = (button == 1) ? -1.0 : 1.0;
							if (isViewerA) {
								if (slotId == 27) adjustMoney(true, 100.0 * sign);
								else if (slotId == 28) adjustMoney(true, 1000.0 * sign);
								else if (slotId == 29) adjustMoney(true, 10000.0 * sign);
								else if (slotId == 30) adjustMoney(true, -moneyA);
								else if (slotId == 45) toggleReady(true);
							} else {
								if (slotId == 32) adjustMoney(false, 100.0 * sign);
								else if (slotId == 33) adjustMoney(false, 1000.0 * sign);
								else if (slotId == 34) adjustMoney(false, 10000.0 * sign);
								else if (slotId == 35) adjustMoney(false, -moneyB);
								else if (slotId == 53) toggleReady(false);
							}
							broadcastChanges();
							return;
						}
						// Player inventory click
						if (input == ContainerInput.QUICK_MOVE) {
							quickMoveStack(clicker, slotId);
							return;
						}
						super.clicked(slotId, button, input, clicker);
					}

					@Override
					public ItemStack quickMoveStack(Player clicker, int index) {
						Slot slot = (index >= 0 && index < this.slots.size()) ? this.slots.get(index) : null;
						if (slot == null || !slot.hasItem()) {
							return ItemStack.EMPTY;
						}
						if (index < 54) {
							boolean leftSlot = isSlotIn(index, LEFT_ITEM_SLOTS);
							boolean rightSlot = isSlotIn(index, RIGHT_ITEM_SLOTS);
							if ((leftSlot && isViewerA) || (rightSlot && !isViewerA)) {
								ItemStack st = slot.getItem();
								ItemStack copy = st.copy();
								if (!this.moveItemStackTo(st, 54, this.slots.size(), true)) {
									return ItemStack.EMPTY;
								}
								slot.setChanged();
								resetReadyStates();
								renderControls();
								broadcastChanges();
								return copy;
							}
							return ItemStack.EMPTY;
						} else {
							ItemStack st = slot.getItem();
							if (DuelManager.isDuelKitStack(st) || !canPlaceItemInSide(isViewerA, viewer)) {
								return ItemStack.EMPTY;
							}
							int[] targetSlots = isViewerA ? LEFT_ITEM_SLOTS : RIGHT_ITEM_SLOTS;
							for (int targetIdx : targetSlots) {
								ItemStack existing = board.getItem(targetIdx);
								if (existing.isEmpty()) {
									board.setItem(targetIdx, st.copy());
									slot.setByPlayer(ItemStack.EMPTY);
									resetReadyStates();
									renderControls();
									broadcastChanges();
									return ItemStack.EMPTY;
								}
							}
							return ItemStack.EMPTY;
						}
					}

					@Override
					public boolean stillValid(Player checkPlayer) {
						return !closedOrCompleted
							&& !ctx.combat().isInCombat(playerA.getUUID())
							&& !ctx.combat().isInCombat(playerB.getUUID());
					}

					@Override
					public void removed(Player closingPlayer) {
						super.removed(closingPlayer);
						cancelAndRefund();
					}
				},
				Component.literal(I18n.pick(viewer,
					"§8Échange : " + playerA.getScoreboardName() + " ↔ " + playerB.getScoreboardName(),
					"§8Trade: " + playerA.getScoreboardName() + " ↔ " + playerB.getScoreboardName()))
			));
		}
	}
}
