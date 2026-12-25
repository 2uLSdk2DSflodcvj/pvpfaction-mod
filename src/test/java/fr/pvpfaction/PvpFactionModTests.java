package fr.pvpfaction;

import fr.pvpfaction.config.ModConfig;
import fr.pvpfaction.i18n.I18n;
import fr.pvpfaction.i18n.Lang;
import fr.pvpfaction.i18n.LangPreference;
import fr.pvpfaction.logic.ChatFormatHelper;
import fr.pvpfaction.logic.ClaimPricing;
import fr.pvpfaction.logic.Combat18Helper;
import fr.pvpfaction.logic.EloCalculator;
import fr.pvpfaction.logic.TrackingItems;
import fr.pvpfaction.logic.TungstenPickaxe3x3Helper;
import fr.pvpfaction.model.AdminRegion;
import fr.pvpfaction.model.BountyEntry;
import fr.pvpfaction.model.ClaimEntry;
import fr.pvpfaction.model.ClaimKey;
import fr.pvpfaction.model.Faction;
import fr.pvpfaction.model.FactionRelation;
import fr.pvpfaction.model.FactionRole;
import fr.pvpfaction.model.FactionUpgrade;
import fr.pvpfaction.model.LocationData;
import fr.pvpfaction.model.PlayerProfile;
import fr.pvpfaction.model.Rank;
import fr.pvpfaction.model.RelationType;
import fr.pvpfaction.model.ZoneType;
import fr.pvpfaction.storage.DatabaseManager;
import fr.pvpfaction.updater.ModUpdaterCore;
import fr.pvpfaction.updater.RemoteVersionInfo;
import fr.pvpfaction.updater.UpdaterConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class PvpFactionModTests {

	@Test
	void test18ArmorReduction() {
		// Full Diamond (20 armor points) = 80% reduction -> 20% remaining damage
		assertEquals(2.0F, Combat18Helper.calculate18ArmorAfterAbsorb(10.0F, 20.0F), 0.001F);
		// No armor = 100% damage
		assertEquals(10.0F, Combat18Helper.calculate18ArmorAfterAbsorb(10.0F, 0.0F), 0.001F);
		// Half armor (10 points) = 40% reduction -> 60% remaining
		assertEquals(6.0F, Combat18Helper.calculate18ArmorAfterAbsorb(10.0F, 10.0F), 0.001F);
	}

	@Test
	void testClaimPricingAndForceUnclaim() {
		ModConfig cfg = new ModConfig();
		assertEquals(500.0, ClaimPricing.calculateNextClaimPrice(0, cfg), 0.001);
		assertEquals(600.0, ClaimPricing.calculateNextClaimPrice(1, cfg), 0.001);
		assertEquals(700.0, ClaimPricing.calculateNextClaimPrice(2, cfg), 0.001);
		assertEquals(250.0, ClaimPricing.calculateUnclaimRefund(cfg), 0.001);

		assertEquals(50_000.0, ClaimPricing.calculateForceUnclaimCost(false, cfg), 0.001);
		assertEquals(40_000.0, ClaimPricing.calculateForceUnclaimCost(true, cfg), 0.001);

		assertEquals(18, ClaimPricing.calculateMaxClaims(3, cfg));
		assertEquals(120, ClaimPricing.calculateMaxClaims(25, cfg));

		// New Power-based max claims (e.g. 64 Power -> 64 max claims, capped at maxClaimsPerFaction)
		assertEquals(64, ClaimPricing.calculateMaxClaimsFromPower(64, cfg));
		assertEquals(10, ClaimPricing.calculateMaxClaimsFromPower(10, cfg));
		assertEquals(120, ClaimPricing.calculateMaxClaimsFromPower(200, cfg));
	}

	@Test
	void testPlayerPowerLifecycle() {
		ModConfig cfg = new ModConfig();
		PlayerProfile p = new PlayerProfile(UUID.randomUUID(), "TestPvP", cfg.startingGlory, cfg.playerStartingPower);
		assertEquals(10, p.getPower());
		assertTrue(p.isScoreboardEnabled());
		assertEquals(LangPreference.AUTO, p.getLangPreference());

		// Lose 2 Power per death, never below 0
		p.addPower(-cfg.powerLossPerDeath, cfg.playerMaxPower);
		assertEquals(8, p.getPower());
		p.addPower(-20, cfg.playerMaxPower);
		assertEquals(0, p.getPower());

		// Regen +1 Power up to maxPower (10)
		p.addPower(cfg.powerRegenAmount, cfg.playerMaxPower);
		assertEquals(1, p.getPower());
		p.addPower(50, cfg.playerMaxPower);
		assertEquals(10, p.getPower());

		// Killstreaks increment & reset on death
		assertEquals(1, p.incrementKillstreak());
		assertEquals(2, p.incrementKillstreak());
		assertEquals(3, p.incrementKillstreak());
		p.resetKillstreak();
		assertEquals(0, p.getKillstreak());
	}

	@Test
	void testWildernessTrackingBearingsAndSignalsFrAndEn() {
		// Geographic bearings: North (-Z) = 0°, East (+X) = 90°, South (+Z) = 180°, West (-X) = 270°
		int north = TrackingItems.computeCompassBearingDegrees(0, 0, 0, -100);
		assertEquals(0, north);
		assertEquals("Nord", TrackingItems.cardinalFromBearing(north));
		assertEquals("North", TrackingItems.cardinalFromBearing(north, Lang.EN));

		int east = TrackingItems.computeCompassBearingDegrees(0, 0, 100, 0);
		assertEquals(90, east);
		assertEquals("Est", TrackingItems.cardinalFromBearing(east));
		assertEquals("East", TrackingItems.cardinalFromBearing(east, Lang.EN));

		int southWest = TrackingItems.computeCompassBearingDegrees(0, 0, -100, 100);
		assertEquals(225, southWest);
		assertEquals("Sud-Ouest", TrackingItems.cardinalFromBearing(southWest));
		assertEquals("South-West", TrackingItems.cardinalFromBearing(southWest, Lang.EN));

		// Container signal tiers (FR & EN)
		assertNull(TrackingItems.classifyContainerSignal(0));
		assertNull(TrackingItems.classifyContainerSignal(4, Lang.EN));
		assertEquals("§eSignal faible", TrackingItems.classifyContainerSignal(5));
		assertEquals("§eWeak signal", TrackingItems.classifyContainerSignal(5, Lang.EN));
		assertEquals("§eSignal faible", TrackingItems.classifyContainerSignal(14));
		assertEquals("§6Signal moyen", TrackingItems.classifyContainerSignal(15));
		assertEquals("§6Medium signal", TrackingItems.classifyContainerSignal(15, Lang.EN));
		assertEquals("§6Signal moyen", TrackingItems.classifyContainerSignal(39));
		assertEquals("§c§lForte concentration de stockage", TrackingItems.classifyContainerSignal(40));
		assertEquals("§c§lHigh storage concentration", TrackingItems.classifyContainerSignal(40, Lang.EN));

		// Spatial Perception radii
		assertEquals(30, TrackingItems.TrackerPotionTier.radiusForAmplifier(0));
		assertEquals(45, TrackingItems.TrackerPotionTier.radiusForAmplifier(1));
		assertEquals(60, TrackingItems.TrackerPotionTier.radiusForAmplifier(2));
	}

	@Test
	void testEloGloryCalculations() {
		ModConfig cfg = new ModConfig();

		// Equal glory (1000 vs 1000), not top 10, not enemy -> base = 16
		EloCalculator.PvpGloryResult equal = EloCalculator.calculatePvpGlory(1000, 1000, 0, false, cfg);
		assertEquals(16, equal.baseTransfer());
		assertEquals(16, equal.killerGain());
		assertEquals(16, equal.victimLoss());

		// Killing higher-Glory Top #1 Richest (+30%) & Enemy Faction (+15%) & Active Killstreak (+10%)
		EloCalculator.PvpGloryResult underdog = EloCalculator.calculatePvpGlory(1000, 1400, 1, true, false, cfg);
		EloCalculator.PvpGloryResult underdogOnStreak = EloCalculator.calculatePvpGlory(1000, 1400, 1, true, true, cfg);
		assertTrue(underdog.baseTransfer() > equal.baseTransfer());
		assertTrue(underdog.killerGain() > underdog.baseTransfer());
		assertTrue(underdogOnStreak.killerGain() > underdog.killerGain());

		// Glory never drops below 0
		EloCalculator.PvpGloryResult lowVictim = EloCalculator.calculatePvpGlory(1000, 5, 0, false, cfg);
		assertEquals(5, lowVictim.victimLoss());

		// PvE death loss: max(15, 2%) and clamped at currentGlory
		assertEquals(20, EloCalculator.calculatePveDeathLoss(1000, cfg));
		assertEquals(15, EloCalculator.calculatePveDeathLoss(500, cfg));
		assertEquals(8, EloCalculator.calculatePveDeathLoss(8, cfg));
		assertEquals(0, EloCalculator.calculatePveDeathLoss(0, cfg));
	}

	@Test
	void testRanksAndRolesHierarchyAndBilingualNames() {
		assertEquals(Rank.PAYSAN, Rank.ESCLAVE.next());
		assertEquals(Rank.SOLDAT, Rank.PAYSAN.next());
		assertEquals(Rank.PHILOSOPHE, Rank.SOLDAT.next());
		assertNull(Rank.PHILOSOPHE.next());

		// Bilingual Rank labels & parsing
		assertEquals("Soldat", Rank.SOLDAT.getDisplayName(Lang.FR));
		assertEquals("Soldier", Rank.SOLDAT.getDisplayName(Lang.EN));
		assertEquals(Rank.ESCLAVE, Rank.fromString("Slave"));
		assertEquals(Rank.PAYSAN, Rank.fromString("Peasant"));
		assertEquals(Rank.SOLDAT, Rank.fromString("Soldier"));
		assertEquals(Rank.PHILOSOPHE, Rank.fromString("Philosopher"));

		// Bilingual Role labels & parsing
		assertEquals("Chef", FactionRole.LEADER.getDisplayName(Lang.FR));
		assertEquals("Leader", FactionRole.LEADER.getDisplayName(Lang.EN));
		assertEquals(FactionRole.RECRUIT, FactionRole.fromString("Recruit"));
		assertEquals(FactionRole.OFFICER, FactionRole.fromString("Officier"));
		assertEquals(FactionRole.LEADER, FactionRole.fromString("Chef"));

		// Bilingual ZoneType labels
		assertEquals("Zone Libre", ZoneType.WILDERNESS.getLabel(Lang.FR));
		assertEquals("Wilderness", ZoneType.WILDERNESS.getLabel(Lang.EN));
		assertEquals("Zone Sécurisée", ZoneType.SAFEZONE.getLabel(Lang.FR));
		assertEquals("SafeZone", ZoneType.SAFEZONE.getLabel(Lang.EN));

		assertFalse(FactionRole.RECRUIT.canBuildInClaim());
		assertFalse(FactionRole.RECRUIT.canAccessFactionBank());
		assertTrue(FactionRole.MEMBER.canBuildInClaim());
		assertTrue(FactionRole.MEMBER.canAccessFactionBank());
		assertFalse(FactionRole.MEMBER.canManageClaims());
		assertTrue(FactionRole.OFFICER.canManageClaims());
		assertTrue(FactionRole.LEADER.canManageClaims());
	}

	@Test
	void testBilingualI18nResolution() {
		assertEquals(Lang.FR, Lang.fromLocaleOrCode("fr_fr", Lang.EN));
		assertEquals(Lang.FR, Lang.fromLocaleOrCode("fr_ca", Lang.EN));
		assertEquals(Lang.EN, Lang.fromLocaleOrCode("en_us", Lang.FR));
		assertEquals(Lang.EN, Lang.fromLocaleOrCode("en_gb", Lang.FR));
		assertEquals(Lang.FR, Lang.fromLocaleOrCode("de_de", Lang.FR));
		assertEquals(Lang.EN, Lang.fromLocaleOrCode("es_es", Lang.EN));

		PlayerProfile autoPlayer = new PlayerProfile(UUID.randomUUID(), "Alex", 1000, 10);
		assertEquals(LangPreference.AUTO, autoPlayer.getLangPreference());
		// AUTO follows Minecraft client locale ("en_us" -> EN, "fr_fr" -> FR)
		assertEquals(Lang.EN, I18n.langOf(autoPlayer, "en_us"));
		assertEquals(Lang.FR, I18n.langOf(autoPlayer, "fr_fr"));

		// Explicit /lang en overrides French client
		autoPlayer.setLangPreference(LangPreference.EN);
		assertEquals(Lang.EN, I18n.langOf(autoPlayer, "fr_fr"));

		// Explicit /lang fr overrides English client
		autoPlayer.setLangPreference(LangPreference.FR);
		assertEquals(Lang.FR, I18n.langOf(autoPlayer, "en_us"));
	}

	@Test
	void testSqlitePersistenceEndToEnd(@TempDir Path tempDir) throws Exception {
		Path dbPath = tempDir.resolve("pvpfaction.db");
		UUID p1 = UUID.randomUUID();
		UUID p2 = UUID.randomUUID();

		try (DatabaseManager db = new DatabaseManager(dbPath)) {
			PlayerProfile prof1 = new PlayerProfile(p1, "Arthur", 1000, 10);
			prof1.setBalance(125_000.0);
			prof1.setGlory(1350);
			prof1.setPower(8, 10);
			prof1.setKillstreak(5);
			prof1.setScoreboardEnabled(false);
			prof1.setRank(Rank.PHILOSOPHE);
			prof1.setLangPreference(LangPreference.EN);
			db.savePlayer(prof1);
			db.saveHome(p1, "base", new LocationData("minecraft:overworld", 100.5, 64.0, -200.5, 90.0F, 0.0F));

			Faction f = new Faction("fac-1", "Spartiates", p1, false, 123456L);
			f.setBalance(4500.0);
			f.setUnlockedColor(true);
			f.setColorCode("§c");
			f.setMemberCapTier(2);
			f.setBankTier(2);
			f.setBankTab2Base64("dGVzdC10YWIy");
			f.setSellBonusTier(3);
			f.setClaimDefenseTier(2);
			f.setPowerRegenTier(1);
			f.setUnlockedHome2(true);
			f.setHome2(new LocationData("minecraft:overworld", -450.5, 72.0, 890.5, 45.0F, 0.0F));
			f.setTerritoryBuffTier(2);
			db.saveFaction(f);
			db.saveFactionMember(p1, "fac-1", FactionRole.LEADER);
			db.saveFactionMember(p2, "fac-1", FactionRole.RECRUIT);

			long lock7Days = System.currentTimeMillis() + 168L * 3_600_000L;
			db.saveRelation(new FactionRelation("fac-1", "fac-2", RelationType.ALLY, lock7Days));

			ClaimKey ck = new ClaimKey("minecraft:overworld", 4, -3);
			db.saveClaim(new ClaimEntry(ck, ZoneType.FACTION, "fac-1"));
			db.saveClaimLock(new ClaimKey("minecraft:overworld", 10, 10), System.currentTimeMillis() + 900_000L);

			db.insertAdminRegion(ZoneType.SAFEZONE, "minecraft:overworld", -50, 0, -50, 50, 255, 50);
			db.recordPvpKill(p1, p2, "fac-2", System.currentTimeMillis());
			db.saveBounty(new BountyEntry(p2, "CibleTest", 15_000.0, System.currentTimeMillis()));
			db.saveSpawn(new LocationData("minecraft:overworld", 0.5, 100.0, 0.5, 180.0F, 0.0F));
		}

		// Reload from fresh SQLite connection and verify everything persisted (including lang_pref)
		try (DatabaseManager db = new DatabaseManager(dbPath)) {
			Map<UUID, PlayerProfile> players = db.loadAllPlayers(1000, 10, 10);
			PlayerProfile loadedP1 = players.get(p1);
			assertNotNull(loadedP1);
			assertEquals(125_000.0, loadedP1.getBalance(), 0.001);
			assertEquals(1350, loadedP1.getGlory());
			assertEquals(8, loadedP1.getPower());
			assertEquals(5, loadedP1.getKillstreak());
			assertFalse(loadedP1.isScoreboardEnabled());
			assertEquals(Rank.PHILOSOPHE, loadedP1.getRank());
			assertEquals(LangPreference.EN, loadedP1.getLangPreference());
			assertTrue(loadedP1.getHomes().containsKey("base"));

			Map<String, Faction> factions = db.loadAllFactions();
			Faction loadedFac = factions.get("fac-1");
			assertNotNull(loadedFac);
			assertEquals("Spartiates", loadedFac.getName());
			assertEquals(4500.0, loadedFac.getBalance(), 0.001);
			assertTrue(loadedFac.isUnlockedColor());
			assertEquals("§c", loadedFac.getColorCode());
			assertEquals(2, loadedFac.getMemberCapTier());
			assertEquals(15, loadedFac.getMaxMembersAllowed());
			assertEquals(2, loadedFac.getBankTier());
			assertEquals(108, loadedFac.getTotalBankSlots());
			assertEquals("dGVzdC10YWIy", loadedFac.getBankTab2Base64());
			assertEquals(3, loadedFac.getSellBonusTier());
			assertEquals(0.06, loadedFac.getCollectiveSellBonusRatio(), 1e-6);
			assertEquals(2, loadedFac.getClaimDefenseTier());
			assertEquals(0.50, loadedFac.getClaimDefenseExtraCostRatio(), 1e-6);
			assertEquals(1, loadedFac.getPowerRegenTier());
			assertEquals(240, loadedFac.getPowerRegenIntervalSeconds(300));
			assertTrue(loadedFac.isUnlockedHome2());
			assertNotNull(loadedFac.getHome2());
			assertEquals(-450.5, loadedFac.getHome2().x(), 0.001);
			assertEquals(2, loadedFac.getTerritoryBuffTier());
			assertEquals(FactionRole.LEADER, loadedFac.getRole(p1));
			assertEquals(FactionRole.RECRUIT, loadedFac.getRole(p2));

			Map<String, FactionRelation> rels = db.loadRelations();
			assertEquals(RelationType.ALLY, rels.get(FactionRelation.pairKey("fac-1", "fac-2")).type());

			Map<ClaimKey, ClaimEntry> claims = db.loadClaims();
			assertEquals("fac-1", claims.get(new ClaimKey("minecraft:overworld", 4, -3)).factionId());
			assertEquals(1, db.loadClaimLocks().size());

			List<AdminRegion> regions = db.loadAdminRegions();
			assertEquals(1, regions.size());
			assertTrue(regions.getFirst().contains("minecraft:overworld", 0, 70, 0));

			Map<UUID, Set<String>> killedFacs = db.loadKillerToVictimFactions();
			assertTrue(killedFacs.get(p1).contains("fac-2"));

			Map<UUID, BountyEntry> bounties = db.loadBounties();
			assertEquals(15_000.0, bounties.get(p2).totalAmount(), 0.001);

			LocationData spawn = db.loadSpawn();
			assertNotNull(spawn);
			assertEquals(100.0, spawn.y(), 0.001);
		}
	}

	@Test
	void testStabilized18KnockbackPhysics() {
		ModConfig cfg = new ModConfig();
		assertEquals(8, cfg.smugglerMinVillagersRequired);

		// Base melee hit from stationary target along -X (resistScale = 1.0, dirX = 1.0, dirZ = 0.0)
		Vec3 baseHit = Combat18Helper.compute18KnockbackVelocity(
			Vec3.ZERO, true, 1.0, 1.0, 0.0, false, 0
		);
		double baseHoriz = Math.hypot(baseHit.x, baseHit.z);
		assertEquals(0.33, baseHoriz, 0.01);
		assertEquals(0.34, baseHit.y, 0.01);

		// Sprinting W-Tap hit: controlled extra reach (0.33 + 0.15 = 0.48 speed), never launching 5-6 blocks!
		Vec3 sprintHit = Combat18Helper.compute18KnockbackVelocity(
			Vec3.ZERO, true, 1.0, 1.0, 0.0, true, 0
		);
		double sprintHoriz = Math.hypot(sprintHit.x, sprintHit.z);
		assertTrue(sprintHoriz > baseHoriz);
		assertEquals(0.48, sprintHoriz, 0.01);
		assertEquals(0.34, sprintHit.y, 0.01);

		// Rapid spam-click with high pre-existing velocity + Knockback II is strictly clamped <= 1.00 (0.56 + 2 * 0.22 = 1.00)
		Vec3 spamClamped = Combat18Helper.compute18KnockbackVelocity(
			new Vec3(-1.5, 0.3, 0.0), false, 1.0, 1.0, 0.0, true, 2
		);
		double clampedHoriz = Math.hypot(spamClamped.x, spamClamped.z);
		assertTrue(clampedHoriz <= 1.001, "Horizontal KB velocity must be clamped to prevent 5-6 block launches");
		assertTrue(spamClamped.y <= 0.281, "Airborne vertical KB velocity must stay bounded <= 0.28");
	}

	@Test
	void testGlobalChatFormatAndRankColorsFrAndEn() {
		assertEquals("§7", Rank.ESCLAVE.getColorCode());
		assertEquals("§a", Rank.PAYSAN.getColorCode());
		assertEquals("§b", Rank.SOLDAT.getColorCode());
		assertEquals("§6", Rank.PHILOSOPHE.getColorCode());

		// Player without faction (FR vs EN)
		String noFacFr = ChatFormatHelper.formatGlobalChatString(null, Rank.SOLDAT, "Achille", "Salut le serveur !", Lang.FR);
		assertEquals("§b[Soldat] §fAchille §7: §fSalut le serveur !", noFacFr);

		String noFacEn = ChatFormatHelper.formatGlobalChatString(null, Rank.SOLDAT, "Achille", "Hello server!", Lang.EN);
		assertEquals("§b[Soldier] §fAchille §7: §fHello server!", noFacEn);

		// Player with default white faction color
		Faction f = new Faction("f1", "Olympe", UUID.randomUUID(), false, 0L);
		String withDefaultFac = ChatFormatHelper.formatGlobalChatString(f, Rank.ESCLAVE, "Ulysse", "Prêt au duel");
		assertEquals("§f[Olympe] §r§7[Esclave] §fUlysse §7: §fPrêt au duel", withDefaultFac);

		// Player with custom unlocked faction color (§d) & Philosophe/Philosopher (§6)
		f.setUnlockedColor(true);
		f.setColorCode("§d");
		String withCustomFacFr = ChatFormatHelper.formatGlobalChatString(f, Rank.PHILOSOPHE, "Socrate", "GG", Lang.FR);
		assertEquals("§d[Olympe] §r§6[Philosophe] §fSocrate §7: §fGG", withCustomFacFr);

		String withCustomFacEn = ChatFormatHelper.formatGlobalChatString(f, Rank.PHILOSOPHE, "Socrate", "GG", Lang.EN);
		assertEquals("§d[Olympe] §r§6[Philosopher] §fSocrate §7: §fGG", withCustomFacEn);
	}

	@Test
	void testEightPaidFactionUpgradesAndReinforcedClaims() {
		ModConfig cfg = new ModConfig();
		Faction f = new Faction("f-up", "Titans", UUID.randomUUID(), false, 0L);

		// Defaults & Bilingual upgrade titles
		assertEquals("Capacité de Membres", FactionUpgrade.MAX_MEMBERS.getTitle(Lang.FR));
		assertEquals("Max Members Capacity", FactionUpgrade.MAX_MEMBERS.getTitle(Lang.EN));
		assertEquals(6, f.getMaxMembersAllowed());
		assertEquals(27, f.getTotalBankSlots());
		assertEquals(0.0, f.getCollectiveSellBonusRatio(), 1e-6);
		assertEquals(0.0, f.getClaimDefenseExtraCostRatio(), 1e-6);
		assertEquals(300, f.getPowerRegenIntervalSeconds(300));
		assertFalse(f.isUnlockedColor());
		assertFalse(f.isUnlockedHome2());
		assertEquals(0, f.getTerritoryBuffTier());

		// 1. Max Members: 15k -> 10, 40k -> 15, 100k -> 20
		assertEquals(15_000.0, FactionUpgrade.MAX_MEMBERS.getNextTierPrice(f), 0.01);
		FactionUpgrade.MAX_MEMBERS.applyNextTier(f);
		assertEquals(10, f.getMaxMembersAllowed());
		assertEquals(40_000.0, FactionUpgrade.MAX_MEMBERS.getNextTierPrice(f), 0.01);
		FactionUpgrade.MAX_MEMBERS.applyNextTier(f);
		assertEquals(15, f.getMaxMembersAllowed());
		assertEquals(100_000.0, FactionUpgrade.MAX_MEMBERS.getNextTierPrice(f), 0.01);
		FactionUpgrade.MAX_MEMBERS.applyNextTier(f);
		assertEquals(20, f.getMaxMembersAllowed());
		assertTrue(FactionUpgrade.MAX_MEMBERS.isMaxed(f));

		// 3. Bank Extension: 15k -> 54, 50k -> 108
		assertEquals(15_000.0, FactionUpgrade.BANK_EXTENSION.getNextTierPrice(f), 0.01);
		FactionUpgrade.BANK_EXTENSION.applyNextTier(f);
		assertEquals(54, f.getTotalBankSlots());
		assertEquals(50_000.0, FactionUpgrade.BANK_EXTENSION.getNextTierPrice(f), 0.01);
		FactionUpgrade.BANK_EXTENSION.applyNextTier(f);
		assertEquals(108, f.getTotalBankSlots());

		// 5. Claim Reinforcement (+25% / +50% on /f forceunclaim)
		assertEquals(25_000.0, FactionUpgrade.CLAIM_REINFORCEMENT.getNextTierPrice(f), 0.01);
		FactionUpgrade.CLAIM_REINFORCEMENT.applyNextTier(f);
		assertEquals(62_500.0, ClaimPricing.calculateForceUnclaimCost(false, f.getClaimDefenseTier(), cfg), 0.01);
		assertEquals(50_000.0, ClaimPricing.calculateForceUnclaimCost(true, f.getClaimDefenseTier(), cfg), 0.01);

		assertEquals(60_000.0, FactionUpgrade.CLAIM_REINFORCEMENT.getNextTierPrice(f), 0.01);
		FactionUpgrade.CLAIM_REINFORCEMENT.applyNextTier(f);
		assertEquals(75_000.0, ClaimPricing.calculateForceUnclaimCost(false, f.getClaimDefenseTier(), cfg), 0.01);
		assertEquals(60_000.0, ClaimPricing.calculateForceUnclaimCost(true, f.getClaimDefenseTier(), cfg), 0.01);
	}

	@Test
	void testAutoUpdaterConfigSemverSha256AndCleanupCommands(@TempDir Path tempDir) throws Exception {
		// 1. UpdaterConfig creation & reload
		Path cfgFile = tempDir.resolve("pvpfaction_updater.json");
		UpdaterConfig created = UpdaterConfig.loadOrCreate(cfgFile);
		assertTrue(java.nio.file.Files.exists(cfgFile));
		assertTrue(created.autoUpdate);
		assertEquals(4, created.getEffectiveTimeoutSeconds());

		created.autoUpdate = false;
		created.versionUrl = "https://example.com/custom_version.json";
		created.save(cfgFile);

		UpdaterConfig reloaded = UpdaterConfig.loadOrCreate(cfgFile);
		assertFalse(reloaded.autoUpdate);
		assertEquals("https://example.com/custom_version.json", reloaded.versionUrl);

		// 2. RemoteVersionInfo JSON parsing (both array and string changelog)
		String sampleJson = """
			{
			  "version": "1.1.0",
			  "download_url": "https://github.com/example/pvpfaction-mod/releases/download/v1.1.0/pvpfaction-1.1.0.jar",
			  "sha256": "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
			  "changelog": [
			    "Nouveau donjon PvP",
			    "Optimisation réseau"
			  ]
			}
			""";
		RemoteVersionInfo parsed = RemoteVersionInfo.parseJson(sampleJson);
		assertNotNull(parsed);
		assertTrue(parsed.hasValidMetadata());
		assertEquals("1.1.0", parsed.version());
		assertTrue(parsed.changelog().contains("• Nouveau donjon PvP"));
		assertTrue(parsed.changelog().contains("• Optimisation réseau"));

		// 3. Semantic version comparison & equality
		assertTrue(ModUpdaterCore.areVersionsEqual("1.0.0", "v1.0.0"));
		assertFalse(ModUpdaterCore.areVersionsEqual("1.0.0", "1.0.1"));
		assertFalse(ModUpdaterCore.isRemoteVersionNewer("1.0.0", "1.0.0"));
		assertFalse(ModUpdaterCore.isRemoteVersionNewer("1.1.0", "1.0.9"));
		assertTrue(ModUpdaterCore.isRemoteVersionNewer("1.0.0", "1.0.1"));
		assertTrue(ModUpdaterCore.isRemoteVersionNewer("1.0.0", "v1.1.0"));
		assertTrue(ModUpdaterCore.isRemoteVersionNewer("1.2.0", "1.10.0"));
		assertTrue(ModUpdaterCore.isRemoteVersionNewer("1.0.0-beta.1", "1.0.0"));

		// Filename sanitization against path traversal
		assertEquals("1.2.0", ModUpdaterCore.sanitizeVersionForFilename("v1.2.0"));
		assertFalse(ModUpdaterCore.sanitizeVersionForFilename("../../evil").contains(".."));
		assertFalse(ModUpdaterCore.sanitizeVersionForFilename("../../evil").contains("/"));

		// 4. SHA-256 verification (empty file SHA-256 = e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855)
		Path dummyTmp = tempDir.resolve("pvpfaction-1.1.0.jar.tmp");
		java.nio.file.Files.write(dummyTmp, new byte[0]);
		assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", ModUpdaterCore.computeSha256Hex(dummyTmp));
		assertTrue(ModUpdaterCore.verifySha256(dummyTmp, "E3B0C44298FC1C149AFBF4C8996FB92427AE41E4649B934CA495991B7852B855"));
		assertFalse(ModUpdaterCore.verifySha256(dummyTmp, "1111111111111111111111111111111111111111111111111111111111111111"));
		assertFalse(ModUpdaterCore.verifySha256(dummyTmp, "invalid-short-hash"));

		// 5. Multi-OS detached cleanup commands (Windows vs Linux/macOS)
		Path oldJar = tempDir.resolve("pvpfaction-1.0.0.jar");
		List<String> winCmd = ModUpdaterCore.buildDetachedJarDeleteCommand(oldJar, "Windows 11");
		assertEquals("cmd", winCmd.get(0));
		assertEquals("/c", winCmd.get(1));
		assertTrue(winCmd.get(2).startsWith("ping 127.0.0.1 -n 3 > nul & del /f /q \""));
		assertTrue(winCmd.get(2).contains("pvpfaction-1.0.0.jar\""));

		List<String> linuxCmd = ModUpdaterCore.buildDetachedJarDeleteCommand(oldJar, "Linux");
		assertEquals("sh", linuxCmd.get(0));
		assertEquals("-c", linuxCmd.get(1));
		assertTrue(linuxCmd.get(2).startsWith("sleep 2 && rm -f \""));
		assertTrue(linuxCmd.get(2).contains("pvpfaction-1.0.0.jar\""));
	}

	@Test
	void testEndgameOresArmorCurveSellPricesAndAssets(@TempDir Path tempDir) throws Exception {
		// 1. Verify exact /sell base prices for Platinum, Titanium, and Tungsten
		ModConfig cfg = new ModConfig();
		assertEquals(250.0, cfg.sellPrices.get("pvpfaction:raw_platinum"), 0.001);
		assertEquals(350.0, cfg.sellPrices.get("pvpfaction:platinum_ingot"), 0.001);
		assertEquals(3150.0, cfg.sellPrices.get("pvpfaction:platinum_block"), 0.001);

		assertEquals(550.0, cfg.sellPrices.get("pvpfaction:raw_titanium"), 0.001);
		assertEquals(750.0, cfg.sellPrices.get("pvpfaction:titanium_ingot"), 0.001);
		assertEquals(6750.0, cfg.sellPrices.get("pvpfaction:titanium_block"), 0.001);

		assertEquals(1100.0, cfg.sellPrices.get("pvpfaction:raw_tungsten"), 0.001);
		assertEquals(1500.0, cfg.sellPrices.get("pvpfaction:tungsten_ingot"), 0.001);
		assertEquals(13500.0, cfg.sellPrices.get("pvpfaction:tungsten_block"), 0.001);

		// Verify auto-backfill when loading an older config file that didn't have the new ores yet
		Path oldCfgPath = tempDir.resolve("pvpfaction.json");
		java.nio.file.Files.writeString(oldCfgPath, "{\"sellPrices\":{\"minecraft:coal\":4.0}}");
		ModConfig migrated = ModConfig.load(oldCfgPath);
		assertEquals(4.0, migrated.sellPrices.get("minecraft:coal"), 0.001);
		assertEquals(1500.0, migrated.sellPrices.get("pvpfaction:tungsten_ingot"), 0.001);

		// 2. Verify Endgame 1.8 Armor damage absorption curve:
		// Vanilla Diamond (20/8) & Netherite (20/12) remain at exact classic 1.8 80% reduction (2.0 remaining on 10.0)
		float dmgDiamond = Combat18Helper.calculate18ArmorAfterAbsorb(10.0F, 20.0F, 8.0F);
		float dmgNetherite = Combat18Helper.calculate18ArmorAfterAbsorb(10.0F, 20.0F, 12.0F);
		float dmgPlatinum = Combat18Helper.calculate18ArmorAfterAbsorb(10.0F, 20.0F, 14.0F);
		float dmgTitanium = Combat18Helper.calculate18ArmorAfterAbsorb(10.0F, 22.0F, 18.0F);
		float dmgTungsten = Combat18Helper.calculate18ArmorAfterAbsorb(10.0F, 24.0F, 24.0F);

		assertEquals(2.0F, dmgDiamond, 0.001F);
		assertEquals(2.0F, dmgNetherite, 0.001F);
		assertTrue(dmgPlatinum < dmgNetherite, "Platinum (20 armor, 14 toughness) must mitigate more than Netherite");
		assertTrue(dmgTitanium < dmgPlatinum, "Titanium (22 armor, 18 toughness) must mitigate more than Platinum");
		assertTrue(dmgTungsten < dmgTitanium, "Tungsten (24 armor, 24 toughness) must mitigate more than Titanium");
		assertTrue(dmgTungsten > 0.5F);

		// 3. Validate all generated JSON resources, PNG textures, worldgen features & FR/EN lang files
		Path resRoot = Path.of("src", "main", "resources");
		com.google.gson.JsonObject frLang = com.google.gson.JsonParser.parseString(
			java.nio.file.Files.readString(resRoot.resolve("assets/pvpfaction/lang/fr_fr.json"))
		).getAsJsonObject();
		com.google.gson.JsonObject enLang = com.google.gson.JsonParser.parseString(
			java.nio.file.Files.readString(resRoot.resolve("assets/pvpfaction/lang/en_us.json"))
		).getAsJsonObject();

		assertTrue(frLang.has("pvpfaction.sell.tooltip.unit"));
		assertTrue(frLang.has("pvpfaction.sell.tooltip.stack"));
		assertTrue(frLang.has("pvpfaction.sell.tooltip.unsellable"));
		assertTrue(enLang.has("pvpfaction.sell.tooltip.unit"));
		assertTrue(enLang.has("pvpfaction.sell.tooltip.stack"));
		assertTrue(enLang.has("pvpfaction.sell.tooltip.unsellable"));

		for (String tier : List.of("platinum", "titanium", "tungsten")) {
			// Equipment asset & 3D textures
			assertTrue(java.nio.file.Files.exists(resRoot.resolve("assets/pvpfaction/equipment/" + tier + ".json")));
			assertTrue(java.nio.file.Files.exists(resRoot.resolve("assets/pvpfaction/textures/entity/equipment/humanoid/" + tier + ".png")));
			assertTrue(java.nio.file.Files.exists(resRoot.resolve("assets/pvpfaction/textures/entity/equipment/humanoid_leggings/" + tier + ".png")));
			assertTrue(java.nio.file.Files.exists(resRoot.resolve("assets/pvpfaction/textures/entity/equipment/humanoid_baby/" + tier + ".png")));

			// Worldgen feature & placed_feature
			com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(resRoot.resolve("data/pvpfaction/worldgen/feature/ore_" + tier + ".json")));
			com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(resRoot.resolve("data/pvpfaction/worldgen/placed_feature/ore_" + tier + ".json")));

			// Items, models, textures, recipes & translations
			for (String item : List.of(
				"raw_" + tier, tier + "_ingot", tier + "_nugget",
				tier + "_sword", tier + "_axe", tier + "_pickaxe", tier + "_shovel", tier + "_hoe",
				tier + "_helmet", tier + "_chestplate", tier + "_leggings", tier + "_boots"
			)) {
				assertTrue(frLang.has("item.pvpfaction." + item), "Missing FR translation for " + item);
				assertTrue(enLang.has("item.pvpfaction." + item), "Missing EN translation for " + item);
				assertTrue(java.nio.file.Files.exists(resRoot.resolve("assets/pvpfaction/items/" + item + ".json")), "Missing 26.3 item def for " + item);
				assertTrue(java.nio.file.Files.exists(resRoot.resolve("assets/pvpfaction/models/item/" + item + ".json")), "Missing model for " + item);
				assertTrue(java.nio.file.Files.exists(resRoot.resolve("assets/pvpfaction/textures/item/" + item + ".png")), "Missing texture for " + item);
			}
		}

		for (String block : List.of(
			"platinum_ore", "deepslate_platinum_ore", "platinum_block",
			"deepslate_titanium_ore", "titanium_block",
			"deepslate_tungsten_ore", "tungsten_block"
		)) {
			assertTrue(frLang.has("block.pvpfaction." + block), "Missing FR block translation for " + block);
			assertTrue(enLang.has("block.pvpfaction." + block), "Missing EN block translation for " + block);
			assertTrue(java.nio.file.Files.exists(resRoot.resolve("assets/pvpfaction/blockstates/" + block + ".json")));
			assertTrue(java.nio.file.Files.exists(resRoot.resolve("assets/pvpfaction/models/block/" + block + ".json")));
			assertTrue(java.nio.file.Files.exists(resRoot.resolve("assets/pvpfaction/items/" + block + ".json")));
			assertTrue(java.nio.file.Files.exists(resRoot.resolve("assets/pvpfaction/textures/block/" + block + ".png")));
			com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(resRoot.resolve("data/pvpfaction/loot_table/blocks/" + block + ".json")));
		}
	}

	@Test
	void testPhilosopheBackCommandExpirationConfigAndSqlitePersistence(@TempDir Path tempDir) throws Exception {
		// 1. Default config & legacy config migration for /back
		ModConfig cfg = new ModConfig();
		assertEquals(600, cfg.backMaxSecondsAfterDeath);
		assertTrue(cfg.blockedCommandsInCombat.contains("back"));

		Path legacyCfgPath = tempDir.resolve("legacy_pvpfaction.json");
		java.nio.file.Files.writeString(legacyCfgPath, "{\"blockedCommandsInCombat\":[\"spawn\",\"home\"]}");
		ModConfig migratedCfg = ModConfig.load(legacyCfgPath);
		assertTrue(migratedCfg.blockedCommandsInCombat.contains("back"), "Legacy config must auto-add 'back' to combat-blocked commands");
		assertEquals(600, migratedCfg.backMaxSecondsAfterDeath);

		// 2. Rank gating: only PHILOSOPHE satisfies Rank.PHILOSOPHE
		assertFalse(Rank.ESCLAVE.isAtLeast(Rank.PHILOSOPHE));
		assertFalse(Rank.PAYSAN.isAtLeast(Rank.PHILOSOPHE));
		assertFalse(Rank.SOLDAT.isAtLeast(Rank.PHILOSOPHE));
		assertTrue(Rank.PHILOSOPHE.isAtLeast(Rank.PHILOSOPHE));

		// 3. 10-minute (600s) death window boundary logic
		UUID uuid = UUID.randomUUID();
		PlayerProfile profile = new PlayerProfile(uuid, "Socrate", 1000);
		profile.setRank(Rank.PHILOSOPHE);

		long t0 = 1_700_000_000_000L;
		assertFalse(profile.isBackAvailable(t0, 600), "No death recorded yet");
		assertEquals(0, profile.getRemainingBackSeconds(t0, 600));

		LocationData deathSpot = new LocationData("minecraft:the_nether", 128.5, 64.0, -340.25, 90.0F, -15.0F);
		profile.recordDeath(deathSpot, t0);

		assertTrue(profile.isBackAvailable(t0, 600));
		assertEquals(600, profile.getRemainingBackSeconds(t0, 600));

		// 5 minutes after death -> 300s left
		assertTrue(profile.isBackAvailable(t0 + 300_000L, 600));
		assertEquals(300, profile.getRemainingBackSeconds(t0 + 300_000L, 600));

		// Exact 10-minute boundary (600,000 ms) -> still valid
		assertTrue(profile.isBackAvailable(t0 + 600_000L, 600));

		// 10 minutes + 1 ms -> expired!
		assertFalse(profile.isBackAvailable(t0 + 600_001L, 600));
		assertEquals(0, profile.getRemainingBackSeconds(t0 + 600_001L, 600));

		// 4. SQLite persistence & clearLastDeath round-trip
		Path dbPath = tempDir.resolve("pvpfaction_back.db");
		try (DatabaseManager db = new DatabaseManager(dbPath)) {
			db.savePlayer(profile);
			Map<UUID, PlayerProfile> loaded = db.loadAllPlayers(1000);
			PlayerProfile reloaded = loaded.get(uuid);
			assertNotNull(reloaded);
			assertEquals(Rank.PHILOSOPHE, reloaded.getRank());
			assertEquals(t0, reloaded.getLastDeathEpochMs());
			assertNotNull(reloaded.getLastDeathLocation());
			assertEquals("minecraft:the_nether", reloaded.getLastDeathLocation().dimension());
			assertEquals(128.5, reloaded.getLastDeathLocation().x(), 0.001);
			assertEquals(64.0, reloaded.getLastDeathLocation().y(), 0.001);
			assertEquals(-340.25, reloaded.getLastDeathLocation().z(), 0.001);
			assertEquals(90.0F, reloaded.getLastDeathLocation().yaw(), 0.001F);
			assertEquals(-15.0F, reloaded.getLastDeathLocation().pitch(), 0.001F);
			assertTrue(reloaded.isBackAvailable(t0 + 120_000L, 600));

			reloaded.clearLastDeath();
			db.savePlayer(reloaded);
			PlayerProfile afterClear = db.loadAllPlayers(1000).get(uuid);
			assertNotNull(afterClear);
			assertNull(afterClear.getLastDeathLocation());
			assertEquals(0L, afterClear.getLastDeathEpochMs());
			assertFalse(afterClear.isBackAvailable(t0 + 120_000L, 600));
		}
	}

	@Test
	void testEndgameToolSpeedsAndTungstenPickaxe3x3Logic() throws Exception {
		// 1. Boosted mining speeds strictly faster than Netherite (9.0F) & Gold (12.0F)
		float platSpeed = TungstenPickaxe3x3Helper.PLATINUM_MINING_SPEED;
		float titSpeed = TungstenPickaxe3x3Helper.TITANIUM_MINING_SPEED;
		float tungSpeed = TungstenPickaxe3x3Helper.TUNGSTEN_MINING_SPEED;

		assertTrue(platSpeed >= 15.0F, "Platinum tools must mine noticeably faster than Netherite & Gold");
		assertTrue(titSpeed > platSpeed, "Titanium tools must mine faster than Platinum");
		assertTrue(tungSpeed > titSpeed && tungSpeed >= 30.0F, "Tungsten tools must have ultra-fast endgame mining speed");

		// 2. 3x3 plane neighbor computation across all 3 axes (8 distinct neighbors, center excluded)
		BlockPos center = new BlockPos(100, -40, 200);

		List<BlockPos> horizNeighbors = TungstenPickaxe3x3Helper.compute3x3Neighbors(center, Direction.UP);
		assertEquals(8, horizNeighbors.size());
		assertEquals(8, Set.copyOf(horizNeighbors).size());
		assertFalse(horizNeighbors.contains(center));
		for (BlockPos p : horizNeighbors) {
			assertEquals(-40, p.getY(), "UP/DOWN mining must stay in horizontal XZ plane");
			assertTrue(Math.abs(p.getX() - 100) <= 1 && Math.abs(p.getZ() - 200) <= 1);
		}

		List<BlockPos> northWallNeighbors = TungstenPickaxe3x3Helper.compute3x3Neighbors(center, Direction.NORTH);
		assertEquals(8, northWallNeighbors.size());
		assertFalse(northWallNeighbors.contains(center));
		for (BlockPos p : northWallNeighbors) {
			assertEquals(200, p.getZ(), "NORTH/SOUTH mining must stay in vertical XY plane");
			assertTrue(Math.abs(p.getX() - 100) <= 1 && Math.abs(p.getY() - (-40)) <= 1);
		}

		List<BlockPos> eastWallNeighbors = TungstenPickaxe3x3Helper.compute3x3Neighbors(center, Direction.EAST);
		assertEquals(8, eastWallNeighbors.size());
		assertFalse(eastWallNeighbors.contains(center));
		for (BlockPos p : eastWallNeighbors) {
			assertEquals(100, p.getX(), "EAST/WEST mining must stay in vertical ZY plane");
			assertTrue(Math.abs(p.getY() - (-40)) <= 1 && Math.abs(p.getZ() - 200) <= 1);
		}

		// 3. Fallback face orientation from look pitch & horizontal facing
		assertEquals(Direction.UP, TungstenPickaxe3x3Helper.fallbackFaceFromLook(70.0F, Direction.SOUTH));
		assertEquals(Direction.DOWN, TungstenPickaxe3x3Helper.fallbackFaceFromLook(-70.0F, Direction.SOUTH));
		assertEquals(Direction.NORTH, TungstenPickaxe3x3Helper.fallbackFaceFromLook(0.0F, Direction.SOUTH));
		assertEquals(Direction.WEST, TungstenPickaxe3x3Helper.fallbackFaceFromLook(15.0F, Direction.EAST));

		// 4. Hardness compatibility (Stone/Deepslate breaks Tungsten Ore 12.0 & Tungsten Block 15.0, but NOT Obsidian 50.0 or Bedrock -1.0)
		assertTrue(TungstenPickaxe3x3Helper.isNeighborHardnessCompatible(1.5F, 3.0F));
		assertTrue(TungstenPickaxe3x3Helper.isNeighborHardnessCompatible(3.0F, 12.0F));
		assertTrue(TungstenPickaxe3x3Helper.isNeighborHardnessCompatible(3.0F, 15.0F));
		assertFalse(TungstenPickaxe3x3Helper.isNeighborHardnessCompatible(1.5F, 50.0F));
		assertFalse(TungstenPickaxe3x3Helper.isNeighborHardnessCompatible(0.4F, 30.0F));
		assertTrue(TungstenPickaxe3x3Helper.isNeighborHardnessCompatible(50.0F, 50.0F));
		assertFalse(TungstenPickaxe3x3Helper.isNeighborHardnessCompatible(3.0F, -1.0F));

		// 5. Bilingual 3x3 tooltip translation keys
		Path resRoot = Path.of("src", "main", "resources");
		com.google.gson.JsonObject frLang = com.google.gson.JsonParser.parseString(
			java.nio.file.Files.readString(resRoot.resolve("assets/pvpfaction/lang/fr_fr.json"))
		).getAsJsonObject();
		com.google.gson.JsonObject enLang = com.google.gson.JsonParser.parseString(
			java.nio.file.Files.readString(resRoot.resolve("assets/pvpfaction/lang/en_us.json"))
		).getAsJsonObject();
		assertTrue(frLang.has("pvpfaction.lore.tungsten_pickaxe_3x3"));
		assertTrue(enLang.has("pvpfaction.lore.tungsten_pickaxe_3x3"));
	}
}
