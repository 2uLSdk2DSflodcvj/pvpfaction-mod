package fr.pvpfaction.model;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public class Faction {
	private final String id;
	private String name;
	private UUID leaderUuid;
	private double balance;
	private boolean officerCanWithdraw;
	private LocationData home;
	private LocationData home2;
	private String bankBase64;
	private String bankTab2Base64;
	private long createdAtEpochMs;

	// === 8 Paid Faction Upgrades & Customization ===
	private String colorCode = "§f";
	private boolean unlockedColor = false;
	private int memberCapTier = 0;      // 0->6, 1->10, 2->15, 3->20
	private int bankTier = 0;           // 0->27 slots, 1->54 slots, 2->108 slots (2 tabs)
	private int sellBonusTier = 0;      // 0->0%, 1->+2%, 2->+4%, 3->+6%
	private int claimDefenseTier = 0;   // 0->0%, 1->+25%, 2->+50% forceunclaim cost
	private int powerRegenTier = 0;     // 0->5m (300s), 1->4m (240s), 2->3m (180s)
	private boolean unlockedHome2 = false;
	private int territoryBuffTier = 0;  // 0->none, 1->Haste I, 2->Haste I + Speed I

	private final Map<UUID, FactionRole> members = new LinkedHashMap<>();

	public Faction(String id, String name, UUID leaderUuid, boolean officerCanWithdraw, long createdAtEpochMs) {
		this.id = id;
		this.name = name;
		this.leaderUuid = leaderUuid;
		this.balance = 0.0;
		this.officerCanWithdraw = officerCanWithdraw;
		this.bankBase64 = "";
		this.bankTab2Base64 = "";
		this.createdAtEpochMs = createdAtEpochMs;
		this.members.put(leaderUuid, FactionRole.LEADER);
	}

	public String getId() {
		return id;
	}

	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}

	public UUID getLeaderUuid() {
		return leaderUuid;
	}

	public void setLeaderUuid(UUID leaderUuid) {
		this.leaderUuid = leaderUuid;
	}

	public double getBalance() {
		return balance;
	}

	public void setBalance(double balance) {
		this.balance = Math.max(0.0, balance);
	}

	public void deposit(double amount) {
		if (amount > 0) {
			this.balance += amount;
		}
	}

	public boolean withdraw(double amount) {
		if (amount < 0 || this.balance + 1e-6 < amount) {
			return false;
		}
		this.balance = Math.max(0.0, this.balance - amount);
		return true;
	}

	public boolean isOfficerCanWithdraw() {
		return officerCanWithdraw;
	}

	public void setOfficerCanWithdraw(boolean officerCanWithdraw) {
		this.officerCanWithdraw = officerCanWithdraw;
	}

	public LocationData getHome() {
		return home;
	}

	public void setHome(LocationData home) {
		this.home = home;
	}

	public LocationData getHome2() {
		return home2;
	}

	public void setHome2(LocationData home2) {
		this.home2 = home2;
	}

	public String getBankBase64() {
		return bankBase64 != null ? bankBase64 : "";
	}

	public void setBankBase64(String bankBase64) {
		this.bankBase64 = bankBase64 != null ? bankBase64 : "";
	}

	public String getBankTab2Base64() {
		return bankTab2Base64 != null ? bankTab2Base64 : "";
	}

	public void setBankTab2Base64(String bankTab2Base64) {
		this.bankTab2Base64 = bankTab2Base64 != null ? bankTab2Base64 : "";
	}

	public long getCreatedAtEpochMs() {
		return createdAtEpochMs;
	}

	public Map<UUID, FactionRole> getMembers() {
		return members;
	}

	public FactionRole getRole(UUID playerUuid) {
		return members.get(playerUuid);
	}

	// === Upgrades Getters / Setters / Computed Values ===

	public String getColorCode() {
		return (colorCode != null && colorCode.length() == 2 && colorCode.charAt(0) == '§') ? colorCode : "§f";
	}

	public void setColorCode(String colorCode) {
		this.colorCode = (colorCode != null && colorCode.length() == 2 && colorCode.charAt(0) == '§') ? colorCode : "§f";
	}

	public boolean isUnlockedColor() {
		return unlockedColor;
	}

	public void setUnlockedColor(boolean unlockedColor) {
		this.unlockedColor = unlockedColor;
	}

	public int getMemberCapTier() {
		return memberCapTier;
	}

	public void setMemberCapTier(int memberCapTier) {
		this.memberCapTier = Math.max(0, Math.min(3, memberCapTier));
	}

	public int getMaxMembersAllowed() {
		return switch (memberCapTier) {
			case 1 -> 10;
			case 2 -> 15;
			case 3 -> 20;
			default -> 6;
		};
	}

	public int getBankTier() {
		return bankTier;
	}

	public void setBankTier(int bankTier) {
		this.bankTier = Math.max(0, Math.min(2, bankTier));
	}

	public int getTotalBankSlots() {
		return switch (bankTier) {
			case 1 -> 54;
			case 2 -> 108;
			default -> 27;
		};
	}

	public int getSellBonusTier() {
		return sellBonusTier;
	}

	public void setSellBonusTier(int sellBonusTier) {
		this.sellBonusTier = Math.max(0, Math.min(3, sellBonusTier));
	}

	public double getCollectiveSellBonusRatio() {
		return switch (sellBonusTier) {
			case 1 -> 0.02;
			case 2 -> 0.04;
			case 3 -> 0.06;
			default -> 0.0;
		};
	}

	public int getClaimDefenseTier() {
		return claimDefenseTier;
	}

	public void setClaimDefenseTier(int claimDefenseTier) {
		this.claimDefenseTier = Math.max(0, Math.min(2, claimDefenseTier));
	}

	public double getClaimDefenseExtraCostRatio() {
		return switch (claimDefenseTier) {
			case 1 -> 0.25;
			case 2 -> 0.50;
			default -> 0.0;
		};
	}

	public int getPowerRegenTier() {
		return powerRegenTier;
	}

	public void setPowerRegenTier(int powerRegenTier) {
		this.powerRegenTier = Math.max(0, Math.min(2, powerRegenTier));
	}

	public int getPowerRegenIntervalSeconds(int defaultSeconds) {
		return switch (powerRegenTier) {
			case 1 -> Math.min(defaultSeconds, 240);
			case 2 -> Math.min(defaultSeconds, 180);
			default -> defaultSeconds;
		};
	}

	public boolean isUnlockedHome2() {
		return unlockedHome2;
	}

	public void setUnlockedHome2(boolean unlockedHome2) {
		this.unlockedHome2 = unlockedHome2;
	}

	public int getTerritoryBuffTier() {
		return territoryBuffTier;
	}

	public void setTerritoryBuffTier(int territoryBuffTier) {
		this.territoryBuffTier = Math.max(0, Math.min(2, territoryBuffTier));
	}
}
