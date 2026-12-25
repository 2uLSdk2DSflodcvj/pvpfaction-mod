package fr.pvpfaction.storage;

import fr.pvpfaction.i18n.LangPreference;
import fr.pvpfaction.model.AdminRegion;
import fr.pvpfaction.model.BountyEntry;
import fr.pvpfaction.model.ClaimEntry;
import fr.pvpfaction.model.ClaimKey;
import fr.pvpfaction.model.Faction;
import fr.pvpfaction.model.FactionRelation;
import fr.pvpfaction.model.FactionRole;
import fr.pvpfaction.model.LocationData;
import fr.pvpfaction.model.PlayerProfile;
import fr.pvpfaction.model.Rank;
import fr.pvpfaction.model.RelationType;
import fr.pvpfaction.model.ZoneType;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class DatabaseManager implements AutoCloseable {
	private final Connection connection;

	public DatabaseManager(Path dbFile) throws Exception {
		Files.createDirectories(dbFile.getParent());
		Class.forName("org.sqlite.JDBC");
		this.connection = DriverManager.getConnection("jdbc:sqlite:" + dbFile.toAbsolutePath());
		try (Statement st = connection.createStatement()) {
			st.execute("PRAGMA journal_mode=WAL;");
			st.execute("PRAGMA synchronous=NORMAL;");
			st.execute("PRAGMA foreign_keys=ON;");
		}
		initSchema();
	}

	private synchronized void initSchema() throws SQLException {
		try (Statement st = connection.createStatement()) {
			st.execute("""
				CREATE TABLE IF NOT EXISTS players (
					uuid TEXT PRIMARY KEY,
					name TEXT NOT NULL,
					balance REAL NOT NULL DEFAULT 0.0,
					glory INTEGER NOT NULL DEFAULT 1000,
					power INTEGER NOT NULL DEFAULT 10,
					scoreboard_enabled INTEGER NOT NULL DEFAULT 1,
					lang_pref TEXT NOT NULL DEFAULT 'AUTO',
					kills INTEGER NOT NULL DEFAULT 0,
					deaths INTEGER NOT NULL DEFAULT 0,
					killstreak INTEGER NOT NULL DEFAULT 0,
					rank TEXT NOT NULL DEFAULT 'ESCLAVE',
					personal_bank TEXT NOT NULL DEFAULT '',
					last_eat_ms INTEGER NOT NULL DEFAULT 0,
					last_ega_ms INTEGER NOT NULL DEFAULT 0,
					last_death_dim TEXT,
					last_death_x REAL NOT NULL DEFAULT 0.0,
					last_death_y REAL NOT NULL DEFAULT 0.0,
					last_death_z REAL NOT NULL DEFAULT 0.0,
					last_death_yaw REAL NOT NULL DEFAULT 0.0,
					last_death_pitch REAL NOT NULL DEFAULT 0.0,
					last_death_ms INTEGER NOT NULL DEFAULT 0
				);
				""");
			ensureColumnExists(st, "players", "power", "INTEGER NOT NULL DEFAULT 10");
			ensureColumnExists(st, "players", "scoreboard_enabled", "INTEGER NOT NULL DEFAULT 1");
			ensureColumnExists(st, "players", "lang_pref", "TEXT NOT NULL DEFAULT 'AUTO'");
			ensureColumnExists(st, "players", "killstreak", "INTEGER NOT NULL DEFAULT 0");
			ensureColumnExists(st, "players", "last_death_dim", "TEXT");
			ensureColumnExists(st, "players", "last_death_x", "REAL NOT NULL DEFAULT 0.0");
			ensureColumnExists(st, "players", "last_death_y", "REAL NOT NULL DEFAULT 0.0");
			ensureColumnExists(st, "players", "last_death_z", "REAL NOT NULL DEFAULT 0.0");
			ensureColumnExists(st, "players", "last_death_yaw", "REAL NOT NULL DEFAULT 0.0");
			ensureColumnExists(st, "players", "last_death_pitch", "REAL NOT NULL DEFAULT 0.0");
			ensureColumnExists(st, "players", "last_death_ms", "INTEGER NOT NULL DEFAULT 0");
			st.execute("""
				CREATE TABLE IF NOT EXISTS homes (
					player_uuid TEXT NOT NULL,
					name TEXT NOT NULL,
					dimension TEXT NOT NULL,
					x REAL NOT NULL,
					y REAL NOT NULL,
					z REAL NOT NULL,
					yaw REAL NOT NULL,
					pitch REAL NOT NULL,
					PRIMARY KEY (player_uuid, name)
				);
				""");
			st.execute("""
				CREATE TABLE IF NOT EXISTS factions (
					id TEXT PRIMARY KEY,
					name TEXT NOT NULL UNIQUE,
					leader_uuid TEXT NOT NULL,
					balance REAL NOT NULL DEFAULT 0.0,
					officer_can_withdraw INTEGER NOT NULL DEFAULT 0,
					home_dim TEXT,
					home_x REAL,
					home_y REAL,
					home_z REAL,
					home_yaw REAL,
					home_pitch REAL,
					home2_dim TEXT,
					home2_x REAL,
					home2_y REAL,
					home2_z REAL,
					home2_yaw REAL,
					home2_pitch REAL,
					bank_data TEXT NOT NULL DEFAULT '',
					bank_tab2_data TEXT NOT NULL DEFAULT '',
					color_code TEXT NOT NULL DEFAULT '§f',
					unlocked_color INTEGER NOT NULL DEFAULT 0,
					member_cap_tier INTEGER NOT NULL DEFAULT 0,
					bank_tier INTEGER NOT NULL DEFAULT 0,
					sell_bonus_tier INTEGER NOT NULL DEFAULT 0,
					claim_defense_tier INTEGER NOT NULL DEFAULT 0,
					power_regen_tier INTEGER NOT NULL DEFAULT 0,
					unlocked_home2 INTEGER NOT NULL DEFAULT 0,
					territory_buff_tier INTEGER NOT NULL DEFAULT 0,
					created_at_ms INTEGER NOT NULL
				);
				""");
			ensureColumnExists(st, "factions", "home2_dim", "TEXT");
			ensureColumnExists(st, "factions", "home2_x", "REAL");
			ensureColumnExists(st, "factions", "home2_y", "REAL");
			ensureColumnExists(st, "factions", "home2_z", "REAL");
			ensureColumnExists(st, "factions", "home2_yaw", "REAL");
			ensureColumnExists(st, "factions", "home2_pitch", "REAL");
			ensureColumnExists(st, "factions", "bank_tab2_data", "TEXT NOT NULL DEFAULT ''");
			ensureColumnExists(st, "factions", "color_code", "TEXT NOT NULL DEFAULT '§f'");
			ensureColumnExists(st, "factions", "unlocked_color", "INTEGER NOT NULL DEFAULT 0");
			ensureColumnExists(st, "factions", "member_cap_tier", "INTEGER NOT NULL DEFAULT 0");
			ensureColumnExists(st, "factions", "bank_tier", "INTEGER NOT NULL DEFAULT 0");
			ensureColumnExists(st, "factions", "sell_bonus_tier", "INTEGER NOT NULL DEFAULT 0");
			ensureColumnExists(st, "factions", "claim_defense_tier", "INTEGER NOT NULL DEFAULT 0");
			ensureColumnExists(st, "factions", "power_regen_tier", "INTEGER NOT NULL DEFAULT 0");
			ensureColumnExists(st, "factions", "unlocked_home2", "INTEGER NOT NULL DEFAULT 0");
			ensureColumnExists(st, "factions", "territory_buff_tier", "INTEGER NOT NULL DEFAULT 0");
			st.execute("""
				CREATE TABLE IF NOT EXISTS faction_members (
					player_uuid TEXT PRIMARY KEY,
					faction_id TEXT NOT NULL,
					role TEXT NOT NULL
				);
				""");
			st.execute("""
				CREATE TABLE IF NOT EXISTS faction_relations (
					pair_key TEXT PRIMARY KEY,
					faction_a TEXT NOT NULL,
					faction_b TEXT NOT NULL,
					relation_type TEXT NOT NULL,
					locked_until_ms INTEGER NOT NULL DEFAULT 0
				);
				""");
			st.execute("""
				CREATE TABLE IF NOT EXISTS claims (
					dimension TEXT NOT NULL,
					chunk_x INTEGER NOT NULL,
					chunk_z INTEGER NOT NULL,
					zone_type TEXT NOT NULL,
					faction_id TEXT,
					PRIMARY KEY (dimension, chunk_x, chunk_z)
				);
				""");
			st.execute("""
				CREATE TABLE IF NOT EXISTS admin_regions (
					id INTEGER PRIMARY KEY AUTOINCREMENT,
					zone_type TEXT NOT NULL,
					dimension TEXT NOT NULL,
					min_x INTEGER NOT NULL,
					min_y INTEGER NOT NULL,
					min_z INTEGER NOT NULL,
					max_x INTEGER NOT NULL,
					max_y INTEGER NOT NULL,
					max_z INTEGER NOT NULL
				);
				""");
			st.execute("""
				CREATE TABLE IF NOT EXISTS claim_locks (
					dimension TEXT NOT NULL,
					chunk_x INTEGER NOT NULL,
					chunk_z INTEGER NOT NULL,
					locked_until_ms INTEGER NOT NULL,
					PRIMARY KEY (dimension, chunk_x, chunk_z)
				);
				""");
			st.execute("""
				CREATE TABLE IF NOT EXISTS pvp_kills (
					id INTEGER PRIMARY KEY AUTOINCREMENT,
					killer_uuid TEXT NOT NULL,
					victim_uuid TEXT NOT NULL,
					victim_faction_id TEXT,
					timestamp_ms INTEGER NOT NULL
				);
				""");
			st.execute("CREATE INDEX IF NOT EXISTS idx_pvp_kills_killer ON pvp_kills(killer_uuid);");
			st.execute("""
				CREATE TABLE IF NOT EXISTS bounties (
					target_uuid TEXT PRIMARY KEY,
					target_name TEXT NOT NULL,
					total_amount REAL NOT NULL,
					updated_at_ms INTEGER NOT NULL
				);
				""");
			st.execute("""
				CREATE TABLE IF NOT EXISTS server_meta (
					meta_key TEXT PRIMARY KEY,
					meta_value TEXT NOT NULL
				);
				""");
		}
	}

	private void ensureColumnExists(Statement st, String table, String column, String definition) {
		try {
			st.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition + ";");
		} catch (SQLException ignored) {
			// Column already exists
		}
	}

	public synchronized Map<UUID, PlayerProfile> loadAllPlayers(int startingGlory) throws SQLException {
		return loadAllPlayers(startingGlory, 10, 10);
	}

	public synchronized Map<UUID, PlayerProfile> loadAllPlayers(int startingGlory, int startingPower, int maxPower) throws SQLException {
		Map<UUID, PlayerProfile> map = new HashMap<>();
		try (Statement st = connection.createStatement();
		     ResultSet rs = st.executeQuery("SELECT * FROM players")) {
			while (rs.next()) {
				UUID uuid = UUID.fromString(rs.getString("uuid"));
				PlayerProfile p = new PlayerProfile(uuid, rs.getString("name"), startingGlory, startingPower);
				p.setBalance(rs.getDouble("balance"));
				p.setGlory(rs.getInt("glory"));
				p.setPower(rs.getInt("power"), maxPower);
				p.setScoreboardEnabled(rs.getInt("scoreboard_enabled") != 0);
				p.setLangPreference(LangPreference.fromString(rs.getString("lang_pref")));
				p.setKills(rs.getInt("kills"));
				p.setDeaths(rs.getInt("deaths"));
				p.setKillstreak(rs.getInt("killstreak"));
				p.setRank(Rank.fromString(rs.getString("rank")));
				p.setPersonalBankBase64(rs.getString("personal_bank"));
				p.setLastEatEpochMs(rs.getLong("last_eat_ms"));
				p.setLastEgaEpochMs(rs.getLong("last_ega_ms"));
				String deathDim = rs.getString("last_death_dim");
				long deathMs = rs.getLong("last_death_ms");
				if (deathDim != null && !deathDim.isBlank() && deathMs > 0L) {
					p.recordDeath(new LocationData(
						deathDim,
						rs.getDouble("last_death_x"),
						rs.getDouble("last_death_y"),
						rs.getDouble("last_death_z"),
						rs.getFloat("last_death_yaw"),
						rs.getFloat("last_death_pitch")
					), deathMs);
				}
				map.put(uuid, p);
			}
		}
		try (Statement st = connection.createStatement();
		     ResultSet rs = st.executeQuery("SELECT * FROM homes")) {
			while (rs.next()) {
				UUID uuid = UUID.fromString(rs.getString("player_uuid"));
				PlayerProfile p = map.get(uuid);
				if (p != null) {
					p.getHomes().put(rs.getString("name").toLowerCase(), new LocationData(
						rs.getString("dimension"),
						rs.getDouble("x"),
						rs.getDouble("y"),
						rs.getDouble("z"),
						rs.getFloat("yaw"),
						rs.getFloat("pitch")
					));
				}
			}
		}
		return map;
	}

	public synchronized void savePlayer(PlayerProfile p) {
		String sql = """
			INSERT INTO players (
				uuid, name, balance, glory, power, scoreboard_enabled, lang_pref,
				kills, deaths, killstreak, rank, personal_bank, last_eat_ms, last_ega_ms,
				last_death_dim, last_death_x, last_death_y, last_death_z, last_death_yaw, last_death_pitch, last_death_ms
			)
			VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
			ON CONFLICT(uuid) DO UPDATE SET
				name=excluded.name,
				balance=excluded.balance,
				glory=excluded.glory,
				power=excluded.power,
				scoreboard_enabled=excluded.scoreboard_enabled,
				lang_pref=excluded.lang_pref,
				kills=excluded.kills,
				deaths=excluded.deaths,
				killstreak=excluded.killstreak,
				rank=excluded.rank,
				personal_bank=excluded.personal_bank,
				last_eat_ms=excluded.last_eat_ms,
				last_ega_ms=excluded.last_ega_ms,
				last_death_dim=excluded.last_death_dim,
				last_death_x=excluded.last_death_x,
				last_death_y=excluded.last_death_y,
				last_death_z=excluded.last_death_z,
				last_death_yaw=excluded.last_death_yaw,
				last_death_pitch=excluded.last_death_pitch,
				last_death_ms=excluded.last_death_ms;
			""";
		try (PreparedStatement ps = connection.prepareStatement(sql)) {
			LocationData deathLoc = p.getLastDeathLocation();
			ps.setString(1, p.getUuid().toString());
			ps.setString(2, p.getName());
			ps.setDouble(3, p.getBalance());
			ps.setInt(4, p.getGlory());
			ps.setInt(5, p.getPower());
			ps.setInt(6, p.isScoreboardEnabled() ? 1 : 0);
			ps.setString(7, p.getLangPreference().name());
			ps.setInt(8, p.getKills());
			ps.setInt(9, p.getDeaths());
			ps.setInt(10, p.getKillstreak());
			ps.setString(11, p.getRank().name());
			ps.setString(12, p.getPersonalBankBase64());
			ps.setLong(13, p.getLastEatEpochMs());
			ps.setLong(14, p.getLastEgaEpochMs());
			if (deathLoc != null && p.getLastDeathEpochMs() > 0L) {
				ps.setString(15, deathLoc.dimension());
				ps.setDouble(16, deathLoc.x());
				ps.setDouble(17, deathLoc.y());
				ps.setDouble(18, deathLoc.z());
				ps.setFloat(19, deathLoc.yaw());
				ps.setFloat(20, deathLoc.pitch());
				ps.setLong(21, p.getLastDeathEpochMs());
			} else {
				ps.setString(15, null);
				ps.setDouble(16, 0.0);
				ps.setDouble(17, 0.0);
				ps.setDouble(18, 0.0);
				ps.setFloat(19, 0.0F);
				ps.setFloat(20, 0.0F);
				ps.setLong(21, 0L);
			}
			ps.executeUpdate();
		} catch (SQLException e) {
			e.printStackTrace();
		}
	}

	public synchronized void saveHome(UUID playerUuid, String homeName, LocationData loc) {
		String sql = """
			INSERT INTO homes (player_uuid, name, dimension, x, y, z, yaw, pitch)
			VALUES (?, ?, ?, ?, ?, ?, ?, ?)
			ON CONFLICT(player_uuid, name) DO UPDATE SET
				dimension=excluded.dimension,
				x=excluded.x,
				y=excluded.y,
				z=excluded.z,
				yaw=excluded.yaw,
				pitch=excluded.pitch;
			""";
		try (PreparedStatement ps = connection.prepareStatement(sql)) {
			ps.setString(1, playerUuid.toString());
			ps.setString(2, homeName.toLowerCase());
			ps.setString(3, loc.dimension());
			ps.setDouble(4, loc.x());
			ps.setDouble(5, loc.y());
			ps.setDouble(6, loc.z());
			ps.setFloat(7, loc.yaw());
			ps.setFloat(8, loc.pitch());
			ps.executeUpdate();
		} catch (SQLException e) {
			e.printStackTrace();
		}
	}

	public synchronized void deleteHome(UUID playerUuid, String homeName) {
		try (PreparedStatement ps = connection.prepareStatement("DELETE FROM homes WHERE player_uuid=? AND name=?")) {
			ps.setString(1, playerUuid.toString());
			ps.setString(2, homeName.toLowerCase());
			ps.executeUpdate();
		} catch (SQLException e) {
			e.printStackTrace();
		}
	}

	public synchronized Map<String, Faction> loadAllFactions() throws SQLException {
		Map<String, Faction> map = new HashMap<>();
		try (Statement st = connection.createStatement();
		     ResultSet rs = st.executeQuery("SELECT * FROM factions")) {
			while (rs.next()) {
				String id = rs.getString("id");
				String name = rs.getString("name");
				UUID leader = UUID.fromString(rs.getString("leader_uuid"));
				boolean officerWithdraw = rs.getInt("officer_can_withdraw") != 0;
				long createdAt = rs.getLong("created_at_ms");
				Faction f = new Faction(id, name, leader, officerWithdraw, createdAt);
				f.setBalance(rs.getDouble("balance"));
				f.setBankBase64(rs.getString("bank_data"));
				f.setBankTab2Base64(rs.getString("bank_tab2_data"));
				f.setColorCode(rs.getString("color_code"));
				f.setUnlockedColor(rs.getInt("unlocked_color") != 0);
				f.setMemberCapTier(rs.getInt("member_cap_tier"));
				f.setBankTier(rs.getInt("bank_tier"));
				f.setSellBonusTier(rs.getInt("sell_bonus_tier"));
				f.setClaimDefenseTier(rs.getInt("claim_defense_tier"));
				f.setPowerRegenTier(rs.getInt("power_regen_tier"));
				f.setUnlockedHome2(rs.getInt("unlocked_home2") != 0);
				f.setTerritoryBuffTier(rs.getInt("territory_buff_tier"));
				String homeDim = rs.getString("home_dim");
				if (homeDim != null && !homeDim.isBlank()) {
					f.setHome(new LocationData(
						homeDim,
						rs.getDouble("home_x"),
						rs.getDouble("home_y"),
						rs.getDouble("home_z"),
						rs.getFloat("home_yaw"),
						rs.getFloat("home_pitch")
					));
				}
				String home2Dim = rs.getString("home2_dim");
				if (home2Dim != null && !home2Dim.isBlank()) {
					f.setHome2(new LocationData(
						home2Dim,
						rs.getDouble("home2_x"),
						rs.getDouble("home2_y"),
						rs.getDouble("home2_z"),
						rs.getFloat("home2_yaw"),
						rs.getFloat("home2_pitch")
					));
				}
				f.getMembers().clear();
				map.put(id, f);
			}
		}
		try (Statement st = connection.createStatement();
		     ResultSet rs = st.executeQuery("SELECT * FROM faction_members")) {
			while (rs.next()) {
				UUID playerUuid = UUID.fromString(rs.getString("player_uuid"));
				String factionId = rs.getString("faction_id");
				FactionRole role = FactionRole.fromString(rs.getString("role"));
				Faction f = map.get(factionId);
				if (f != null) {
					f.getMembers().put(playerUuid, role);
				}
			}
		}
		return map;
	}

	public synchronized void saveFaction(Faction f) {
		String sql = """
			INSERT INTO factions (
				id, name, leader_uuid, balance, officer_can_withdraw,
				home_dim, home_x, home_y, home_z, home_yaw, home_pitch,
				home2_dim, home2_x, home2_y, home2_z, home2_yaw, home2_pitch,
				bank_data, bank_tab2_data, color_code, unlocked_color,
				member_cap_tier, bank_tier, sell_bonus_tier, claim_defense_tier,
				power_regen_tier, unlocked_home2, territory_buff_tier, created_at_ms
			)
			VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
			ON CONFLICT(id) DO UPDATE SET
				name=excluded.name,
				leader_uuid=excluded.leader_uuid,
				balance=excluded.balance,
				officer_can_withdraw=excluded.officer_can_withdraw,
				home_dim=excluded.home_dim,
				home_x=excluded.home_x,
				home_y=excluded.home_y,
				home_z=excluded.home_z,
				home_yaw=excluded.home_yaw,
				home_pitch=excluded.home_pitch,
				home2_dim=excluded.home2_dim,
				home2_x=excluded.home2_x,
				home2_y=excluded.home2_y,
				home2_z=excluded.home2_z,
				home2_yaw=excluded.home2_yaw,
				home2_pitch=excluded.home2_pitch,
				bank_data=excluded.bank_data,
				bank_tab2_data=excluded.bank_tab2_data,
				color_code=excluded.color_code,
				unlocked_color=excluded.unlocked_color,
				member_cap_tier=excluded.member_cap_tier,
				bank_tier=excluded.bank_tier,
				sell_bonus_tier=excluded.sell_bonus_tier,
				claim_defense_tier=excluded.claim_defense_tier,
				power_regen_tier=excluded.power_regen_tier,
				unlocked_home2=excluded.unlocked_home2,
				territory_buff_tier=excluded.territory_buff_tier;
			""";
		try (PreparedStatement ps = connection.prepareStatement(sql)) {
			ps.setString(1, f.getId());
			ps.setString(2, f.getName());
			ps.setString(3, f.getLeaderUuid().toString());
			ps.setDouble(4, f.getBalance());
			ps.setInt(5, f.isOfficerCanWithdraw() ? 1 : 0);
			LocationData home = f.getHome();
			if (home != null) {
				ps.setString(6, home.dimension());
				ps.setDouble(7, home.x());
				ps.setDouble(8, home.y());
				ps.setDouble(9, home.z());
				ps.setFloat(10, home.yaw());
				ps.setFloat(11, home.pitch());
			} else {
				ps.setString(6, null);
				ps.setObject(7, null);
				ps.setObject(8, null);
				ps.setObject(9, null);
				ps.setObject(10, null);
				ps.setObject(11, null);
			}
			LocationData home2 = f.getHome2();
			if (home2 != null) {
				ps.setString(12, home2.dimension());
				ps.setDouble(13, home2.x());
				ps.setDouble(14, home2.y());
				ps.setDouble(15, home2.z());
				ps.setFloat(16, home2.yaw());
				ps.setFloat(17, home2.pitch());
			} else {
				ps.setString(12, null);
				ps.setObject(13, null);
				ps.setObject(14, null);
				ps.setObject(15, null);
				ps.setObject(16, null);
				ps.setObject(17, null);
			}
			ps.setString(18, f.getBankBase64());
			ps.setString(19, f.getBankTab2Base64());
			ps.setString(20, f.getColorCode());
			ps.setInt(21, f.isUnlockedColor() ? 1 : 0);
			ps.setInt(22, f.getMemberCapTier());
			ps.setInt(23, f.getBankTier());
			ps.setInt(24, f.getSellBonusTier());
			ps.setInt(25, f.getClaimDefenseTier());
			ps.setInt(26, f.getPowerRegenTier());
			ps.setInt(27, f.isUnlockedHome2() ? 1 : 0);
			ps.setInt(28, f.getTerritoryBuffTier());
			ps.setLong(29, f.getCreatedAtEpochMs());
			ps.executeUpdate();
		} catch (SQLException e) {
			e.printStackTrace();
		}
	}

	public synchronized void saveFactionMember(UUID playerUuid, String factionId, FactionRole role) {
		String sql = """
			INSERT INTO faction_members (player_uuid, faction_id, role)
			VALUES (?, ?, ?)
			ON CONFLICT(player_uuid) DO UPDATE SET
				faction_id=excluded.faction_id,
				role=excluded.role;
			""";
		try (PreparedStatement ps = connection.prepareStatement(sql)) {
			ps.setString(1, playerUuid.toString());
			ps.setString(2, factionId);
			ps.setString(3, role.name());
			ps.executeUpdate();
		} catch (SQLException e) {
			e.printStackTrace();
		}
	}

	public synchronized void removeFactionMember(UUID playerUuid) {
		try (PreparedStatement ps = connection.prepareStatement("DELETE FROM faction_members WHERE player_uuid=?")) {
			ps.setString(1, playerUuid.toString());
			ps.executeUpdate();
		} catch (SQLException e) {
			e.printStackTrace();
		}
	}

	public synchronized void deleteFactionCompletely(String factionId) {
		try {
			try (PreparedStatement ps = connection.prepareStatement("DELETE FROM faction_members WHERE faction_id=?")) {
				ps.setString(1, factionId);
				ps.executeUpdate();
			}
			try (PreparedStatement ps = connection.prepareStatement("DELETE FROM faction_relations WHERE faction_a=? OR faction_b=?")) {
				ps.setString(1, factionId);
				ps.setString(2, factionId);
				ps.executeUpdate();
			}
			try (PreparedStatement ps = connection.prepareStatement("DELETE FROM claims WHERE faction_id=?")) {
				ps.setString(1, factionId);
				ps.executeUpdate();
			}
			try (PreparedStatement ps = connection.prepareStatement("DELETE FROM factions WHERE id=?")) {
				ps.setString(1, factionId);
				ps.executeUpdate();
			}
		} catch (SQLException e) {
			e.printStackTrace();
		}
	}

	public synchronized Map<String, FactionRelation> loadRelations() throws SQLException {
		Map<String, FactionRelation> map = new HashMap<>();
		try (Statement st = connection.createStatement();
		     ResultSet rs = st.executeQuery("SELECT * FROM faction_relations")) {
			while (rs.next()) {
				String key = rs.getString("pair_key");
				map.put(key, new FactionRelation(
					rs.getString("faction_a"),
					rs.getString("faction_b"),
					RelationType.fromString(rs.getString("relation_type")),
					rs.getLong("locked_until_ms")
				));
			}
		}
		return map;
	}

	public synchronized void saveRelation(FactionRelation rel) {
		String key = FactionRelation.pairKey(rel.factionA(), rel.factionB());
		if (rel.type() == RelationType.NEUTRAL) {
			try (PreparedStatement ps = connection.prepareStatement("DELETE FROM faction_relations WHERE pair_key=?")) {
				ps.setString(1, key);
				ps.executeUpdate();
			} catch (SQLException e) {
				e.printStackTrace();
			}
			return;
		}
		String sql = """
			INSERT INTO faction_relations (pair_key, faction_a, faction_b, relation_type, locked_until_ms)
			VALUES (?, ?, ?, ?, ?)
			ON CONFLICT(pair_key) DO UPDATE SET
				faction_a=excluded.faction_a,
				faction_b=excluded.faction_b,
				relation_type=excluded.relation_type,
				locked_until_ms=excluded.locked_until_ms;
			""";
		try (PreparedStatement ps = connection.prepareStatement(sql)) {
			ps.setString(1, key);
			ps.setString(2, rel.factionA());
			ps.setString(3, rel.factionB());
			ps.setString(4, rel.type().name());
			ps.setLong(5, rel.lockedUntilEpochMs());
			ps.executeUpdate();
		} catch (SQLException e) {
			e.printStackTrace();
		}
	}

	public synchronized Map<ClaimKey, ClaimEntry> loadClaims() throws SQLException {
		Map<ClaimKey, ClaimEntry> map = new HashMap<>();
		try (Statement st = connection.createStatement();
		     ResultSet rs = st.executeQuery("SELECT * FROM claims")) {
			while (rs.next()) {
				ClaimKey key = new ClaimKey(rs.getString("dimension"), rs.getInt("chunk_x"), rs.getInt("chunk_z"));
				map.put(key, new ClaimEntry(
					key,
					ZoneType.fromString(rs.getString("zone_type")),
					rs.getString("faction_id")
				));
			}
		}
		return map;
	}

	public synchronized void saveClaim(ClaimEntry entry) {
		String sql = """
			INSERT INTO claims (dimension, chunk_x, chunk_z, zone_type, faction_id)
			VALUES (?, ?, ?, ?, ?)
			ON CONFLICT(dimension, chunk_x, chunk_z) DO UPDATE SET
				zone_type=excluded.zone_type,
				faction_id=excluded.faction_id;
			""";
		try (PreparedStatement ps = connection.prepareStatement(sql)) {
			ps.setString(1, entry.key().dimension());
			ps.setInt(2, entry.key().chunkX());
			ps.setInt(3, entry.key().chunkZ());
			ps.setString(4, entry.zoneType().name());
			ps.setString(5, entry.factionId());
			ps.executeUpdate();
		} catch (SQLException e) {
			e.printStackTrace();
		}
	}

	public synchronized void deleteClaim(ClaimKey key) {
		try (PreparedStatement ps = connection.prepareStatement("DELETE FROM claims WHERE dimension=? AND chunk_x=? AND chunk_z=?")) {
			ps.setString(1, key.dimension());
			ps.setInt(2, key.chunkX());
			ps.setInt(3, key.chunkZ());
			ps.executeUpdate();
		} catch (SQLException e) {
			e.printStackTrace();
		}
	}

	public synchronized List<AdminRegion> loadAdminRegions() throws SQLException {
		List<AdminRegion> list = new ArrayList<>();
		try (Statement st = connection.createStatement();
		     ResultSet rs = st.executeQuery("SELECT * FROM admin_regions")) {
			while (rs.next()) {
				list.add(new AdminRegion(
					rs.getInt("id"),
					ZoneType.fromString(rs.getString("zone_type")),
					rs.getString("dimension"),
					rs.getInt("min_x"),
					rs.getInt("min_y"),
					rs.getInt("min_z"),
					rs.getInt("max_x"),
					rs.getInt("max_y"),
					rs.getInt("max_z")
				));
			}
		}
		return list;
	}

	public synchronized AdminRegion insertAdminRegion(ZoneType type, String dimension, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
		String sql = """
			INSERT INTO admin_regions (zone_type, dimension, min_x, min_y, min_z, max_x, max_y, max_z)
			VALUES (?, ?, ?, ?, ?, ?, ?, ?);
			""";
		try (PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
			ps.setString(1, type.name());
			ps.setString(2, dimension);
			ps.setInt(3, minX);
			ps.setInt(4, minY);
			ps.setInt(5, minZ);
			ps.setInt(6, maxX);
			ps.setInt(7, maxY);
			ps.setInt(8, maxZ);
			ps.executeUpdate();
			try (ResultSet keys = ps.getGeneratedKeys()) {
				int id = keys.next() ? keys.getInt(1) : 0;
				return new AdminRegion(id, type, dimension, minX, minY, minZ, maxX, maxY, maxZ);
			}
		} catch (SQLException e) {
			e.printStackTrace();
			return null;
		}
	}

	public synchronized void deleteAdminRegion(int id) {
		try (PreparedStatement ps = connection.prepareStatement("DELETE FROM admin_regions WHERE id=?")) {
			ps.setInt(1, id);
			ps.executeUpdate();
		} catch (SQLException e) {
			e.printStackTrace();
		}
	}

	public synchronized Map<ClaimKey, Long> loadClaimLocks() throws SQLException {
		Map<ClaimKey, Long> map = new HashMap<>();
		long now = System.currentTimeMillis();
		try (Statement st = connection.createStatement();
		     ResultSet rs = st.executeQuery("SELECT * FROM claim_locks")) {
			while (rs.next()) {
				long until = rs.getLong("locked_until_ms");
				if (until > now) {
					map.put(new ClaimKey(rs.getString("dimension"), rs.getInt("chunk_x"), rs.getInt("chunk_z")), until);
				}
			}
		}
		return map;
	}

	public synchronized void saveClaimLock(ClaimKey key, long lockedUntilMs) {
		String sql = """
			INSERT INTO claim_locks (dimension, chunk_x, chunk_z, locked_until_ms)
			VALUES (?, ?, ?, ?)
			ON CONFLICT(dimension, chunk_x, chunk_z) DO UPDATE SET
				locked_until_ms=excluded.locked_until_ms;
			""";
		try (PreparedStatement ps = connection.prepareStatement(sql)) {
			ps.setString(1, key.dimension());
			ps.setInt(2, key.chunkX());
			ps.setInt(3, key.chunkZ());
			ps.setLong(4, lockedUntilMs);
			ps.executeUpdate();
		} catch (SQLException e) {
			e.printStackTrace();
		}
	}

	public synchronized void recordPvpKill(UUID killerUuid, UUID victimUuid, String victimFactionId, long timestampMs) {
		String sql = "INSERT INTO pvp_kills (killer_uuid, victim_uuid, victim_faction_id, timestamp_ms) VALUES (?, ?, ?, ?)";
		try (PreparedStatement ps = connection.prepareStatement(sql)) {
			ps.setString(1, killerUuid.toString());
			ps.setString(2, victimUuid.toString());
			ps.setString(3, victimFactionId);
			ps.setLong(4, timestampMs);
			ps.executeUpdate();
		} catch (SQLException e) {
			e.printStackTrace();
		}
	}

	public synchronized Map<UUID, Set<UUID>> loadKillerToVictims() throws SQLException {
		Map<UUID, Set<UUID>> map = new HashMap<>();
		try (Statement st = connection.createStatement();
		     ResultSet rs = st.executeQuery("SELECT killer_uuid, victim_uuid FROM pvp_kills")) {
			while (rs.next()) {
				UUID killer = UUID.fromString(rs.getString("killer_uuid"));
				UUID victim = UUID.fromString(rs.getString("victim_uuid"));
				map.computeIfAbsent(killer, k -> new HashSet<>()).add(victim);
			}
		}
		return map;
	}

	public synchronized Map<UUID, Set<String>> loadKillerToVictimFactions() throws SQLException {
		Map<UUID, Set<String>> map = new HashMap<>();
		try (Statement st = connection.createStatement();
		     ResultSet rs = st.executeQuery("SELECT killer_uuid, victim_faction_id FROM pvp_kills WHERE victim_faction_id IS NOT NULL")) {
			while (rs.next()) {
				UUID killer = UUID.fromString(rs.getString("killer_uuid"));
				String fId = rs.getString("victim_faction_id");
				if (fId != null && !fId.isBlank()) {
					map.computeIfAbsent(killer, k -> new HashSet<>()).add(fId);
				}
			}
		}
		return map;
	}

	public synchronized Map<UUID, BountyEntry> loadBounties() throws SQLException {
		Map<UUID, BountyEntry> map = new HashMap<>();
		try (Statement st = connection.createStatement();
		     ResultSet rs = st.executeQuery("SELECT * FROM bounties")) {
			while (rs.next()) {
				UUID target = UUID.fromString(rs.getString("target_uuid"));
				map.put(target, new BountyEntry(
					target,
					rs.getString("target_name"),
					rs.getDouble("total_amount"),
					rs.getLong("updated_at_ms")
				));
			}
		}
		return map;
	}

	public synchronized void saveBounty(BountyEntry entry) {
		String sql = """
			INSERT INTO bounties (target_uuid, target_name, total_amount, updated_at_ms)
			VALUES (?, ?, ?, ?)
			ON CONFLICT(target_uuid) DO UPDATE SET
				target_name=excluded.target_name,
				total_amount=excluded.total_amount,
				updated_at_ms=excluded.updated_at_ms;
			""";
		try (PreparedStatement ps = connection.prepareStatement(sql)) {
			ps.setString(1, entry.targetUuid().toString());
			ps.setString(2, entry.targetName());
			ps.setDouble(3, entry.totalAmount());
			ps.setLong(4, entry.updatedAtEpochMs());
			ps.executeUpdate();
		} catch (SQLException e) {
			e.printStackTrace();
		}
	}

	public synchronized void deleteBounty(UUID targetUuid) {
		try (PreparedStatement ps = connection.prepareStatement("DELETE FROM bounties WHERE target_uuid=?")) {
			ps.setString(1, targetUuid.toString());
			ps.executeUpdate();
		} catch (SQLException e) {
			e.printStackTrace();
		}
	}

	public synchronized LocationData loadSpawn() throws SQLException {
		try (PreparedStatement ps = connection.prepareStatement("SELECT meta_value FROM server_meta WHERE meta_key='spawn'");
		     ResultSet rs = ps.executeQuery()) {
			if (rs.next()) {
				String raw = rs.getString("meta_value");
				String[] parts = raw.split(";");
				if (parts.length == 6) {
					return new LocationData(
						parts[0],
						Double.parseDouble(parts[1]),
						Double.parseDouble(parts[2]),
						Double.parseDouble(parts[3]),
						Float.parseFloat(parts[4]),
						Float.parseFloat(parts[5])
					);
				}
			}
		}
		return null;
	}

	public synchronized void saveSpawn(LocationData loc) {
		String raw = loc.dimension() + ";" + loc.x() + ";" + loc.y() + ";" + loc.z() + ";" + loc.yaw() + ";" + loc.pitch();
		String sql = """
			INSERT INTO server_meta (meta_key, meta_value) VALUES ('spawn', ?)
			ON CONFLICT(meta_key) DO UPDATE SET meta_value=excluded.meta_value;
			""";
		try (PreparedStatement ps = connection.prepareStatement(sql)) {
			ps.setString(1, raw);
			ps.executeUpdate();
		} catch (SQLException e) {
			e.printStackTrace();
		}
	}

	@Override
	public synchronized void close() {
		try {
			if (connection != null && !connection.isClosed()) {
				connection.close();
			}
		} catch (SQLException e) {
			e.printStackTrace();
		}
	}
}
