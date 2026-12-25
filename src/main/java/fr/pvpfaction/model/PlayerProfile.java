package fr.pvpfaction.model;

import fr.pvpfaction.i18n.LangPreference;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public class PlayerProfile {
	private final UUID uuid;
	private String name;
	private double balance;
	private int glory;
	private int power;
	private boolean scoreboardEnabled;
	private LangPreference langPreference = LangPreference.AUTO;
	private int onlinePowerRegenTicks;
	private int kills;
	private int deaths;
	private int killstreak;
	private Rank rank;
	private String personalBankBase64;
	private long lastEatEpochMs;
	private long lastEgaEpochMs;
	private LocationData lastDeathLocation;
	private long lastDeathEpochMs;
	private final Map<String, LocationData> homes = new LinkedHashMap<>();

	public PlayerProfile(UUID uuid, String name, int startingGlory) {
		this(uuid, name, startingGlory, 10);
	}

	public PlayerProfile(UUID uuid, String name, int startingGlory, int startingPower) {
		this.uuid = uuid;
		this.name = name;
		this.balance = 0.0;
		this.glory = startingGlory;
		this.power = startingPower;
		this.scoreboardEnabled = true;
		this.onlinePowerRegenTicks = 0;
		this.kills = 0;
		this.deaths = 0;
		this.killstreak = 0;
		this.rank = Rank.ESCLAVE;
		this.personalBankBase64 = "";
		this.lastEatEpochMs = 0L;
		this.lastEgaEpochMs = 0L;
	}

	public UUID getUuid() {
		return uuid;
	}

	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}

	public double getBalance() {
		return balance;
	}

	public void setBalance(double balance) {
		this.balance = Math.max(0.0, balance);
	}

	public void addBalance(double amount) {
		if (amount > 0) {
			this.balance += amount;
		}
	}

	public boolean withdrawBalance(double amount) {
		if (amount < 0 || this.balance + 1e-6 < amount) {
			return false;
		}
		this.balance = Math.max(0.0, this.balance - amount);
		return true;
	}

	public int getGlory() {
		return glory;
	}

	public void setGlory(int glory) {
		this.glory = Math.max(0, glory);
	}

	public void addGlory(int delta) {
		this.glory = Math.max(0, this.glory + delta);
	}

	public int getPower() {
		return power;
	}

	public void setPower(int power, int maxPower) {
		this.power = Math.max(0, Math.min(maxPower, power));
	}

	public void addPower(int delta, int maxPower) {
		this.power = Math.max(0, Math.min(maxPower, this.power + delta));
	}

	public boolean isScoreboardEnabled() {
		return scoreboardEnabled;
	}

	public void setScoreboardEnabled(boolean scoreboardEnabled) {
		this.scoreboardEnabled = scoreboardEnabled;
	}

	public LangPreference getLangPreference() {
		return langPreference != null ? langPreference : LangPreference.AUTO;
	}

	public void setLangPreference(LangPreference langPreference) {
		this.langPreference = langPreference != null ? langPreference : LangPreference.AUTO;
	}

	public int getOnlinePowerRegenTicks() {
		return onlinePowerRegenTicks;
	}

	public void setOnlinePowerRegenTicks(int onlinePowerRegenTicks) {
		this.onlinePowerRegenTicks = Math.max(0, onlinePowerRegenTicks);
	}

	public int getKills() {
		return kills;
	}

	public void setKills(int kills) {
		this.kills = Math.max(0, kills);
	}

	public void incrementKills() {
		this.kills++;
	}

	public int getDeaths() {
		return deaths;
	}

	public void setDeaths(int deaths) {
		this.deaths = Math.max(0, deaths);
	}

	public void incrementDeaths() {
		this.deaths++;
	}

	public int getKillstreak() {
		return killstreak;
	}

	public void setKillstreak(int killstreak) {
		this.killstreak = Math.max(0, killstreak);
	}

	public int incrementKillstreak() {
		this.killstreak++;
		return this.killstreak;
	}

	public void resetKillstreak() {
		this.killstreak = 0;
	}

	public double getKdRatio() {
		return deaths == 0 ? kills : (double) kills / (double) deaths;
	}

	public Rank getRank() {
		return rank;
	}

	public void setRank(Rank rank) {
		this.rank = rank != null ? rank : Rank.ESCLAVE;
	}

	public String getPersonalBankBase64() {
		return personalBankBase64 != null ? personalBankBase64 : "";
	}

	public void setPersonalBankBase64(String personalBankBase64) {
		this.personalBankBase64 = personalBankBase64 != null ? personalBankBase64 : "";
	}

	public long getLastEatEpochMs() {
		return lastEatEpochMs;
	}

	public void setLastEatEpochMs(long lastEatEpochMs) {
		this.lastEatEpochMs = lastEatEpochMs;
	}

	public long getLastEgaEpochMs() {
		return lastEgaEpochMs;
	}

	public void setLastEgaEpochMs(long lastEgaEpochMs) {
		this.lastEgaEpochMs = lastEgaEpochMs;
	}

	public LocationData getLastDeathLocation() {
		return lastDeathLocation;
	}

	public void setLastDeathLocation(LocationData lastDeathLocation) {
		this.lastDeathLocation = lastDeathLocation;
	}

	public long getLastDeathEpochMs() {
		return lastDeathEpochMs;
	}

	public void setLastDeathEpochMs(long lastDeathEpochMs) {
		this.lastDeathEpochMs = Math.max(0L, lastDeathEpochMs);
	}

	public void recordDeath(LocationData location, long epochMs) {
		this.lastDeathLocation = location;
		this.lastDeathEpochMs = Math.max(0L, epochMs);
	}

	public void clearLastDeath() {
		this.lastDeathLocation = null;
		this.lastDeathEpochMs = 0L;
	}

	public boolean isBackAvailable(long nowMs, int maxSecondsAfterDeath) {
		if (lastDeathLocation == null || lastDeathEpochMs <= 0L || maxSecondsAfterDeath <= 0) {
			return false;
		}
		return (nowMs - lastDeathEpochMs) <= (maxSecondsAfterDeath * 1000L);
	}

	public int getRemainingBackSeconds(long nowMs, int maxSecondsAfterDeath) {
		if (!isBackAvailable(nowMs, maxSecondsAfterDeath)) {
			return 0;
		}
		long remMs = (lastDeathEpochMs + maxSecondsAfterDeath * 1000L) - nowMs;
		return remMs <= 0L ? 0 : (int) Math.ceil(remMs / 1000.0);
	}

	public Map<String, LocationData> getHomes() {
		return homes;
	}
}
