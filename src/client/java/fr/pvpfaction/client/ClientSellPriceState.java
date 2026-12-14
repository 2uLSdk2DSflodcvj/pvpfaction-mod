package fr.pvpfaction.client;

import fr.pvpfaction.client.mixin.AbstractContainerScreenAccessor;
import fr.pvpfaction.config.ModConfig;
import fr.pvpfaction.logic.TrackingItems;
import fr.pvpfaction.manager.DuelManager;
import fr.pvpfaction.util.ModUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Holds the server-synchronized /sell price table and active player bonus multiplier (Rank + Faction),
 * and appends real-time Unit Price + Stack Value (or Unsellable) lines to item tooltips inside the /sell GUI.
 */
public final class ClientSellPriceState {
	private static volatile double bonusMultiplier = 1.0D;
	private static volatile Map<String, Double> basePrices = new HashMap<>(new ModConfig().sellPrices);

	private ClientSellPriceState() {
	}

	public static void updateFromServer(double serverBonusMultiplier, Map<String, Double> serverBasePrices) {
		bonusMultiplier = (serverBonusMultiplier > 0.0D) ? serverBonusMultiplier : 1.0D;
		if (serverBasePrices != null && !serverBasePrices.isEmpty()) {
			basePrices = new HashMap<>(serverBasePrices);
		}
	}

	public static void reset() {
		bonusMultiplier = 1.0D;
		basePrices = new HashMap<>(new ModConfig().sellPrices);
	}

	public static double getUnitBasePrice(ItemStack stack) {
		if (stack == null || stack.isEmpty() || DuelManager.isDuelKitStack(stack) || TrackingItems.isRaiderCompass(stack)) {
			return 0.0D;
		}
		String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
		Double price = basePrices.get(itemId);
		return (price != null && price > 0.0D) ? price : 0.0D;
	}

	public static boolean shouldShowSellTooltip(Minecraft mc, ItemStack stack) {
		if (mc == null || stack == null || stack.isEmpty()) {
			return false;
		}
		if (mc.gui == null || !(mc.gui.screen() instanceof ContainerScreen containerScreen)) {
			return false;
		}
		String title = containerScreen.getTitle().getString();
		if (!"§8Vente d'Objets (/sell)".equals(title) && !"§8Sell Items (/sell)".equals(title)) {
			return false;
		}
		// Skip the 9 control-bar icons on row 6 (slots 45..53: Price Catalog, Confirm Sale, Cancel, fillers)
		Slot hoveredSlot = ((AbstractContainerScreenAccessor) containerScreen).pvpfaction$getHoveredSlot();
		if (hoveredSlot != null && hoveredSlot.index >= 45 && hoveredSlot.index < 54) {
			return false;
		}
		return true;
	}

	public static void appendSellTooltipIfApplicable(Minecraft mc, ItemStack stack, List<Component> lines) {
		if (!shouldShowSellTooltip(mc, stack)) {
			return;
		}
		lines.add(Component.empty());
		double unitBase = getUnitBasePrice(stack);
		if (unitBase > 0.0D) {
			double effectiveUnit = unitBase * bonusMultiplier;
			int count = Math.max(1, stack.getCount());
			double stackTotal = effectiveUnit * count;
			lines.add(Component.translatable("pvpfaction.sell.tooltip.unit", ModUtil.formatMoney(effectiveUnit)));
			lines.add(Component.translatable("pvpfaction.sell.tooltip.stack", count, ModUtil.formatMoney(stackTotal)));
		} else {
			lines.add(Component.translatable("pvpfaction.sell.tooltip.unsellable"));
		}
	}
}
