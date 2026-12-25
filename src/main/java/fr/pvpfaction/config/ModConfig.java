package fr.pvpfaction.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import fr.pvpfaction.model.Rank;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ModConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

	// 0. Language ("fr" or "en" fallback when player preference is AUTO and client locale is other)
	public String defaultLanguage = "fr";

	// 1. PvP 1.8, Sword Blocking & Enchanted Golden Apple
	public boolean disableAttackCooldown = true;
	public boolean enable18Knockback = true;
	public boolean enableFishingRodPvp = true;
	public boolean disableSweepAttack = true;
	public boolean enable18DamageAndArmor = true;
	public boolean enable18NaturalRegen = true;
	public boolean enable18SwordBlocking = true;
	public int enchantedGoldenAppleCooldownSeconds = 45;

	// Scoreboard & Power System
	public String scoreboardTitle = "§6§l⚔ PVP FACTION ⚔";
	public int playerStartingPower = 10;
	public int playerMaxPower = 10;
	public int powerLossPerDeath = 2;
	public int powerRegenAmount = 1;
	public int powerRegenIntervalSeconds = 300; // 5 minutes online = +1 Power
	public int claimsPerPowerPoint = 1;

	// 2. Combat Tag
	public int combatTagDurationSeconds = 30;
	public List<String> blockedCommandsInCombat = List.of(
		"spawn", "tpa", "tpaccept", "tpdeny", "tpahere",
		"home", "sethome", "delhome", "homes", "back",
		"f home", "f sethome", "f bank", "f forceunclaim",
		"ec", "bank", "trade", "sell", "duel", "bounty", "craft"
	);

	// 3. Teleport, Homes & /back
	public int tpaExpireSeconds = 60;
	public double warmupCancelMoveDistance = 1.0;
	public int backMaxSecondsAfterDeath = 600; // 10 minutes max after death (Philosophe)
	public boolean backConsumeOnUse = false;

	// 4. Duels
	public int duelRequestExpireSeconds = 60;
	public double minDuelBet = 0.0;

	// 5. Factions & Diplomacy
	public int maxFactionNameLength = 16;
	public int minFactionNameLength = 3;
	public long allianceLockHours = 168L; // 7 days (168 hours)
	public double enemyKillGloryBonusPercent = 15.0;
	public double enemyForceUnclaimDiscountPercent = 20.0;
	public boolean allowOfficerTreasuryWithdrawByDefault = false;

	// 6. Claims & Force Unclaim
	public double claimBasePrice = 500.0;
	public double claimIncrementPerChunk = 100.0;
	public double unclaimBaseRefundRatio = 0.50; // 50% of base price = 250$
	public double forceUnclaimBaseCost = 50_000.0;
	public int forceUnclaimLockMinutes = 15;
	public int claimsPerMember = 6;
	public int maxClaimsPerFaction = 120;

	// 7. Economy, Trade & Bounties
	public double minBountyAmount = 100.0;
	public int tradeRequestExpireSeconds = 60;
	public Map<String, Double> sellPrices = createDefaultSellPrices();

	// 8. Glory (Elo), PvP Steal & Killstreaks
	public int startingGlory = 1000;
	public double eloKFactor = 32.0;
	public int enderDragonKillGlory = 150;
	public int witherKillGlory = 75;
	public double maxTop10WealthGloryBonusPercent = 30.0;
	public int pveDeathMinGloryLoss = 15;
	public double pveDeathPercentGloryLoss = 2.0;
	public double pvpKillMoneyStealRatio = 0.05; // 5% stolen on open PvP kill
	public int killstreakStartThreshold = 3;
	public double killstreakGloryBonusPercent = 10.0; // +10% Glory on subsequent kills while streak >= 3
	public double autoBounty3Kills = 1_000.0;
	public double autoBounty5Kills = 2_500.0;
	public double autoBounty7PlusKills = 5_000.0;

	// 12. Wilderness Base Tracking (Smuggler, Raider Compass & TP Tracker Potions)
	public int smugglerMinVillagersRequired = 8; // 8 villagers minimum within 64 blocks
	public double smugglerVillageCheckRadius = 64.0;
	public int raiderCompassCooldownSeconds = 60;
	public double raiderCompassScanRadiusBlocks = 250.0;
	public int raiderCompassPointDurationSeconds = 30;
	public int raiderCompassMinContainers = 5;
	public int tpAnomalyDurationSeconds = 60;

	// 13. Endgame Tools (Tungsten 3x3 Pickaxe)
	public boolean tungstenPickaxe3x3Enabled = true;
	public boolean tungstenPickaxeSneakPrecision1x1 = true;

	// 9. Ranks
	public int eatCommandCooldownSeconds = 300; // 5 minutes
	public double nearCommandRadius = 100.0;
	public Map<String, RankSettings> ranks = createDefaultRanks();

	public static class RankSettings {
		public double price;
		public int maxHomes;
		public int teleportWarmupSeconds;
		public double sellBonusRatio;

		public RankSettings() {
		}

		public RankSettings(double price, int maxHomes, int teleportWarmupSeconds, double sellBonusRatio) {
			this.price = price;
			this.maxHomes = maxHomes;
			this.teleportWarmupSeconds = teleportWarmupSeconds;
			this.sellBonusRatio = sellBonusRatio;
		}
	}

	public RankSettings getRankSettings(Rank rank) {
		RankSettings s = ranks != null ? ranks.get(rank.name()) : null;
		if (s != null) {
			return s;
		}
		return new RankSettings(
			rank.getDefaultPrice(),
			rank.getDefaultMaxHomes(),
			rank.getDefaultTeleportWarmupSeconds(),
			rank.getDefaultSellBonus()
		);
	}

	private static Map<String, RankSettings> createDefaultRanks() {
		Map<String, RankSettings> map = new LinkedHashMap<>();
		for (Rank r : Rank.values()) {
			map.put(r.name(), new RankSettings(
				r.getDefaultPrice(),
				r.getDefaultMaxHomes(),
				r.getDefaultTeleportWarmupSeconds(),
				r.getDefaultSellBonus()
			));
		}
		return map;
	}

	private static Map<String, Double> createDefaultSellPrices() {
		Map<String, Double> prices = new LinkedHashMap<>();
		// Minerals & Ores
		prices.put("minecraft:coal", 4.0);
		prices.put("minecraft:coal_block", 36.0);
		prices.put("minecraft:charcoal", 3.0);
		prices.put("minecraft:raw_copper", 3.0);
		prices.put("minecraft:copper_ingot", 4.0);
		prices.put("minecraft:copper_block", 36.0);
		prices.put("minecraft:raw_iron", 8.0);
		prices.put("minecraft:iron_ingot", 12.0);
		prices.put("minecraft:iron_block", 108.0);
		prices.put("minecraft:raw_gold", 15.0);
		prices.put("minecraft:gold_ingot", 22.0);
		prices.put("minecraft:gold_block", 198.0);
		prices.put("minecraft:redstone", 3.0);
		prices.put("minecraft:redstone_block", 27.0);
		prices.put("minecraft:lapis_lazuli", 4.0);
		prices.put("minecraft:lapis_block", 36.0);
		prices.put("minecraft:quartz", 5.0);
		prices.put("minecraft:amethyst_shard", 6.0);
		prices.put("minecraft:diamond", 75.0);
		prices.put("minecraft:diamond_block", 675.0);
		prices.put("minecraft:emerald", 60.0);
		prices.put("minecraft:emerald_block", 540.0);
		prices.put("minecraft:ancient_debris", 250.0);
		prices.put("minecraft:netherite_scrap", 275.0);
		prices.put("minecraft:netherite_ingot", 1200.0);
		prices.put("minecraft:netherite_block", 10800.0);

		// Endgame Ores (Platine, Titane, Tungstène)
		prices.put("pvpfaction:raw_platinum", 250.0);
		prices.put("pvpfaction:platinum_ingot", 350.0);
		prices.put("pvpfaction:platinum_block", 3150.0);
		prices.put("pvpfaction:raw_titanium", 550.0);
		prices.put("pvpfaction:titanium_ingot", 750.0);
		prices.put("pvpfaction:titanium_block", 6750.0);
		prices.put("pvpfaction:raw_tungsten", 1100.0);
		prices.put("pvpfaction:tungsten_ingot", 1500.0);
		prices.put("pvpfaction:tungsten_block", 13500.0);

		// Agriculture & Farming
		prices.put("minecraft:wheat", 2.5);
		prices.put("minecraft:hay_block", 22.5);
		prices.put("minecraft:carrot", 2.0);
		prices.put("minecraft:potato", 2.0);
		prices.put("minecraft:baked_potato", 3.0);
		prices.put("minecraft:beetroot", 2.0);
		prices.put("minecraft:melon_slice", 1.0);
		prices.put("minecraft:melon", 9.0);
		prices.put("minecraft:pumpkin", 6.0);
		prices.put("minecraft:sugar_cane", 2.0);
		prices.put("minecraft:cactus", 2.0);
		prices.put("minecraft:bamboo", 0.5);
		prices.put("minecraft:cocoa_beans", 2.5);
		prices.put("minecraft:nether_wart", 4.0);
		prices.put("minecraft:sweet_berries", 1.5);
		prices.put("minecraft:glow_berries", 2.5);
		prices.put("minecraft:apple", 4.0);

		// Mob Drops
		prices.put("minecraft:rotten_flesh", 1.5);
		prices.put("minecraft:bone", 2.5);
		prices.put("minecraft:string", 2.5);
		prices.put("minecraft:spider_eye", 3.0);
		prices.put("minecraft:gunpowder", 6.0);
		prices.put("minecraft:ender_pearl", 15.0);
		prices.put("minecraft:blaze_rod", 18.0);
		prices.put("minecraft:ghast_tear", 35.0);
		prices.put("minecraft:slime_ball", 8.0);
		prices.put("minecraft:magma_cream", 10.0);
		prices.put("minecraft:leather", 5.0);
		prices.put("minecraft:feather", 2.0);
		prices.put("minecraft:Arrow".toLowerCase(), 1.0);
		prices.put("minecraft:prismarine_shard", 5.0);
		prices.put("minecraft:prismarine_crystals", 8.0);
		prices.put("minecraft:phantom_membrane", 15.0);
		prices.put("minecraft:shulker_shell", 80.0);
		prices.put("minecraft:nether_star", 2500.0);

		// Wood & Building Blocks
		prices.put("minecraft:oak_log", 2.0);
		prices.put("minecraft:spruce_log", 2.0);
		prices.put("minecraft:birch_log", 2.0);
		prices.put("minecraft:jungle_log", 2.0);
		prices.put("minecraft:acacia_log", 2.0);
		prices.put("minecraft:dark_oak_log", 2.0);
		prices.put("minecraft:mangrove_log", 2.0);
		prices.put("minecraft:cherry_log", 2.0);
		prices.put("minecraft:crimson_stem", 2.5);
		prices.put("minecraft:warped_stem", 2.5);
		prices.put("minecraft:cobblestone", 0.25);
		prices.put("minecraft:stone", 0.5);
		prices.put("minecraft:deepslate", 0.5);
		prices.put("minecraft:obsidian", 15.0);
		prices.put("minecraft:crying_obsidian", 25.0);
		prices.put("minecraft:netherrack", 0.1);
		prices.put("minecraft:end_stone", 1.0);
		prices.put("minecraft:glowstone", 8.0);
		prices.put("minecraft:sand", 0.5);
		prices.put("minecraft:gravel", 0.5);
		prices.put("minecraft:clay_ball", 1.5);
		return prices;
	}

	public static ModConfig load(Path configFile) {
		if (Files.exists(configFile)) {
			try (Reader reader = Files.newBufferedReader(configFile, StandardCharsets.UTF_8)) {
				ModConfig loaded = GSON.fromJson(reader, ModConfig.class);
				if (loaded != null) {
					if (loaded.sellPrices == null) {
						loaded.sellPrices = createDefaultSellPrices();
					} else {
						createDefaultSellPrices().forEach(loaded.sellPrices::putIfAbsent);
					}
					if (loaded.ranks == null) {
						loaded.ranks = createDefaultRanks();
					}
					if (loaded.smugglerMinVillagersRequired > 8) {
						loaded.smugglerMinVillagersRequired = 8;
					}
					if (loaded.defaultLanguage == null || loaded.defaultLanguage.isBlank()) {
						loaded.defaultLanguage = "fr";
					}
					if (loaded.blockedCommandsInCombat == null) {
						loaded.blockedCommandsInCombat = new ModConfig().blockedCommandsInCombat;
					} else if (loaded.blockedCommandsInCombat.stream().noneMatch(cmd -> "back".equalsIgnoreCase(cmd.trim()))) {
						List<String> updatedBlocked = new ArrayList<>(loaded.blockedCommandsInCombat);
						updatedBlocked.add("back");
						loaded.blockedCommandsInCombat = updatedBlocked;
					}
					if (loaded.backMaxSecondsAfterDeath <= 0) {
						loaded.backMaxSecondsAfterDeath = 600;
					}
					loaded.save(configFile);
					return loaded;
				}
			} catch (Exception e) {
				e.printStackTrace();
			}
		}
		ModConfig fresh = new ModConfig();
		fresh.save(configFile);
		return fresh;
	}

	public void save(Path configFile) {
		try {
			Files.createDirectories(configFile.getParent());
			try (Writer writer = Files.newBufferedWriter(configFile, StandardCharsets.UTF_8)) {
				GSON.toJson(this, writer);
			}
		} catch (IOException e) {
			e.printStackTrace();
		}
	}
}
