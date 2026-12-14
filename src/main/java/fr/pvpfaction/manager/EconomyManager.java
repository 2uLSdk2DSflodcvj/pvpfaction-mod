package fr.pvpfaction.manager;

import fr.pvpfaction.ModContext;
import fr.pvpfaction.config.ModConfig;
import fr.pvpfaction.gui.GuiItemHelper;
import fr.pvpfaction.i18n.I18n;
import fr.pvpfaction.i18n.Lang;
import fr.pvpfaction.logic.TrackingItems;
import fr.pvpfaction.model.PlayerProfile;
import fr.pvpfaction.network.PvpNetworking;
import fr.pvpfaction.util.ModUtil;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.HashMap;
import java.util.List;

public class EconomyManager {
	private final ModContext ctx;

	public EconomyManager(ModContext ctx) {
		this.ctx = ctx;
	}

	public double getUnitBasePrice(ItemStack stack) {
		if (stack == null || stack.isEmpty() || DuelManager.isDuelKitStack(stack) || TrackingItems.isRaiderCompass(stack)) {
			return 0.0;
		}
		String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
		Double price = ctx.config().sellPrices.get(itemId);
		return (price != null && price > 0.0) ? price : 0.0;
	}

	public double getRankSellBonusRatio(PlayerProfile seller) {
		ModConfig.RankSettings rs = ctx.config().getRankSettings(seller.getRank());
		return Math.max(0.0, rs.sellBonusRatio);
	}

	public double getFactionSellBonusRatio(PlayerProfile seller) {
		var faction = ctx.factions().getPlayerFaction(seller.getUuid());
		return faction != null ? faction.getCollectiveSellBonusRatio() : 0.0;
	}

	public double getTotalSellBonusRatio(PlayerProfile seller) {
		return getRankSellBonusRatio(seller) + getFactionSellBonusRatio(seller);
	}

	public double getStackSellValue(ItemStack stack, PlayerProfile seller) {
		double unit = getUnitBasePrice(stack);
		if (unit <= 0.0) {
			return 0.0;
		}
		double bonusMultiplier = 1.0 + getTotalSellBonusRatio(seller);
		return unit * stack.getCount() * bonusMultiplier;
	}

	public void sellHand(ServerPlayer player) {
		if (ctx.combat().isInCombat(player.getUUID()) || ctx.duels().isInDuel(player.getUUID())) {
			I18n.sendChat(player,
				"§c✖ Impossible d'utiliser /sell en combat ou en duel !",
				"§c✖ Cannot use /sell while in combat or in a duel!");
			return;
		}
		ItemStack hand = player.getItemInHand(InteractionHand.MAIN_HAND);
		if (hand.isEmpty()) {
			I18n.sendChat(player,
				"§c✖ Vous ne tenez aucun objet en main principale.",
				"§c✖ You are not holding any item in your main hand.");
			return;
		}
		PlayerProfile profile = ctx.players().getOrCreate(player);
		double value = getStackSellValue(hand, profile);
		if (value <= 0.0) {
			I18n.sendChat(player,
				"§c✖ Cet objet ne peut pas être vendu au serveur.",
				"§c✖ This item cannot be sold to the server.");
			return;
		}
		int count = hand.getCount();
		String itemName = hand.getHoverName().getString();
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

		profile.addBalance(value);
		ctx.db().savePlayer(profile);

		int rankPct = (int) Math.round(getRankSellBonusRatio(profile) * 100.0);
		int facPct = (int) Math.round(getFactionSellBonusRatio(profile) * 100.0);
		int totalPct = rankPct + facPct;
		I18n.sendChat(player,
			"§a✔ Vendu §ex" + count + " " + itemName + " §apour §6" + ModUtil.formatMoney(value)
				+ (totalPct > 0 ? " §7(Bonus total +" + totalPct + "% inclus)" : "") + "§a !",
			"§a✔ Sold §ex" + count + " " + itemName + " §afor §6" + ModUtil.formatMoney(value)
				+ (totalPct > 0 ? " §7(+" + totalPct + "% total bonus included)" : "") + "§a!");
	}

	public void openSellGui(ServerPlayer player) {
		if (ctx.combat().isInCombat(player.getUUID()) || ctx.duels().isInDuel(player.getUUID())) {
			I18n.sendChat(player,
				"§c✖ Impossible d'utiliser /sell en combat ou en duel !",
				"§c✖ Cannot use /sell while in combat or in a duel!");
			return;
		}
		Lang lang = I18n.langOf(player);
		boolean en = (lang == Lang.EN);
		PlayerProfile profile = ctx.players().getOrCreate(player);
		syncClientSellPrices(player, profile);
		SimpleContainer container = new SimpleContainer(54);

		Runnable refreshControlBar = () -> {
			double total = 0.0;
			int sellableStacks = 0;
			int unsellableStacks = 0;
			for (int slot = 0; slot < 45; slot++) {
				ItemStack st = container.getItem(slot);
				if (!st.isEmpty()) {
					double val = getStackSellValue(st, profile);
					if (val > 0.0) {
						total += val;
						sellableStacks++;
					} else {
						unsellableStacks++;
					}
				}
			}
			ItemStack filler = GuiItemHelper.createIcon(Items.STAINED_GLASS_PANE.gray(), "§8 ");
			for (int slot = 45; slot < 54; slot++) {
				container.setItem(slot, filler.copy());
			}
			int rankPct = (int) Math.round(getRankSellBonusRatio(profile) * 100.0);
			int facPct = (int) Math.round(getFactionSellBonusRatio(profile) * 100.0);
			int bonusPct = rankPct + facPct;
			container.setItem(45, GuiItemHelper.createIcon(
				Items.BOOK,
				en ? "§e§l📖 PRICE CATALOG" : "§e§l📖 GRILLE DES TARIFS",
				en ? List.of(
					"§7Browse the full list of sellable items",
					"§7(unit & x64 stack prices) including your",
					"§7combined bonuses (§b+" + bonusPct + "%§7).",
					"",
					"§e▶ Click to open the catalog!"
				) : List.of(
					"§7Consultez la liste complète des objets",
					"§7rachetables par le serveur (unité & x64)",
					"§7incluant vos bonus cumulés (§b+" + bonusPct + " %§7).",
					"",
					"§e▶ Cliquez pour ouvrir le catalogue !"
				)
			));
			container.setItem(49, GuiItemHelper.createIcon(
				Items.EMERALD,
				en ? "§a§l✔ CONFIRM SALE" : "§a§l✔ CONFIRMER LA VENTE",
				en ? List.of(
					"§7Place your items in the 45 slots above.",
					"§7Sellable stacks: §e" + sellableStacks + " stack(s)",
					(unsellableStacks > 0 ? "§cUnsellable items (will be returned): " + unsellableStacks : "§7No invalid items"),
					"§7Rank bonus (" + profile.getRank().getDisplayName(lang) + "): §b+" + rankPct + "%",
					"§7Faction bonus: §d+" + facPct + "%",
					"",
					"§fEstimated total value: §6§l" + ModUtil.formatMoney(total),
					"§e▶ Click to sell immediately!"
				) : List.of(
					"§7Déposez vos objets dans les 45 cases ci-dessus.",
					"§7Objets vendables : §e" + sellableStacks + " stack(s)",
					(unsellableStacks > 0 ? "§cObjets non vendables (seront rendus) : " + unsellableStacks : "§7Aucun objet invalide"),
					"§7Bonus grade (" + profile.getRank().getDisplayName(lang) + ") : §b+" + rankPct + " %",
					"§7Bonus faction : §d+" + facPct + " %",
					"",
					"§fValeur totale estimée : §6§l" + ModUtil.formatMoney(total),
					"§e▶ Cliquez pour vendre immédiatement !"
				)
			));
			container.setItem(53, GuiItemHelper.createIcon(
				Items.BARRIER,
				en ? "§c§l✖ CANCEL & RETURN ITEMS" : "§c§l✖ ANNULER & RÉCUPÉRER",
				en ? "§7Closes the menu and returns all your items." : "§7Ferme le menu et vous rend tous vos objets."
			));
		};

		refreshControlBar.run();

		player.openMenu(new SimpleMenuProvider(
			(syncId, inv, p) -> new ChestMenu(MenuType.GENERIC_9x6, syncId, inv, container, 6) {
				private boolean updatingBar = false;

				private void updateBarSafely() {
					if (updatingBar) return;
					updatingBar = true;
					try {
						refreshControlBar.run();
						broadcastChanges();
					} finally {
						updatingBar = false;
					}
				}

				@Override
				public void clicked(int slotId, int button, ContainerInput input, Player clicker) {
					if (slotId >= 45 && slotId < 54) {
						if (slotId == 45 && clicker instanceof ServerPlayer sp) {
							sp.closeContainer();
							ctx.guis().openSellPriceCatalogGui(sp, 0);
						} else if (slotId == 49 && clicker instanceof ServerPlayer sp) {
							executeSellAllInGui(sp, profile, container);
							sp.closeContainer();
						} else if (slotId == 53 && clicker instanceof ServerPlayer sp) {
							sp.closeContainer();
						}
						return;
					}
					super.clicked(slotId, button, input, clicker);
					updateBarSafely();
				}

				@Override
				public ItemStack quickMoveStack(Player clicker, int index) {
					if (index >= 45 && index < 54) {
						return ItemStack.EMPTY;
					}
					if (index >= 54) {
						var slot = this.slots.get(index);
						if (slot != null && slot.hasItem()) {
							ItemStack raw = slot.getItem();
							ItemStack copy = raw.copy();
							if (!this.moveItemStackTo(raw, 0, 45, false)) {
								return ItemStack.EMPTY;
							}
							if (raw.isEmpty()) {
								slot.setByPlayer(ItemStack.EMPTY);
							} else {
								slot.setChanged();
							}
							updateBarSafely();
							return copy;
						}
						return ItemStack.EMPTY;
					}
					ItemStack res = super.quickMoveStack(clicker, index);
					updateBarSafely();
					return res;
				}

				@Override
				public boolean stillValid(Player checkPlayer) {
					return !ctx.combat().isInCombat(checkPlayer.getUUID()) && !ctx.duels().isInDuel(checkPlayer.getUUID());
				}

				@Override
				public void removed(Player closingPlayer) {
					super.removed(closingPlayer);
					for (int i = 0; i < 45; i++) {
						ItemStack rem = container.getItem(i);
						if (!rem.isEmpty()) {
							container.setItem(i, ItemStack.EMPTY);
							ModUtil.giveOrDrop(closingPlayer, rem);
						}
					}
				}
			},
			Component.literal(en ? "§8Sell Items (/sell)" : "§8Vente d'Objets (/sell)")
		));
	}

	public void syncClientSellPrices(ServerPlayer player, PlayerProfile profile) {
		if (ServerPlayNetworking.canSend(player, PvpNetworking.SellPricesSyncPayload.TYPE)) {
			double bonusMult = 1.0 + getTotalSellBonusRatio(profile);
			ServerPlayNetworking.send(player, new PvpNetworking.SellPricesSyncPayload(bonusMult, new HashMap<>(ctx.config().sellPrices)));
		}
	}

	private void executeSellAllInGui(ServerPlayer player, PlayerProfile profile, SimpleContainer container) {
		double totalEarned = 0.0;
		int totalItemsSold = 0;
		for (int i = 0; i < 45; i++) {
			ItemStack st = container.getItem(i);
			if (!st.isEmpty()) {
				double val = getStackSellValue(st, profile);
				if (val > 0.0) {
					totalEarned += val;
					totalItemsSold += st.getCount();
					container.setItem(i, ItemStack.EMPTY);
				} else {
					container.setItem(i, ItemStack.EMPTY);
					ModUtil.giveOrDrop(player, st);
				}
			}
		}
		if (totalEarned > 0.0) {
			profile.addBalance(totalEarned);
			ctx.db().savePlayer(profile);
			I18n.sendChat(player,
				"§a✔ Vente confirmée : §ex" + totalItemsSold + " objet(s) §avendus pour §6" + ModUtil.formatMoney(totalEarned) + " §a(Nouveau solde : §e" + ModUtil.formatMoney(profile.getBalance()) + "§a) !",
				"§a✔ Sale confirmed: §ex" + totalItemsSold + " item(s) §asold for §6" + ModUtil.formatMoney(totalEarned) + " §a(New balance: §e" + ModUtil.formatMoney(profile.getBalance()) + "§a)!");
		} else {
			I18n.sendChat(player,
				"§e⚠ Aucun objet vendable n'avait été déposé.",
				"§e⚠ No sellable items were deposited.");
		}
	}
}
