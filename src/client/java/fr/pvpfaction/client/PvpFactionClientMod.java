package fr.pvpfaction.client;

import fr.pvpfaction.PvpFactionMod;
import fr.pvpfaction.client.mixin.AbstractContainerScreenAccessor;
import fr.pvpfaction.network.PvpNetworking;
import fr.pvpfaction.registry.ModEntities;
import fr.pvpfaction.updater.ModUpdaterCore;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.WanderingTraderRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Collection;
import java.util.List;

public class PvpFactionClientMod implements ClientModInitializer {
	private static int postJoinServerCheckTicks = -1;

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
			postJoinServerCheckTicks = client.isLocalServer() ? -1 : 40;
		});

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (postJoinServerCheckTicks > 0) {
				postJoinServerCheckTicks--;
				if (postJoinServerCheckTicks == 0) {
					postJoinServerCheckTicks = -1;
					if (client.player != null
						&& !client.isLocalServer()
						&& !ClientPlayNetworking.canSend(PvpNetworking.OpenMenuRequestPayload.TYPE)) {
						String clientVersion = ModUpdaterCore.resolveCurrentModVersion();
						client.player.sendSystemMessage(
							Component.translatable("pvpfaction.client.server_missing_mod", clientVersion)
						);
					}
				}
			}
		});

		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			postJoinServerCheckTicks = -1;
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

			// B. 6 Quick-Access Buttons on Survival InventoryScreen & CreativeModeInventoryScreen
			//    (avoids active Potion Effects, Recipe Book, Creative Tabs, AND JEI/REI/EMI right-side overlays!)
			if (screen instanceof InventoryScreen invScreen) {
				AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) invScreen;
				int size = 20;
				int gap = 3;
				List<IconButton> buttons = createQuickAccessButtons(size);
				for (IconButton b : buttons) {
					Screens.getWidgets(invScreen).add(b);
				}
				positionInventoryButtonsAvoidingPotionsAndJei(client, invScreen, acc, buttons, size, gap);
				ScreenEvents.beforeExtract(invScreen).register((scr, graphics, mouseX, mouseY, tickDelta) -> {
					positionInventoryButtonsAvoidingPotionsAndJei(client, invScreen, acc, buttons, size, gap);
				});
			} else if (screen instanceof CreativeModeInventoryScreen creativeScreen) {
				AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) creativeScreen;
				int size = 20;
				int gap = 2;
				List<IconButton> buttons = createQuickAccessButtons(size);
				for (IconButton b : buttons) {
					Screens.getWidgets(creativeScreen).add(b);
				}
				positionCreativeInventoryButtons(creativeScreen, acc, buttons, size, gap);
				ScreenEvents.beforeExtract(creativeScreen).register((scr, graphics, mouseX, mouseY, tickDelta) -> {
					positionCreativeInventoryButtons(creativeScreen, acc, buttons, size, gap);
				});
			}
		});
	}

	private static List<IconButton> createQuickAccessButtons(int size) {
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

		// 3. Vente d'Objets / Sell Shop (/sell)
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

		return List.of(
			myFactionBtn,
			factionsListBtn,
			sellShopBtn,
			ranksShopBtn,
			wealthBtn,
			gloryBtn
		);
	}

	private static boolean isRightSideRecipeOverlayLoaded() {
		FabricLoader loader = FabricLoader.getInstance();
		return loader.isModLoaded("jei")
			|| loader.isModLoaded("roughlyenoughitems")
			|| loader.isModLoaded("emi");
	}

	/**
	 * Positions the 6 quick-access buttons on Survival InventoryScreen:
	 * - If JEI / REI / EMI is installed (which renders an item grid overlay across the right side of InventoryScreen
	 *   and intercepts right-side mouse clicks!), places the 6 buttons as a clean horizontal toolbar centered directly
	 *   ABOVE the top border of InventoryScreen (never overlapping JEI, Potion Effects, or the left Recipe Book!).
	 * - Otherwise, places the 6 buttons vertically on the right of InventoryScreen, dynamically shifting right of any
	 *   active Potion Effects banners/icons.
	 */
	private static void positionInventoryButtonsAvoidingPotionsAndJei(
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
		int step = size + gap;
		int verticalStartY = topPos + 15;

		boolean forceTopToolbarForJei = isRightSideRecipeOverlayLoaded();

		int effectStartX = leftPos + imageWidth + 2;
		int availRight = invScreen.width - effectStartX;
		int effectsRightEdge = leftPos + imageWidth;

		if (!forceTopToolbarForJei && mc.player != null && availRight >= 32) {
			Collection<MobEffectInstance> activeEffects = mc.player.getActiveEffects();
			if (!activeEffects.isEmpty()) {
				if (availRight < 120) {
					effectsRightEdge = effectStartX + 32;
				} else {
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
		if (!forceTopToolbarForJei && candidateRightX + size <= invScreen.width - 2) {
			for (int i = 0; i < buttons.size(); i++) {
				buttons.get(i).setPosition(candidateRightX, verticalStartY + i * step);
			}
		} else if (topPos - size - 3 >= 2) {
			int totalRowWidth = buttons.size() * size + (buttons.size() - 1) * gap;
			int startX = leftPos + (imageWidth - totalRowWidth) / 2;
			int rowY = topPos - size - 3;
			for (int i = 0; i < buttons.size(); i++) {
				buttons.get(i).setPosition(startX + i * step, rowY);
			}
		} else {
			int totalRowWidth = buttons.size() * size + (buttons.size() - 1) * gap;
			int startX = leftPos + (imageWidth - totalRowWidth) / 2;
			int rowY = Math.min(invScreen.height - size - 2, topPos + 166 + 3);
			for (int i = 0; i < buttons.size(); i++) {
				buttons.get(i).setPosition(startX + i * step, rowY);
			}
		}
	}

	/**
	 * Positions the 6 quick-access buttons along the left border of CreativeModeInventoryScreen
	 * (avoiding top/bottom creative tabs AND right-side Potion Effects / JEI overlay).
	 */
	private static void positionCreativeInventoryButtons(
		CreativeModeInventoryScreen creativeScreen,
		AbstractContainerScreenAccessor acc,
		List<IconButton> buttons,
		int size,
		int gap
	) {
		int leftPos = acc.pvpfaction$getLeftPos();
		int topPos = acc.pvpfaction$getTopPos();
		int imageHeight = acc.pvpfaction$getImageHeight();
		int step = size + gap;
		int totalHeight = buttons.size() * size + (buttons.size() - 1) * gap;
		int colX = Math.max(2, leftPos - size - 4);
		int startY = Math.max(2, topPos + (imageHeight - totalHeight) / 2);
		for (int i = 0; i < buttons.size(); i++) {
			buttons.get(i).setPosition(colX, startY + i * step);
		}
	}

	private static void sendOpenGui(PvpNetworking.GuiType type) {
		if (ClientPlayNetworking.canSend(PvpNetworking.OpenMenuRequestPayload.TYPE)) {
			ClientPlayNetworking.send(new PvpNetworking.OpenMenuRequestPayload(type.ordinal()));
		} else {
			Minecraft mc = Minecraft.getInstance();
			if (mc.player != null) {
				String ver = ModUpdaterCore.resolveCurrentModVersion();
				mc.player.playSound(SoundEvents.NOTE_BLOCK_BASS.value(), 1.0F, 0.5F);
				mc.player.sendOverlayMessage(Component.translatable("pvpfaction.client.server_missing_mod_short", ver));
				mc.player.sendSystemMessage(Component.translatable("pvpfaction.client.server_missing_mod", ver));
			}
		}
	}

	private static void sendSwitchBankTab(int tabIndex) {
		if (ClientPlayNetworking.canSend(PvpNetworking.SwitchBankTabPayload.TYPE)) {
			ClientPlayNetworking.send(new PvpNetworking.SwitchBankTabPayload(tabIndex));
		}
	}
}
