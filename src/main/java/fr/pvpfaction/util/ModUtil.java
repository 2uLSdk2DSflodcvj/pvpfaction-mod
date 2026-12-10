package fr.pvpfaction.util;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.Set;

public final class ModUtil {
	private static final DecimalFormat MONEY_FMT;

	static {
		DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.FRANCE);
		symbols.setGroupingSeparator(' ');
		symbols.setDecimalSeparator('.');
		MONEY_FMT = new DecimalFormat("#,##0.##", symbols);
	}

	private ModUtil() {
	}

	public static String formatMoney(double amount) {
		return MONEY_FMT.format(amount) + " $";
	}

	public static Component msg(String text) {
		return Component.literal(text);
	}

	public static void sendChat(ServerPlayer player, String text) {
		player.sendSystemMessage(Component.literal(text), false);
	}

	public static void sendActionBar(ServerPlayer player, String text) {
		player.sendSystemMessage(Component.literal(text), true);
	}

	public static String dimensionId(ServerLevel level) {
		return level.dimension().identifier().toString();
	}

	public static ServerLevel findLevel(net.minecraft.server.MinecraftServer server, String dimensionId) {
		for (ServerLevel lvl : server.getAllLevels()) {
			if (dimensionId(lvl).equals(dimensionId)) {
				return lvl;
			}
		}
		return server.overworld();
	}

	public static void teleportPlayer(ServerPlayer player, ServerLevel targetLevel, double x, double y, double z, float yaw, float pitch) {
		player.teleportTo(targetLevel, x, y, z, Set.of(), yaw, pitch, true);
	}

	public static void giveOrDrop(Player player, ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return;
		}
		if (!player.getInventory().add(stack)) {
			player.drop(stack, false, Prediction.SERVER_ONLY);
		}
	}
}
