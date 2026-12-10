package fr.pvpfaction.manager;

import fr.pvpfaction.ModContext;
import fr.pvpfaction.model.PlayerProfile;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class PlayerManager {
	private final ModContext ctx;
	private final Map<UUID, PlayerProfile> profiles = new ConcurrentHashMap<>();

	public PlayerManager(ModContext ctx, Map<UUID, PlayerProfile> initial) {
		this.ctx = ctx;
		this.profiles.putAll(initial);
	}

	public PlayerProfile getOrCreate(ServerPlayer player) {
		return profiles.compute(player.getUUID(), (uuid, existing) -> {
			if (existing == null) {
				PlayerProfile created = new PlayerProfile(
					uuid,
					player.getScoreboardName(),
					ctx.config().startingGlory,
					ctx.config().playerStartingPower
				);
				ctx.db().savePlayer(created);
				return created;
			}
			if (!existing.getName().equals(player.getScoreboardName())) {
				existing.setName(player.getScoreboardName());
				ctx.db().savePlayer(existing);
			}
			return existing;
		});
	}

	/**
	 * Régénère +1 de Power toutes les 5 minutes (ou 4 min / 3 min selon l'amélioration de faction)
	 * passées en ligne jusqu'au maximum (10/10).
	 */
	public void tickOnlinePowerRegeneration(net.minecraft.server.MinecraftServer server) {
		int defaultSeconds = ctx.config().powerRegenIntervalSeconds;
		int maxPower = ctx.config().playerMaxPower;
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			PlayerProfile profile = getOrCreate(player);
			if (profile.getPower() >= maxPower) {
				profile.setOnlinePowerRegenTicks(0);
				continue;
			}
			var faction = ctx.factions().getPlayerFaction(player.getUUID());
			int playerSeconds = faction != null
				? faction.getPowerRegenIntervalSeconds(defaultSeconds)
				: defaultSeconds;
			int intervalTicks = Math.max(20, playerSeconds * 20);

			int nextTicks = profile.getOnlinePowerRegenTicks() + 1;
			if (nextTicks >= intervalTicks) {
				profile.setOnlinePowerRegenTicks(0);
				profile.addPower(ctx.config().powerRegenAmount, maxPower);
				ctx.db().savePlayer(profile);
				fr.pvpfaction.i18n.I18n.sendActionBar(player,
					"§b⚡ +1 Power régénéré (§f" + profile.getPower() + " / " + maxPower + "§b)",
					"§b⚡ +1 Power regenerated (§f" + profile.getPower() + " / " + maxPower + "§b)");
			} else {
				profile.setOnlinePowerRegenTicks(nextTicks);
			}
		}
	}

	public PlayerProfile getByUuid(UUID uuid) {
		return profiles.get(uuid);
	}

	public PlayerProfile getIfLoaded(UUID uuid) {
		return profiles.get(uuid);
	}

	public PlayerProfile findByName(String name) {
		if (name == null) {
			return null;
		}
		for (PlayerProfile p : profiles.values()) {
			if (p.getName().equalsIgnoreCase(name.trim())) {
				return p;
			}
		}
		return null;
	}

	public List<PlayerProfile> getTopByBalance() {
		List<PlayerProfile> list = new ArrayList<>(profiles.values());
		list.sort(Comparator.comparingDouble(PlayerProfile::getBalance).reversed().thenComparing(PlayerProfile::getName));
		return list;
	}

	public List<PlayerProfile> getTopByGlory() {
		List<PlayerProfile> list = new ArrayList<>(profiles.values());
		list.sort(Comparator.comparingInt(PlayerProfile::getGlory).reversed().thenComparing(PlayerProfile::getName));
		return list;
	}

	/**
	 * Retourne la position 1-indexée (1 = plus riche) du joueur dans le classement richesse, ou -1 si introuvable.
	 */
	public int getWealthRank1Based(UUID playerUuid) {
		List<PlayerProfile> sorted = getTopByBalance();
		for (int i = 0; i < sorted.size(); i++) {
			if (sorted.get(i).getUuid().equals(playerUuid)) {
				return i + 1;
			}
		}
		return -1;
	}

	public int getGloryRank1Based(UUID playerUuid) {
		List<PlayerProfile> sorted = getTopByGlory();
		for (int i = 0; i < sorted.size(); i++) {
			if (sorted.get(i).getUuid().equals(playerUuid)) {
				return i + 1;
			}
		}
		return -1;
	}
}
