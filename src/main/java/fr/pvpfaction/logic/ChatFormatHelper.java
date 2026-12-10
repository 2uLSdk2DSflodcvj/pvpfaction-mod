package fr.pvpfaction.logic;

import fr.pvpfaction.i18n.Lang;
import fr.pvpfaction.model.Faction;
import fr.pvpfaction.model.Rank;
import net.minecraft.network.chat.Component;

/**
 * Formats global chat messages strictly as:
 * - With faction:    [Faction] [Grade] Pseudo : Message
 * - Without faction: [Grade] Pseudo : Message
 * Supports bilingual rank names (FR: Esclave/Paysan/Soldat/Philosophe | EN: Slave/Peasant/Soldier/Philosopher).
 */
public final class ChatFormatHelper {
	private ChatFormatHelper() {
	}

	public static String formatGlobalChatString(Faction faction, Rank rank, String playerName, String rawMessage) {
		return formatGlobalChatString(faction, rank, playerName, rawMessage, Lang.FR);
	}

	public static String formatGlobalChatString(Faction faction, Rank rank, String playerName, String rawMessage, Lang lang) {
		Rank effectiveRank = rank != null ? rank : Rank.ESCLAVE;
		String cleanMessage = sanitizeChatContent(rawMessage);
		String rankTag = effectiveRank.getColorCode() + "[" + effectiveRank.getDisplayName(lang) + "]";
		if (faction != null) {
			String fColor = normalizeColorCode(faction.getColorCode());
			String factionTag = fColor + "[" + faction.getName() + "]";
			return factionTag + " §r" + rankTag + " §f" + playerName + " §7: §f" + cleanMessage;
		}
		return rankTag + " §f" + playerName + " §7: §f" + cleanMessage;
	}

	public static Component formatGlobalChatComponent(Faction faction, Rank rank, String playerName, String rawMessage) {
		return Component.literal(formatGlobalChatString(faction, rank, playerName, rawMessage, Lang.FR));
	}

	public static Component formatGlobalChatComponent(Faction faction, Rank rank, String playerName, String rawMessage, Lang lang) {
		return Component.literal(formatGlobalChatString(faction, rank, playerName, rawMessage, lang));
	}

	public static String normalizeColorCode(String code) {
		if (code == null || code.length() != 2 || code.charAt(0) != '§') {
			return "§f";
		}
		char c = Character.toLowerCase(code.charAt(1));
		if ((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f')) {
			return "§" + c;
		}
		return "§f";
	}

	private static String sanitizeChatContent(String rawMessage) {
		if (rawMessage == null) {
			return "";
		}
		return rawMessage.replace('§', '&');
	}
}
