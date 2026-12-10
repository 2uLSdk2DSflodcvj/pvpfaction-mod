package fr.pvpfaction.i18n;

import fr.pvpfaction.ModContext;
import fr.pvpfaction.PvpFactionMod;
import fr.pvpfaction.model.Faction;
import fr.pvpfaction.model.PlayerProfile;
import fr.pvpfaction.util.ModUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;
import java.util.function.Function;

/**
 * Central bilingual (FR / EN) localization helper for server-side messages, GUIs, Scoreboard, and broadcasts.
 * Automatically respects each player's /lang preference ('FR', 'EN', or 'AUTO' via Minecraft client locale),
 * falling back to config/pvpfaction.json defaultLanguage ("fr" or "en").
 */
public final class I18n {
	private I18n() {
	}

	public static Lang defaultLang() {
		ModContext ctx = ModContext.get();
		if (ctx == null || ctx.config() == null) {
			return Lang.FR;
		}
		return Lang.fromLocaleOrCode(ctx.config().defaultLanguage, Lang.FR);
	}

	public static Lang langOf(PlayerProfile profile, String clientLocale) {
		Lang fallback = defaultLang();
		if (profile != null) {
			LangPreference pref = profile.getLangPreference();
			if (pref == LangPreference.FR) {
				return Lang.FR;
			}
			if (pref == LangPreference.EN) {
				return Lang.EN;
			}
		}
		if (clientLocale != null && !clientLocale.isBlank()) {
			return Lang.fromLocaleOrCode(clientLocale, fallback);
		}
		return fallback;
	}

	public static Lang langOf(ServerPlayer player) {
		if (player == null) {
			return defaultLang();
		}
		ModContext ctx = ModContext.get();
		PlayerProfile profile = (ctx != null) ? ctx.players().getOrCreate(player) : null;
		String clientLocale = player.clientInformation() != null ? player.clientInformation().language() : null;
		return langOf(profile, clientLocale);
	}

	public static boolean isEn(Lang lang) {
		return lang == Lang.EN;
	}

	public static boolean isEn(ServerPlayer player) {
		return langOf(player) == Lang.EN;
	}

	public static String pick(Lang lang, String fr, String en) {
		return (lang == Lang.EN) ? en : fr;
	}

	public static String pick(ServerPlayer player, String fr, String en) {
		return pick(langOf(player), fr, en);
	}

	public static void sendChat(ServerPlayer player, String fr, String en) {
		if (player != null) {
			ModUtil.sendChat(player, pick(player, fr, en));
		}
	}

	public static void sendActionBar(ServerPlayer player, String fr, String en) {
		if (player != null) {
			ModUtil.sendActionBar(player, pick(player, fr, en));
		}
	}

	/**
	 * Broadcasts a message to every online player in their own preferred/client language (FR or EN),
	 * and logs it once to the server console in defaultLang().
	 */
	public static void broadcast(MinecraftServer server, String fr, String en) {
		if (server == null) {
			return;
		}
		String consoleLine = pick(defaultLang(), fr, en);
		PvpFactionMod.LOGGER.info(stripFormatting(consoleLine));
		for (ServerPlayer online : server.getPlayerList().getPlayers()) {
			ModUtil.sendChat(online, pick(online, fr, en));
		}
	}

	public static void broadcast(MinecraftServer server, Function<Lang, String> messageByLang) {
		if (server == null || messageByLang == null) {
			return;
		}
		String fr = messageByLang.apply(Lang.FR);
		String en = messageByLang.apply(Lang.EN);
		broadcast(server, fr, en);
	}

	public static void broadcastToFaction(Faction faction, MinecraftServer server, String fr, String en) {
		if (faction == null || server == null) {
			return;
		}
		for (UUID memberUuid : faction.getMembers().keySet()) {
			ServerPlayer online = server.getPlayerList().getPlayer(memberUuid);
			if (online != null) {
				ModUtil.sendChat(online, pick(online, fr, en));
			}
		}
	}

	private static String stripFormatting(String s) {
		if (s == null) return "";
		return s.replaceAll("§[0-9a-fk-orA-FK-OR]", "");
	}
}
