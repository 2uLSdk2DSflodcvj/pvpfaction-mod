package fr.pvpfaction.client;

import fr.pvpfaction.PvpFactionMod;
import fr.pvpfaction.client.mixin.AbstractContainerScreenAccessor;
import fr.pvpfaction.network.PvpNetworking;
import fr.pvpfaction.registry.ModEntities;
import fr.pvpfaction.updater.ModUpdaterCore;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.WanderingTraderRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Collection;
import java.util.List;

public class PvpFactionClientMod implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		PvpNetworking.registerPayloads();

		// Register custom Contrebandier / Smuggler NPC entity renderer
		EntityRenderers.register(ModEntities.CONTREBANDIER, WanderingTraderRenderer::new);

		// Receive live Combat Tag & Enchanted Golden Apple cooldown updates from server
		ClientPlayNetworking.registerGlobalReceiver(PvpNetworking.CombatStateSyncPayload.TYPE, (payload, context) -> {
			ClientCombatState.updateFromServer(payload.combatSecondsRemaining(), payload.egaCooldownSecondsRemaining());
		});

		// Receive live no-flicker Sidebar Scoreboard updates from server
		ClientPlayNetworking.registerGlobalReceiver(PvpNetworking.ScoreboardSyncPayload.TYPE, (payload, context) -> {
			ClientScoreboardState.update(payload.visible(), payload.title(), payload.lines());
		});

		// Receive live /sell base prices & active player bonus multiplier (Rank + Faction)
		ClientPlayNetworking.registerGlobalReceiver(PvpNetworking.SellPricesSyncPayload.TYPE, (payload, context) -> {
			ClientSellPriceState.updateFromServer(payload.bonusMultiplier(), payload.basePrices());
		});

		// Open client-side Faction Rename / Create text prompt screen on server request
		ClientPlayNetworking.registerGlobalReceiver(PvpNetworking.OpenTextPromptPayload.TYPE, (payload, context) -> {
			Minecraft mc = context.client();
			mc.execute(() -> mc.gui.setScreen(new FactionTextPromptScreen(payload.promptType(), payload.initialValue())));
		});

		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
			String clientVersion = ModUpdaterCore.resolveCurrentModVersion();
			sender.sendPacket(new PvpNetworking.ModVersionHandshakePayload(clientVersion));
		});

		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			ClientCombatState.reset();
			ClientScoreboardState.reset();
			ClientSellPriceState.reset();
		});

		// Dynamic per-stack sell value tooltip inside /sell GUI (both top deposit slots & bottom player inventory)
		ItemTooltipCallback.EVENT.register((stack, tooltipContext, tooltipType, lines) -> {
			ClientSellPriceState.appendSellTooltipIfApplicable(Minecraft.getInstance(), stack, lines);
		});

		// Register Combat Tag pulsing red vignette HUD element + Sidebar Scoreboard HUD element
		HudElementRegistry.addFirst(
			Identifier.fromNamespaceAndPath(PvpFactionMod.MOD_ID, "combat_vignette"),
			ClientCombatVignetteHud::render
		);
		HudElementRegistry.addLast(
			Identifier.fromNamespaceAndPath(PvpFactionMod.MOD_ID, "sidebar_scoreboard"),
			ClientScoreboardHud::render
		);

		ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
			// A. 2-Tab Navigation Buttons on 108-Slot Faction Bank ContainerScreen (supports FR & EN titles)
			if (screen instanceof ContainerScreen containerScreen) {
				String titleStr = containerScreen.getTitle().getString();
				if (titleStr.startsWith("§6Banque de Faction [Onglet ") || titleStr.startsWith("§6Faction Bank [Tab ")) {
					AbstractContainerScreenAccessor cAcc = (AbstractContainerScreenAccessor) containerScreen;
					boolean onTab1 = titleStr.contains("[Onglet 1/2]") || titleStr.contains("[Tab 1/2]");
					Button tab1Btn = Button.builder(
						Component.translatable(onTab1 ? "pvpfaction.bank.tab1.active" : "pvpfaction.bank.tab1.inactive"),
						b -> sendSwitchBankTab(1)
					).bounds(cAcc.pvpfaction$getLeftPos(), Math.max(2, cAcc.pvpfaction$getTopPos() - 18), 84, 16).build();

					Button tab2Btn = Button.builder(
						Component.translatable(!onTab1 ? "pvpfaction.bank.tab2.active" : "pvpfaction.bank.tab2.inactive"),
						b -> sendSwitchBankTab(2)
					).bounds(cAcc.pvpfaction$getLeftPos() + 92, Math.max(2, cAcc.pvpfaction$getTopPos() - 18), 84, 16).build();

					Screens.getWidgets(containerScreen).add(tab1Btn);
					Screens.getWidgets(containerScreen).add(tab2Btn);
				}
			}

			// B. 6 Quick-Access Buttons on InventoryScreen — dynamically positioned to NEVER cover active potion effects!
			if (!(screen instanceof InventoryScreen invScreen)) {
				return;
			}
			AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) invScreen;
			int size = 20;
			int gap = 3;

			// Exact requested order (top to bottom), localized via assets/pvpfaction/lang/{fr_fr,en_us}.json:
			// 1. Ma Faction / My Faction (/f menu)
			IconButton myFactionBtn = new IconButton(
				0, 0, size,
				new ItemStack(Items.SHIELD),
				Component.translatable("pvpfaction.inv.btn.my_faction"),
				btn -> sendOpenGui(PvpNetworking.GuiType.MY_FACTION_MENU)
			);

			// 2. Liste des Factions / Factions List
			IconButton factionsListBtn = new IconButton(
				0, 0, size,
				new ItemStack(Items.BANNER.white()),
				Component.translatable("pvpfaction.inv.btn.factions_list"),
				btn -> sendOpenGui(PvpNetworking.GuiType.FACTIONS_LIST)
			);

			// 3. Vente d'Objets / Sell Shop (/sell) — prominent emerald icon
			IconButton sellShopBtn = new IconButton(
				0, 0, size,
				new ItemStack(Items.EMERALD),
				Component.translatable("pvpfaction.inv.btn.sell_shop"),
				btn -> sendOpenGui(PvpNetworking.GuiType.SELL_SHOP)
			);

			// 4. Boutique des Grades / Ranks Shop (/ranks)
			IconButton ranksShopBtn = new IconButton(
				0, 0, size,
				new ItemStack(Items.NETHER_STAR),
				Component.translatable("pvpfaction.inv.btn.ranks_shop"),
				btn -> sendOpenGui(PvpNetworking.GuiType.RANKS_SHOP)
			);

			// 5. Classement Richesse / Wealth Leaderboard
			IconButton wealthBtn = new IconButton(
				0, 0, size,
				new ItemStack(Items.GOLD_INGOT),
				Component.translatable("pvpfaction.inv.btn.wealth"),
				btn -> sendOpenGui(PvpNetworking.GuiType.WEALTH_LEADERBOARD)
			);

			// 6. Classement Gloire & Primes / Glory & Bounties
			IconButton gloryBtn = new IconButton(
				0, 0, size,
				new ItemStack(Items.DIAMOND_SWORD),
				Component.translatable("pvpfaction.inv.btn.glory"),
				btn -> sendOpenGui(PvpNetworking.GuiType.GLORY_LEADERBOARD)
			);

			List<IconButton> buttons = List.of(
				myFactionBtn,
				factionsListBtn,
				sellShopBtn,
				ranksShopBtn,
				wealthBtn,
				gloryBtn
			);

			for (IconButton b : buttons) {
				Screens.getWidgets(invScreen).add(b);
			}

			positionInventoryButtonsAvoidingPotions(client, invScreen, acc, buttons, size, gap);

			// Dynamically recompute every frame so toggling Recipe Book OR gaining/losing potion effects shifts buttons instantaneously!
			ScreenEvents.beforeExtract(invScreen).register((scr, graphics, mouseX, mouseY, tickDelta) -> {
				positionInventoryButtonsAvoidingPotions(client, invScreen, acc, buttons, size, gap);
			});
		});
	}

	/**
	 * Positions the 6 quick-access buttons dynamically:
	 * - When no potion effects are rendered on the right: places the 6 buttons vertically at leftPos + imageWidth + 3.
	 * - When active potion effects are rendered on the right (EffectsInInventory): shifts the 6 buttons
	 *   past the right edge of the widest active potion effect banner/icon so zero pixels of potion UI are ever hidden.
	 * - If the game window is too narrow for right-of-effects placement, places the 6 buttons horizontally
	 *   directly above the top border of InventoryScreen (or below if top margin is too small).
	 */
	private static void positionInventoryButtonsAvoidingPotions(
		Minecraft mc,
		InventoryScreen invScreen,
		AbstractContainerScreenAccessor acc,
		List<IconButton> buttons,
		int size,
		int gap
	) {
		int leftPos = acc.pvpfaction$getLeftPos();
		int topPos = acc.pvpfaction$getTopPos();
		int imageWidth = acc.pvpfaction$getImageWidth();
		int step = size + gap; // 23px -> 6 * 20 + 5 * 3 = 135px total height (fits cleanly inside 166px inventory!)
		int verticalStartY = topPos + 15;

		int effectStartX = leftPos + imageWidth + 2;
		int availRight = invScreen.width - effectStartX;
		int effectsRightEdge = leftPos + imageWidth;

		if (mc.player != null && availRight >= 32) {
			Collection<MobEffectInstance> activeEffects = mc.player.getActiveEffects();
			if (!activeEffects.isEmpty()) {
				if (availRight < 120) {
					// Compact 32x32 icon-only mode in vanilla EffectsInInventory
					effectsRightEdge = effectStartX + 32;
				} else {
					// Full banner mode in vanilla EffectsInInventory
					Font font = mc.font;
					int maxBannerAllowed = availRight - 7;
					int widestBanner = 120;
					int amplifierReserve = font.width(" IV");
					for (MobEffectInstance eff : activeEffects) {
						int nameW = font.width(eff.getEffect().value().getDisplayName()) + amplifierReserve;
						int durW = font.width(MobEffectUtil.formatDuration(eff, 1.0F, 20.0F));
						int bannerW = Math.min(maxBannerAllowed, 32 + Math.max(nameW, durW) + 9);
						if (bannerW > widestBanner) {
							widestBanner = bannerW;
						}
					}
					effectsRightEdge = effectStartX + widestBanner;
				}
			}
		}

		int candidateRightX = effectsRightEdge + 3;
		if (candidateRightX + size <= invScreen.width - 2) {
			// Standard vertical layout (either right against inventory or shifted cleanly past potion banners)
			for (int i = 0; i < buttons.size(); i++) {
				buttons.get(i).setPosition(candidateRightX, verticalStartY + i * step);
			}
		} else if (topPos - size - 3 >= 2) {
			// Narrow screen fallback: horizontal toolbar centered above InventoryScreen (never touches right-side potions!)
			int totalRowWidth = buttons.size() * size + (buttons.size() - 1) * gap;
			int startX = leftPos + (imageWidth - totalRowWidth) / 2;
			int rowY = topPos - size - 3;
			for (int i = 0; i < buttons.size(); i++) {
				buttons.get(i).setPosition(startX + i * step, rowY);
			}
		} else {
			// Ultra-compact vertical height fallback: horizontal toolbar right below InventoryScreen
			int totalRowWidth = buttons.size() * size + (buttons.size() - 1) * gap;
			int startX = leftPos + (imageWidth - totalRowWidth) / 2;
			int rowY = Math.min(invScreen.height - size - 2, topPos + 166 + 3);
			for (int i = 0; i < buttons.size(); i++) {
				buttons.get(i).setPosition(startX + i * step, rowY);
			}
		}
	}

	private static void sendOpenGui(PvpNetworking.GuiType type) {
		if (ClientPlayNetworking.canSend(PvpNetworking.OpenMenuRequestPayload.TYPE)) {
			ClientPlayNetworking.send(new PvpNetworking.OpenMenuRequestPayload(type.ordinal()));
		}
	}

	private static void sendSwitchBankTab(int tabIndex) {
		if (ClientPlayNetworking.canSend(PvpNetworking.SwitchBankTabPayload.TYPE)) {
			ClientPlayNetworking.send(new PvpNetworking.SwitchBankTabPayload(tabIndex));
		}
	}
}
