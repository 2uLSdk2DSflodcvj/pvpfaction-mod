package fr.pvpfaction.manager;

import fr.pvpfaction.ModContext;
import fr.pvpfaction.config.ModConfig;
import fr.pvpfaction.i18n.I18n;
import fr.pvpfaction.i18n.Lang;
import fr.pvpfaction.model.PlayerProfile;
import fr.pvpfaction.model.Rank;
import fr.pvpfaction.storage.AutoSaveContainer;
import fr.pvpfaction.storage.ItemStackSerializer;
import fr.pvpfaction.util.ModUtil;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.PlayerEnderChestContainer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class RankManager {
	private final ModContext ctx;
	private final Map<UUID, SimpleContainer> personalBanks = new ConcurrentHashMap<>();

	public RankManager(ModContext ctx) {
		this.ctx = ctx;
	}

	public boolean purchaseNextRank(ServerPlayer player) {
		Lang lang = I18n.langOf(player);
		PlayerProfile profile = ctx.players().getOrCreate(player);
		Rank current = profile.getRank();
		Rank next = current.next();
		if (next == null) {
			I18n.sendChat(player,
				"§6✦ Vous possédez déjà le grade maximum (" + current.getColoredName(Lang.FR) + "§6) !",
				"§6✦ You already hold the highest rank (" + current.getColoredName(Lang.EN) + "§6)!");
			return false;
		}
		ModConfig.RankSettings settings = ctx.config().getRankSettings(next);
		if (profile.getBalance() + 1e-6 < settings.price) {
			I18n.sendChat(player,
				"§c✖ Fonds insuffisants ! Il vous faut §e" + ModUtil.formatMoney(settings.price) + " §cpour acheter le grade " + next.getColoredName(Lang.FR) + "§c.",
				"§c✖ Insufficient funds! You need §e" + ModUtil.formatMoney(settings.price) + " §cto purchase the " + next.getColoredName(Lang.EN) + " §crank.");
			return false;
		}
		profile.withdrawBalance(settings.price);
		profile.setRank(next);
		ctx.db().savePlayer(profile);

		I18n.broadcast(player.level().getServer(), l -> l == Lang.EN
			? "§6§l[Ranks] §e" + player.getScoreboardName() + " §fhas ranked up to " + next.getColoredName(Lang.EN) + "§f!"
			: "§6§l[Grades] §e" + player.getScoreboardName() + " §fvient de passer au grade " + next.getColoredName(Lang.FR) + " §f!");
		return true;
	}

	public boolean requireRank(ServerPlayer player, Rank required) {
		PlayerProfile profile = ctx.players().getOrCreate(player);
		if (!profile.getRank().isAtLeast(required)) {
			I18n.sendChat(player,
				"§c✖ Cette commande nécessite le grade " + required.getColoredName(Lang.FR) + " §cou supérieur (§e/ranks§c) !",
				"§c✖ This command requires the " + required.getColoredName(Lang.EN) + " §crank or higher (§e/ranks§c)!");
			return false;
		}
		return true;
	}

	public void openPortableCrafting(ServerPlayer player) {
		if (!requireRank(player, Rank.PAYSAN)) {
			return;
		}
		if (ctx.combat().isInCombat(player.getUUID()) || ctx.duels().isInDuel(player.getUUID())) {
			I18n.sendChat(player,
				"§c✖ Action impossible en combat ou en duel !",
				"§c✖ Cannot do this while in combat or in a duel!");
			return;
		}
		player.openMenu(new SimpleMenuProvider(
			(syncId, inv, p) -> new CraftingMenu(syncId, inv, ContainerLevelAccess.create(p.level(), p.blockPosition())) {
				@Override
				public boolean stillValid(Player checkPlayer) {
					return !ctx.combat().isInCombat(checkPlayer.getUUID()) && !ctx.duels().isInDuel(checkPlayer.getUUID());
				}
			},
			Component.literal(I18n.pick(player, "§8Table de Craft Portable", "§8Portable Crafting Table"))
		));
	}

	public void wearHat(ServerPlayer player) {
		if (!requireRank(player, Rank.PAYSAN)) {
			return;
		}
		if (ctx.duels().isInDuel(player.getUUID())) {
			I18n.sendChat(player,
				"§c✖ Action impossible pendant un duel !",
				"§c✖ Cannot do this during a duel!");
			return;
		}
		ItemStack hand = player.getItemInHand(InteractionHand.MAIN_HAND);
		if (hand.isEmpty()) {
			I18n.sendChat(player,
				"§c✖ Tenez un bloc ou un objet en main principale pour le porter sur la tête.",
				"§c✖ Hold a block or item in your main hand to wear it as a hat.");
			return;
		}
		ItemStack currentHead = player.getItemBySlot(EquipmentSlot.HEAD);
		ItemStack toWear = hand.split(1);
		player.setItemSlot(EquipmentSlot.HEAD, toWear);
		if (!currentHead.isEmpty()) {
			if (hand.isEmpty()) {
				player.setItemInHand(InteractionHand.MAIN_HAND, currentHead);
			} else {
				ModUtil.giveOrDrop(player, currentHead);
			}
		}
		I18n.sendChat(player,
			"§a✔ Vous portez désormais cet objet sur votre tête !",
			"§a✔ You are now wearing this item on your head!");
	}

	public void executeNear(ServerPlayer player) {
		if (!requireRank(player, Rank.SOLDAT)) {
			return;
		}
		double radius = ctx.config().nearCommandRadius;
		double maxSq = radius * radius;
		ServerLevel level = (ServerLevel) player.level();
		List<String> found = new ArrayList<>();
		for (ServerPlayer other : level.players()) {
			if (other.getUUID().equals(player.getUUID()) || other.isSpectator()) {
				continue;
			}
			double distSq = other.distanceToSqr(player);
			if (distSq <= maxSq) {
				int meters = (int) Math.round(Math.sqrt(distSq));
				found.add("§e" + other.getScoreboardName() + " §7(" + meters + "m)");
			}
		}
		if (found.isEmpty()) {
			I18n.sendChat(player,
				"§eRadar : §7Aucun joueur dans un rayon de §f" + (int) radius + " blocs§7.",
				"§eRadar: §7No players within §f" + (int) radius + " blocks§7.");
		} else {
			I18n.sendChat(player,
				"§6✦ Joueurs proches (" + (int) radius + "m) : " + String.join("§7, ", found),
				"§6✦ Nearby players (" + (int) radius + "m): " + String.join("§7, ", found));
		}
	}

	public void openPortableEnderChest(ServerPlayer player) {
		if (!requireRank(player, Rank.PHILOSOPHE)) {
			return;
		}
		if (ctx.combat().isInCombat(player.getUUID()) || ctx.duels().isInDuel(player.getUUID())) {
			I18n.sendChat(player,
				"§c✖ Impossible d'ouvrir votre Ender Chest en combat ou en duel !",
				"§c✖ Cannot open your Ender Chest while in combat or in a duel!");
			return;
		}
		PlayerEnderChestContainer ec = player.getEnderChestInventory();
		player.openMenu(new SimpleMenuProvider(
			(syncId, inv, p) -> new ChestMenu(MenuType.GENERIC_9x3, syncId, inv, ec, 3) {
				@Override
				public boolean stillValid(Player checkPlayer) {
					return !ctx.combat().isInCombat(checkPlayer.getUUID()) && !ctx.duels().isInDuel(checkPlayer.getUUID());
				}
			},
			Component.literal(I18n.pick(player, "§5Ender Chest Portable", "§5Portable Ender Chest"))
		));
	}

	public void executeEat(ServerPlayer player) {
		if (!requireRank(player, Rank.PHILOSOPHE)) {
			return;
		}
		if (ctx.duels().isInDuel(player.getUUID())) {
			I18n.sendChat(player,
				"§c✖ Commande /eat désactivée en duel !",
				"§c✖ /eat command is disabled during a duel!");
			return;
		}
		PlayerProfile profile = ctx.players().getOrCreate(player);
		long cooldownMs = ctx.config().eatCommandCooldownSeconds * 1000L;
		long now = System.currentTimeMillis();
		long elapsed = now - profile.getLastEatEpochMs();
		if (elapsed < cooldownMs) {
			int remSec = (int) Math.ceil((cooldownMs - elapsed) / 1000.0);
			I18n.sendChat(player,
				"§e⏳ Commande /eat en recharge : encore §6" + remSec + "s§e.",
				"§e⏳ /eat command on cooldown: §6" + remSec + "s §eremaining.");
			return;
		}
		player.getFoodData().setFoodLevel(20);
		player.getFoodData().setSaturation(20.0F);
		profile.setLastEatEpochMs(now);
		ctx.db().savePlayer(profile);
		I18n.sendChat(player,
			"§a✔ Votre faim a été intégralement restaurée !",
			"§a✔ Your hunger has been fully restored!");
	}

	public void openPersonalBank(ServerPlayer player) {
		if (!requireRank(player, Rank.PHILOSOPHE)) {
			return;
		}
		if (ctx.combat().isInCombat(player.getUUID()) || ctx.duels().isInDuel(player.getUUID())) {
			I18n.sendChat(player,
				"§c✖ Impossible d'ouvrir votre coffre-fort personnel en combat ou en duel !",
				"§c✖ Cannot open your personal vault while in combat or in a duel!");
			return;
		}
		PlayerProfile profile = ctx.players().getOrCreate(player);
		HolderLookup.Provider reg = player.registryAccess();
		SimpleContainer container = personalBanks.computeIfAbsent(player.getUUID(), uuid -> {
			AutoSaveContainer c = new AutoSaveContainer(27, changed -> {
				profile.setPersonalBankBase64(ItemStackSerializer.serializeContainer(changed, reg));
				ctx.db().savePlayer(profile);
			});
			ItemStackSerializer.deserializeIntoContainer(profile.getPersonalBankBase64(), c, reg);
			c.markReady();
			return c;
		});

		player.openMenu(new SimpleMenuProvider(
			(syncId, inv, p) -> new ChestMenu(MenuType.GENERIC_9x3, syncId, inv, container, 3) {
				@Override
				public boolean stillValid(Player checkPlayer) {
					return !ctx.combat().isInCombat(checkPlayer.getUUID()) && !ctx.duels().isInDuel(checkPlayer.getUUID());
				}

				@Override
				public void removed(Player closingPlayer) {
					super.removed(closingPlayer);
					profile.setPersonalBankBase64(ItemStackSerializer.serializeContainer(container, closingPlayer.registryAccess()));
					ctx.db().savePlayer(profile);
				}
			},
			Component.literal(I18n.pick(player, "§6Coffre-Fort Personnel (/bank)", "§6Personal Vault (/bank)"))
		));
	}

	public void flushAllPersonalBanks(HolderLookup.Provider registries) {
		for (var entry : personalBanks.entrySet()) {
			PlayerProfile p = ctx.players().getByUuid(entry.getKey());
			if (p != null) {
				p.setPersonalBankBase64(ItemStackSerializer.serializeContainer(entry.getValue(), registries));
				ctx.db().savePlayer(p);
			}
		}
	}
}
