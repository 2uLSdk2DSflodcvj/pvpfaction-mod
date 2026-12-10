package fr.pvpfaction;

import fr.pvpfaction.config.ModConfig;
import fr.pvpfaction.gui.ServerGuiManager;
import fr.pvpfaction.manager.BountyManager;
import fr.pvpfaction.manager.ClaimManager;
import fr.pvpfaction.manager.CombatManager;
import fr.pvpfaction.manager.DuelManager;
import fr.pvpfaction.manager.EconomyManager;
import fr.pvpfaction.manager.FactionManager;
import fr.pvpfaction.manager.GloryManager;
import fr.pvpfaction.manager.PlayerManager;
import fr.pvpfaction.manager.RankManager;
import fr.pvpfaction.manager.ScoreboardManager;
import fr.pvpfaction.manager.TeleportManager;
import fr.pvpfaction.manager.TradeManager;
import fr.pvpfaction.manager.WildernessTrackingManager;
import fr.pvpfaction.storage.DatabaseManager;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.file.Path;

public final class ModContext {
	private static volatile ModContext instance;

	private final Path configPath;
	private final ModConfig config;
	private final DatabaseManager db;
	private final PlayerManager players;
	private final CombatManager combat;
	private final TeleportManager teleports;
	private final DuelManager duels;
	private final FactionManager factions;
	private final ClaimManager claims;
	private final EconomyManager economy;
	private final TradeManager trades;
	private final BountyManager bounties;
	private final GloryManager glory;
	private final RankManager ranks;
	private final ScoreboardManager scoreboard;
	private final WildernessTrackingManager tracking;
	private final ServerGuiManager guis;

	private ModContext(MinecraftServer server) throws Exception {
		this.configPath = FabricLoader.getInstance().getConfigDir().resolve("pvpfaction.json");
		this.config = ModConfig.load(this.configPath);

		Path worldRoot = server.getWorldPath(LevelResource.ROOT);
		Path dbPath = worldRoot.resolve("pvpfaction").resolve("pvpfaction.db");
		this.db = new DatabaseManager(dbPath);

		this.players = new PlayerManager(this, db.loadAllPlayers(config.startingGlory, config.playerStartingPower, config.playerMaxPower));
		this.combat = new CombatManager(this);
		this.teleports = new TeleportManager(this, db.loadSpawn());
		this.duels = new DuelManager(this);
		this.factions = new FactionManager(
			this,
			db.loadAllFactions(),
			db.loadRelations(),
			db.loadKillerToVictims(),
			db.loadKillerToVictimFactions()
		);
		this.claims = new ClaimManager(
			this,
			db.loadClaims(),
			db.loadAdminRegions(),
			db.loadClaimLocks()
		);
		this.economy = new EconomyManager(this);
		this.trades = new TradeManager(this);
		this.bounties = new BountyManager(this, db.loadBounties());
		this.glory = new GloryManager(this);
		this.ranks = new RankManager(this);
		this.scoreboard = new ScoreboardManager(this);
		this.tracking = new WildernessTrackingManager(this);
		this.guis = new ServerGuiManager(this);
	}

	public static synchronized void init(MinecraftServer server) {
		shutdown(server);
		try {
			instance = new ModContext(server);
		} catch (Exception e) {
			throw new RuntimeException("Failed to initialize PvPFaction ModContext", e);
		}
	}

	public static synchronized void shutdown(MinecraftServer server) {
		ModContext current = instance;
		if (current != null) {
			try {
				if (server != null) {
					current.duels.shutdownCleanup(server);
					current.factions.flushAllFactionBanks(server.registryAccess());
					current.ranks.flushAllPersonalBanks(server.registryAccess());
				}
			} catch (Exception e) {
				e.printStackTrace();
			} finally {
				current.db.close();
				instance = null;
			}
		}
	}

	public static ModContext get() {
		return instance;
	}

	public ModConfig config() {
		return config;
	}

	public void saveConfig() {
		if (config != null && configPath != null) {
			config.save(configPath);
		}
	}

	public DatabaseManager db() {
		return db;
	}

	public PlayerManager players() {
		return players;
	}

	public CombatManager combat() {
		return combat;
	}

	public TeleportManager teleports() {
		return teleports;
	}

	public DuelManager duels() {
		return duels;
	}

	public FactionManager factions() {
		return factions;
	}

	public ClaimManager claims() {
		return claims;
	}

	public EconomyManager economy() {
		return economy;
	}

	public TradeManager trades() {
		return trades;
	}

	public BountyManager bounties() {
		return bounties;
	}

	public GloryManager glory() {
		return glory;
	}

	public RankManager ranks() {
		return ranks;
	}

	public ScoreboardManager scoreboard() {
		return scoreboard;
	}

	public WildernessTrackingManager tracking() {
		return tracking;
	}

	public ServerGuiManager guis() {
		return guis;
	}
}
