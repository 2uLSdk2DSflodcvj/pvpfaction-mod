package fr.pvpfaction.manager;

import fr.pvpfaction.ModContext;
import fr.pvpfaction.entity.ContrebandierEntity;
import fr.pvpfaction.gui.GuiItemHelper;
import fr.pvpfaction.i18n.I18n;
import fr.pvpfaction.i18n.Lang;
import fr.pvpfaction.logic.TrackingItems;
import fr.pvpfaction.model.ZoneType;
import fr.pvpfaction.registry.ModEffects;
import fr.pvpfaction.registry.ModEntities;
import fr.pvpfaction.util.ModUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

public class WildernessTrackingManager {
	public static final String SMUGGLER_ENTITY_TAG = "pvpfaction_smuggler";

	public record SpatialAnomaly(
		long id,
		String dimension,
		double originX,
		double originY,
		double originZ,
		int bearingDegrees,
		String cardinal,
		long expiresAtMs
	) {
	}

	private final ModContext ctx;
	private final AtomicLong anomalyIdSeq = new AtomicLong(1L);
	private final List<SpatialAnomaly> activeAnomalies = new CopyOnWriteArrayList<>();
	// Tracker Player UUID -> Set of already chat-notified anomaly IDs (prevents chat spam while keeping live ActionBar + beam)
	private final Map<UUID, Set<Long>> notifiedAnomaliesByTracker = new ConcurrentHashMap<>();
	// Raider Compass cooldown per player
	private final Map<UUID, Long> lastCompassScanByPlayer = new ConcurrentHashMap<>();
	// Throttles village checks per 64x64 village cell (regionKey -> lastCheckMs)
	private final Map<Long, Long> recentVillageCellChecks = new ConcurrentHashMap<>();
	// Deferred non-blocking queue of chunk centers to inspect on END_SERVER_TICK (never inside ChunkStatusTasks!)
	private final Set<BlockPos> pendingVillageChecks = ConcurrentHashMap.newKeySet();

	private int halfSecondCounter = 0;
	private int villageCheckCounter = 0;

	public WildernessTrackingManager(ModContext ctx) {
		this.ctx = ctx;
	}

	// =========================================================================
	// A. LE CONTREBANDIER / THE SMUGGLER (Marchand Clandestin — Villages >= 8 Villageois)
	// =========================================================================

	public void onChunkLoaded(ServerLevel level, LevelChunk chunk) {
		long cellKey = (((long) (chunk.getPos().x() >> 2)) << 32) ^ ((chunk.getPos().z() >> 2) & 0xFFFFFFFFL);
		long now = System.currentTimeMillis();
		Long prev = recentVillageCellChecks.get(cellKey);
		if (prev != null && (now - prev) < 5_000L) {
			return;
		}
		recentVillageCellChecks.put(cellKey, now);
		if (pendingVillageChecks.size() < 256) {
			pendingVillageChecks.add(new BlockPos((chunk.getPos().x() << 4) + 8, 64, (chunk.getPos().z() << 4) + 8));
		}
	}

	/**
	 * Détecte les villages via les Points d'Intérêt (cloche PoiTypes.MEETING ou lits PoiTypes.HOME) et les villageois chargés,
	 * et garantit l'apparition d'un Contrebandier au centre du village dès qu'au moins 8 villageois vivants sont présents dans un rayon de 64 blocs.
	 * N'effectue AUCUN chargement synchrone de chunk (create = false) pour éviter tout blocage de ServerChunkCache.
	 */
	public boolean evaluateVillageSmugglerSpawn(ServerLevel level, BlockPos aroundPos) {
		if (level.getChunkSource().getChunk(aroundPos.getX() >> 4, aroundPos.getZ() >> 4, ChunkStatus.FULL, false) == null) {
			return false;
		}

		// 1. Anchor around any nearby village Bell (PoiTypes.MEETING) or Bed (PoiTypes.HOME) within 80 blocks if present
		BlockPos villageCenter = level.getPoiManager()
			.findAll(
				holder -> holder.is(PoiTypes.MEETING),
				pos -> true,
				aroundPos,
				80,
				PoiManager.Occupancy.ANY
			)
			.findFirst()
			.orElseGet(() -> level.getPoiManager()
				.findAll(
					holder -> holder.is(PoiTypes.HOME),
					pos -> true,
					aroundPos,
					80,
					PoiManager.Occupancy.ANY
				)
				.findFirst()
				.orElse(aroundPos)
			);

		double radius = ctx.config().smugglerVillageCheckRadius; // 64 blocks
		double radiusSq = radius * radius;
		AABB villageBox = AABB.ofSize(Vec3.atCenterOf(villageCenter), radius * 2.0D, 112.0D, radius * 2.0D);

		List<Villager> livingVillagers = level.getEntitiesOfClass(
			Villager.class,
			villageBox,
			v -> v.isAlive() && v.distanceToSqr(villageCenter.getX() + 0.5, v.getY(), villageCenter.getZ() + 0.5) <= radiusSq
		);

		// Also accept >= 8 occupied village beds (PoiTypes.HOME) if villagers are still waking/spawning on chunk load!
		long occupiedBeds = level.getPoiManager()
			.findAll(
				holder -> holder.is(PoiTypes.HOME),
				pos -> true,
				villageCenter,
				(int) Math.round(radius),
				PoiManager.Occupancy.IS_OCCUPIED
			)
			.count();

		int minRequired = Math.max(1, ctx.config().smugglerMinVillagersRequired); // 8
		if (livingVillagers.size() < minRequired && occupiedBeds < minRequired) {
			return false;
		}

		// Determine exact village spawn anchor: prefer the village Bell (PoiTypes.MEETING), else villager centroid
		Vec3 anchor;
		var bellOpt = level.getPoiManager()
			.findAll(h -> h.is(PoiTypes.MEETING), p -> true, villageCenter, 64, PoiManager.Occupancy.ANY)
			.findFirst();
		if (bellOpt.isPresent()) {
			BlockPos bell = bellOpt.get();
			anchor = new Vec3(bell.getX() + 1.5D, bell.getY(), bell.getZ() + 1.5D);
		} else if (!livingVillagers.isEmpty()) {
			double sumX = 0, sumY = 0, sumZ = 0;
			for (Villager v : livingVillagers) {
				sumX += v.getX();
				sumY += v.getY();
				sumZ += v.getZ();
			}
			anchor = new Vec3(sumX / livingVillagers.size(), sumY / livingVillagers.size(), sumZ / livingVillagers.size());
		} else {
			anchor = Vec3.atCenterOf(villageCenter);
		}

		int spawnX = (int) Math.floor(anchor.x);
		int spawnZ = (int) Math.floor(anchor.z);

		// Non-blocking chunk lookup (create = false): NEVER block ServerChunkCache if the village center chunk isn't FULL yet!
		if (!(level.getChunkSource().getChunk(spawnX >> 4, spawnZ >> 4, ChunkStatus.FULL, false) instanceof LevelChunk targetChunk)) {
			return false;
		}

		// Strictly enforce max 1 Contrebandier per village (check 112-block radius around village anchor)
		AABB smugglerCheckBox = AABB.ofSize(anchor, 224.0D, 128.0D, 224.0D);
		List<WanderingTrader> existingSmugglers = level.getEntitiesOfClass(
			WanderingTrader.class,
			smugglerCheckBox,
			wt -> wt.isAlive() && isSmuggler(wt)
		);
		if (!existingSmugglers.isEmpty()) {
			return false;
		}

		// Read height directly from the already-loaded LevelChunk heightmap (+1 = block above top solid surface)
		int surfaceY = targetChunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spawnX & 15, spawnZ & 15) + 1;
		BlockPos spawnPos = new BlockPos(spawnX, Math.max(level.getMinY() + 1, surfaceY), spawnZ);

		spawnSmugglerAt(level, spawnPos.getX() + 0.5, spawnPos.getY(), spawnPos.getZ() + 0.5);
		return true;
	}

	public WanderingTrader spawnSmugglerAt(ServerLevel level, double x, double y, double z) {
		ContrebandierEntity smuggler = new ContrebandierEntity(ModEntities.CONTREBANDIER, level);
		smuggler.setPos(x, y, z);
		smuggler.initSmugglerProperties();
		level.addFreshEntity(smuggler);
		return smuggler;
	}

	public boolean isSmuggler(net.minecraft.world.entity.Entity entity) {
		return entity instanceof ContrebandierEntity
			|| (entity instanceof WanderingTrader && entity.entityTags().contains(SMUGGLER_ENTITY_TAG));
	}

	public void openSmugglerBarterGui(ServerPlayer player) {
		if (ctx.duels().isInDuel(player.getUUID())) {
			I18n.sendActionBar(player,
				"§c✖ Indisponible en duel !",
				"§c✖ Unavailable during a duel!");
			return;
		}

		boolean en = I18n.isEn(player);
		SimpleContainer container = new SimpleContainer(45);
		ItemStack bg = GuiItemHelper.createIcon(Items.STAINED_GLASS_PANE.black(), "§8 ");
		for (int i = 0; i < 45; i++) {
			container.setItem(i, bg.copy());
		}

		container.setItem(4, GuiItemHelper.createIcon(
			Items.ENDER_EYE,
			en ? "§5§lBlack Market — Smuggler" : "§5§lMarché Clandestin — Contrebandier",
			en ? List.of(
				"§7These tracking tools can neither be crafted",
				"§7nor bought with regular money.",
				"§7Exclusive barter for ultra-rare relics!"
			) : List.of(
				"§7Ces outils de traque ne peuvent ni être craftés,",
				"§7ni être achetés avec de l'argent classique.",
				"§7Troc exclusif contre des reliques ultra-rares !"
			)
		));

		// Offer 1 (Slot 19): 1 Nether Star -> 1 Short Tracker Potion (5 min / 30m)
		container.setItem(19, GuiItemHelper.createIcon(
			Items.NETHER_STAR,
			en ? "§d§lBarter #1: Short Tracker (5 min)" : "§d§lTroc #1 : Traceur Court (5 min)",
			en ? List.of(
				"§7Required cost: §f1x Nether Star",
				"§7Reward: §d1x TP Tracker Potion (5 min — 30 blocks)",
				"",
				"§e▶ Click to barter!"
			) : List.of(
				"§7Coût requis : §f1x Étoile du Nether",
				"§7Récompense : §d1x Potion de Traceur de TP (5 min — 30 blocs)",
				"",
				"§e▶ Cliquez pour échanger !"
			)
		));

		// Offer 2 (Slot 21): 1 Elytra -> 1 Basic Raider Compass (3 uses)
		container.setItem(21, GuiItemHelper.createIcon(
			Items.COMPASS,
			en ? "§6§lBarter #2: Raider Compass (3 charges)" : "§6§lTroc #2 : Boussole de Pilleur (3 charges)",
			en ? List.of(
				"§7Required cost: §f1x Elytra (unbroken)",
				"§7Reward: §61x Raider Compass (3 uses)",
				"",
				"§e▶ Click to barter!"
			) : List.of(
				"§7Coût requis : §f1x Élytre (intacte)",
				"§7Récompense : §61x Boussole de Pilleur (3 utilisations)",
				"",
				"§e▶ Cliquez pour échanger !"
			)
		));

		// Offer 3 (Slot 22): 1 Elytra -> 1 Medium Tracker Potion (15 min / 45m)
		container.setItem(22, GuiItemHelper.createIcon(
			Items.POTION,
			en ? "§d§lBarter #3: Medium Tracker (15 min)" : "§d§lTroc #3 : Traceur Moyen (15 min)",
			en ? List.of(
				"§7Required cost: §f1x Elytra (unbroken)",
				"§7Reward: §d1x TP Tracker Potion (15 min — 45 blocks)",
				"",
				"§e▶ Click to barter!"
			) : List.of(
				"§7Coût requis : §f1x Élytre (intacte)",
				"§7Récompense : §d1x Potion de Traceur de TP (15 min — 45 blocs)",
				"",
				"§e▶ Cliquez pour échanger !"
			)
		));

		// Offer 4 (Slot 23): 1 Mace -> 1 Reinforced Raider Compass (6 uses) + 1 Long Tracker Potion (30 min)
		container.setItem(23, GuiItemHelper.createIcon(
			Items.MACE,
			en ? "§b§lBarter #4: Reinforced Tracker Pack" : "§b§lTroc #4 : Pack Traqueur Renforcé",
			en ? List.of(
				"§7Required cost: §f1x Mace",
				"§7Rewards:",
				" §8• §b1x Reinforced Raider Compass (6 uses)",
				" §8• §51x TP Tracker Potion (Long — 30 min / 60m)",
				"",
				"§e▶ Click to barter!"
			) : List.of(
				"§7Coût requis : §f1x Masse (Mace)",
				"§7Récompenses :",
				" §8• §b1x Boussole de Pilleur Renforcée (6 utilisations)",
				" §8• §51x Potion de Traceur de TP (Longue — 30 min / 60m)",
				"",
				"§e▶ Cliquez pour échanger !"
			)
		));

		// Offer 5 (Slot 25): 1 Dragon Egg -> 1 Master Raider Compass (15 uses) + 3 Long Tracker Potions (30 min)
		container.setItem(25, GuiItemHelper.createIcon(
			Items.DRAGON_EGG,
			en ? "§5§lBarter #5: Master Raider Pack" : "§5§lTroc #5 : Pack Maître Pilleur",
			en ? List.of(
				"§7Required cost: §d1x Dragon Egg",
				"§7Rewards:",
				" §8• §d1x Master Raider Compass (15 uses)",
				" §8• §53x TP Tracker Potions (Long — 30 min / 60m)",
				"",
				"§e▶ Click to barter!"
			) : List.of(
				"§7Coût requis : §d1x Œuf de Dragon",
				"§7Récompenses :",
				" §8• §d1x Boussole de Pilleur Maîtresse (15 utilisations)",
				" §8• §53x Potions de Traceur de TP (Longue — 30 min / 60m)",
				"",
				"§e▶ Cliquez pour échanger !"
			)
		));

		player.openMenu(new SimpleMenuProvider(
			(syncId, inv, p) -> new ChestMenu(MenuType.GENERIC_9x5, syncId, inv, container, 5) {
				@Override
				public void clicked(int slotId, int button, ContainerInput input, Player clicker) {
					if (slotId >= 0 && slotId < 45 && clicker instanceof ServerPlayer sp) {
						handleSmugglerTradeClick(sp, slotId);
					}
				}

				@Override
				public ItemStack quickMoveStack(Player clicker, int index) {
					return ItemStack.EMPTY;
				}
			},
			Component.literal(en ? "§5§lSmuggler — Black Market Barter" : "§5§lContrebandier — Troc Clandestin")
		));
	}

	private void handleSmugglerTradeClick(ServerPlayer player, int slot) {
		switch (slot) {
			case 19 -> {
				if (consumeSingleItemFromInventory(player, Items.NETHER_STAR, false)) {
					ModUtil.giveOrDrop(player, TrackingItems.createTrackerPotion(TrackingItems.TrackerPotionTier.SHORT));
					onSuccessfulBarter(player,
						"1x Potion de Traceur de TP (Courte — 5 min)",
						"1x TP Tracker Potion (Short — 5 min)");
				} else {
					I18n.sendChat(player,
						"§c✖ Il vous faut §f1x Étoile du Nether §cdans votre inventaire !",
						"§c✖ You need §f1x Nether Star §cin your inventory!");
				}
			}
			case 21 -> {
				if (consumeSingleItemFromInventory(player, Items.ELYTRA, true)) {
					ModUtil.giveOrDrop(player, TrackingItems.createRaiderCompass(TrackingItems.RaiderCompassTier.BASIC));
					onSuccessfulBarter(player,
						"1x Boussole de Pilleur (3 utilisations)",
						"1x Raider Compass (3 uses)");
				} else {
					I18n.sendChat(player,
						"§c✖ Il vous faut §f1x Élytre non brisée §cdans votre inventaire !",
						"§c✖ You need §f1x unbroken Elytra §cin your inventory!");
				}
			}
			case 22 -> {
				if (consumeSingleItemFromInventory(player, Items.ELYTRA, true)) {
					ModUtil.giveOrDrop(player, TrackingItems.createTrackerPotion(TrackingItems.TrackerPotionTier.MEDIUM));
					onSuccessfulBarter(player,
						"1x Potion de Traceur de TP (Moyenne — 15 min)",
						"1x TP Tracker Potion (Medium — 15 min)");
				} else {
					I18n.sendChat(player,
						"§c✖ Il vous faut §f1x Élytre non brisée §cdans votre inventaire !",
						"§c✖ You need §f1x unbroken Elytra §cin your inventory!");
				}
			}
			case 23 -> {
				if (consumeSingleItemFromInventory(player, Items.MACE, true)) {
					ModUtil.giveOrDrop(player, TrackingItems.createRaiderCompass(TrackingItems.RaiderCompassTier.REINFORCED));
					ModUtil.giveOrDrop(player, TrackingItems.createTrackerPotion(TrackingItems.TrackerPotionTier.LONG));
					onSuccessfulBarter(player,
						"1x Boussole Renforcée (6 charges) + 1x Potion Longue (30 min)",
						"1x Reinforced Compass (6 charges) + 1x Long Potion (30 min)");
				} else {
					I18n.sendChat(player,
						"§c✖ Il vous faut §f1x Masse (Mace) §cdans votre inventaire !",
						"§c✖ You need §f1x Mace §cin your inventory!");
				}
			}
			case 25 -> {
				if (consumeSingleItemFromInventory(player, Items.DRAGON_EGG, false)) {
					ModUtil.giveOrDrop(player, TrackingItems.createRaiderCompass(TrackingItems.RaiderCompassTier.MASTER));
					for (int i = 0; i < 3; i++) {
						ModUtil.giveOrDrop(player, TrackingItems.createTrackerPotion(TrackingItems.TrackerPotionTier.LONG));
					}
					onSuccessfulBarter(player,
						"1x Boussole Maîtresse (15 charges) + 3x Potions Longues (30 min)",
						"1x Master Compass (15 charges) + 3x Long Potions (30 min)");
				} else {
					I18n.sendChat(player,
						"§c✖ Il vous faut §d1x Œuf de Dragon §cdans votre inventaire !",
						"§c✖ You need §d1x Dragon Egg §cin your inventory!");
				}
			}
			default -> {
			}
		}
	}

	private boolean consumeSingleItemFromInventory(ServerPlayer player, Item requiredItem, boolean rejectBroken) {
		var nonEquip = player.getInventory().getNonEquipmentItems();
		for (int i = 0; i < nonEquip.size(); i++) {
			ItemStack st = nonEquip.get(i);
			if (!st.isEmpty() && st.is(requiredItem) && !DuelManager.isDuelKitStack(st)) {
				if (rejectBroken && st.isBroken()) {
					continue;
				}
				st.shrink(1);
				if (st.isEmpty()) {
					nonEquip.set(i, ItemStack.EMPTY);
				}
				player.inventoryMenu.broadcastChanges();
				return true;
			}
		}
		return false;
	}

	private void onSuccessfulBarter(ServerPlayer player, String summaryFr, String summaryEn) {
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.VILLAGER_CELEBRATE, SoundSource.PLAYERS, 1.0F, 0.85F);
		I18n.sendChat(player,
			"§5§l[Contrebandier] §dTroc conclu : vous recevez §f" + summaryFr + " §d!",
			"§5§l[Smuggler] §dBarter completed: you receive §f" + summaryEn + "§d!");
	}

	// =========================================================================
	// B. LA BOUSSOLE DE PILLEUR / RAIDER COMPASS (Wilderness Container Scan — 250m)
	// =========================================================================

	public boolean handleRaiderCompassUse(ServerPlayer player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (!TrackingItems.isRaiderCompass(stack)) {
			return false;
		}

		long now = System.currentTimeMillis();
		long cooldownMs = ctx.config().raiderCompassCooldownSeconds * 1000L;
		Long lastScan = lastCompassScanByPlayer.get(player.getUUID());
		if (lastScan != null && (now - lastScan) < cooldownMs) {
			int remSec = (int) Math.ceil((cooldownMs - (now - lastScan)) / 1000.0);
			I18n.sendActionBar(player,
				"§e⏳ Boussole de Pilleur en recharge : encore §6" + remSec + "s§e.",
				"§e⏳ Raider Compass on cooldown: §6" + remSec + "s §eremaining.");
			return true;
		}

		CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
		CompoundTag tag = cd != null ? cd.copyTag() : new CompoundTag();
		int maxCharges = tag.getIntOr(TrackingItems.NBT_MAX_CHARGES, 3);
		int remaining = tag.getIntOr(TrackingItems.NBT_REMAINING_CHARGES, 0);
		if (remaining <= 0) {
			player.setItemInHand(hand, ItemStack.EMPTY);
			I18n.sendChat(player,
				"§c✖ Cette Boussole de Pilleur est épuisée et se brise.",
				"§c✖ This Raider Compass is depleted and shatters.");
			return true;
		}

		// Consume 1 charge and start 60s cooldown immediately
		int newRemaining = remaining - 1;
		lastCompassScanByPlayer.put(player.getUUID(), now);
		player.getCooldowns().addCooldown(stack, ctx.config().raiderCompassCooldownSeconds * 20);

		ServerLevel level = (ServerLevel) player.level();
		String dimId = ModUtil.dimensionId(level);
		double maxRadius = ctx.config().raiderCompassScanRadiusBlocks; // 250 blocks
		double maxRadiusSq = maxRadius * maxRadius;
		int chunkRadius = (int) Math.ceil(maxRadius / 16.0D);

		int playerCx = player.blockPosition().getX() >> 4;
		int playerCz = player.blockPosition().getZ() >> 4;

		int bestContainerCount = 0;
		double bestDistSq = Double.MAX_VALUE;
		BlockPos bestChunkCenter = null;

		for (int dx = -chunkRadius; dx <= chunkRadius; dx++) {
			for (int dz = -chunkRadius; dz <= chunkRadius; dz++) {
				int cx = playerCx + dx;
				int cz = playerCz + dz;
				double centerX = (cx << 4) + 8.0D;
				double centerZ = (cz << 4) + 8.0D;

				double ddx = centerX - player.getX();
				double ddz = centerZ - player.getZ();
				double distSq = ddx * ddx + ddz * ddz;
				if (distSq > maxRadiusSq) {
					continue;
				}

				// Strictly scan ONLY unclaimed Wilderness chunks (ignore Factions, SafeZones, WarZones)
				ClaimManager.ResolvedZone zone = ctx.claims().resolveZoneAt(dimId, (int) centerX, player.blockPosition().getY(), (int) centerZ);
				if (zone.zoneType() != ZoneType.WILDERNESS) {
					continue;
				}

				if (!(level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false) instanceof LevelChunk chunk)) {
					continue;
				}

				int containersInChunk = countValidStorageContainers(chunk);
				if (containersInChunk >= ctx.config().raiderCompassMinContainers) {
					if (containersInChunk > bestContainerCount || (containersInChunk == bestContainerCount && distSq < bestDistSq)) {
						bestContainerCount = containersInChunk;
						bestDistSq = distSq;
						bestChunkCenter = new BlockPos((cx << 4) + 8, player.blockPosition().getY(), (cz << 4) + 8);
					}
				}
			}
		}

		if (bestChunkCenter == null) {
			if (newRemaining <= 0) {
				player.setItemInHand(hand, ItemStack.EMPTY);
				level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ITEM_BREAK.value(), SoundSource.PLAYERS, 0.9F, 0.9F);
				I18n.sendChat(player,
					"§7« Aucun signal détecté dans les environs » §8(Dernière charge consommée — la boussole s'est brisée).",
					"§7\"No signal detected nearby\" §8(Last charge consumed — the compass shattered).");
			} else {
				TrackingItems.updateCompassState(stack, newRemaining, maxCharges, null, 0L);
				I18n.sendChat(player,
					"§7« Aucun signal détecté dans les environs » §8(Charges restantes : §e" + newRemaining + "/" + maxCharges + "§8).",
					"§7\"No signal detected nearby\" §8(Charges remaining: §e" + newRemaining + "/" + maxCharges + "§8).");
			}
			I18n.sendActionBar(player,
				"§7📡 Aucun signal détecté dans les environs.",
				"§7📡 No signal detected nearby.");
			return true;
		}

		// Signal found! Lock compass needle toward target chunk for 30 seconds without revealing exact coordinates!
		long signalExpiresMs = now + (ctx.config().raiderCompassPointDurationSeconds * 1000L);
		GlobalPos targetGlobal = GlobalPos.of(level.dimension(), bestChunkCenter);
		TrackingItems.updateCompassState(stack, newRemaining, maxCharges, targetGlobal, signalExpiresMs);

		Lang lang = I18n.langOf(player);
		int bearing = TrackingItems.computeCompassBearingDegrees(player.getX(), player.getZ(), bestChunkCenter.getX() + 0.5D, bestChunkCenter.getZ() + 0.5D);
		String cardinal = TrackingItems.cardinalFromBearing(bearing, lang);
		String intensityLabel = TrackingItems.classifyContainerSignal(bestContainerCount, lang);

		level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.LODESTONE_COMPASS_LOCK, SoundSource.PLAYERS, 1.0F, 1.1F);
		if (lang == Lang.EN) {
			ModUtil.sendChat(player, "§6§l[Raider Compass] " + intensityLabel + " §fdetected heading §e§l" + cardinal
				+ " §r§7(Needle locked 30s | Charges: §e" + newRemaining + "/" + maxCharges + "§7)!");
			ModUtil.sendActionBar(player, "§6📡 " + intensityLabel + " §7➔ Heading: §e" + cardinal);
		} else {
			ModUtil.sendChat(player, "§6§l[Boussole de Pilleur] " + intensityLabel + " §fdétecté en direction §e§l" + cardinal
				+ " §r§7(Aiguille verrouillée 30s | Charges : §e" + newRemaining + "/" + maxCharges + "§7) !");
			ModUtil.sendActionBar(player, "§6📡 " + intensityLabel + " §7➔ Direction : §e" + cardinal);
		}
		return true;
	}

	public static int countValidStorageContainers(LevelChunk chunk) {
		int count = 0;
		for (BlockEntity be : chunk.getBlockEntities().values()) {
			if (be instanceof ChestBlockEntity
				|| be instanceof BarrelBlockEntity
				|| be instanceof ShulkerBoxBlockEntity
				|| be instanceof HopperBlockEntity
				|| be instanceof AbstractFurnaceBlockEntity) {
				count++;
			}
		}
		return count;
	}

	private void tickActiveCompasses(MinecraftServer server, long now) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			var nonEquip = player.getInventory().getNonEquipmentItems();
			boolean changed = false;
			for (int i = 0; i < nonEquip.size(); i++) {
				ItemStack st = nonEquip.get(i);
				if (TrackingItems.isRaiderCompass(st)) {
					CustomData cd = st.get(DataComponents.CUSTOM_DATA);
					if (cd != null) {
						CompoundTag tag = cd.copyTag();
						long exp = tag.getLongOr(TrackingItems.NBT_SIGNAL_EXPIRES_MS, 0L);
						if (exp > 0L && now >= exp) {
							int rem = tag.getIntOr(TrackingItems.NBT_REMAINING_CHARGES, 0);
							int max = tag.getIntOr(TrackingItems.NBT_MAX_CHARGES, 3);
							if (rem <= 0) {
								nonEquip.set(i, ItemStack.EMPTY);
								I18n.sendChat(player,
									"§7Votre Boussole de Pilleur a épuisé sa dernière charge et se dissipe.",
									"§7Your Raider Compass depleted its final charge and dissipates.");
							} else {
								TrackingItems.updateCompassState(st, rem, max, null, 0L);
								I18n.sendActionBar(player,
									"§7📡 Signal de la Boussole de Pilleur expiré.",
									"§7📡 Raider Compass signal expired.");
							}
							changed = true;
						}
					}
				}
			}
			if (changed) {
				player.inventoryMenu.broadcastChanges();
			}
		}
	}

	// =========================================================================
	// C. TRACEUR DE TÉLÉPORTATION / TP TRACKER (Spatial Anomalies & Perception)
	// =========================================================================

	/**
	 * Enregistre une Anomalie Spatiale invisible pendant 60s au point de départ
	 * si la destination d'un /home ou /tpa se situe en zone non-claim (Nature / Wilderness).
	 */
	public void recordTeleportAnomalyIfNatureDestination(
		ServerLevel originLevel,
		double originX,
		double originY,
		double originZ,
		ServerLevel destLevel,
		double destX,
		double destY,
		double destZ
	) {
		BlockPos destPos = BlockPos.containing(destX, destY, destZ);
		ClaimManager.ResolvedZone destZone = ctx.claims().resolveZoneAt(destLevel, destPos);
		if (destZone.zoneType() != ZoneType.WILDERNESS) {
			return;
		}
		int bearing = TrackingItems.computeCompassBearingDegrees(originX, originZ, destX, destZ);
		String cardinal = TrackingItems.cardinalFromBearing(bearing);
		long expires = System.currentTimeMillis() + (ctx.config().tpAnomalyDurationSeconds * 1000L);

		SpatialAnomaly anomaly = new SpatialAnomaly(
			anomalyIdSeq.getAndIncrement(),
			ModUtil.dimensionId(originLevel),
			originX,
			originY,
			originZ,
			bearing,
			cardinal,
			expires
		);
		activeAnomalies.add(anomaly);
	}

	public void tick(MinecraftServer server) {
		halfSecondCounter++;
		if (halfSecondCounter >= 10) {
			halfSecondCounter = 0;
			long now = System.currentTimeMillis();
			tickActiveCompasses(server, now);
			tickSpatialAnomalies(server, now);
		}

		// Drain deferred chunk-load village checks safely during END_SERVER_TICK (up to 4 cells per tick)
		if (!pendingVillageChecks.isEmpty()) {
			ServerLevel overworld = server.overworld();
			int processed = 0;
			var it = pendingVillageChecks.iterator();
			while (it.hasNext() && processed < 4) {
				BlockPos pos = it.next();
				it.remove();
				evaluateVillageSmugglerSpawn(overworld, pos);
				processed++;
			}
		}

		// Every 3 seconds (60 ticks), scan around Overworld players for villages with >= 8 villagers or occupied beds
		villageCheckCounter++;
		if (villageCheckCounter >= 60) {
			villageCheckCounter = 0;
			ServerLevel overworld = server.overworld();
			for (ServerPlayer player : overworld.players()) {
				evaluateVillageSmugglerSpawn(overworld, player.blockPosition());
			}
		}
	}

	private void tickSpatialAnomalies(MinecraftServer server, long now) {
		activeAnomalies.removeIf(a -> now >= a.expiresAtMs());
		if (activeAnomalies.isEmpty() || ModEffects.SPATIAL_PERCEPTION == null) {
			return;
		}

		DustParticleOptions purpleBeam = new DustParticleOptions(0xB020FF, 1.55F);

		for (ServerPlayer tracker : server.getPlayerList().getPlayers()) {
			MobEffectInstance effect = tracker.getEffect(ModEffects.SPATIAL_PERCEPTION);
			if (effect == null) {
				continue;
			}
			Lang trackerLang = I18n.langOf(tracker);
			int radius = TrackingItems.TrackerPotionTier.radiusForAmplifier(effect.getAmplifier());
			double radiusSq = (double) radius * (double) radius;
			ServerLevel level = (ServerLevel) tracker.level();
			String trackerDim = ModUtil.dimensionId(level);

			SpatialAnomaly closest = null;
			double closestDistSq = Double.MAX_VALUE;

			for (SpatialAnomaly anomaly : activeAnomalies) {
				if (!anomaly.dimension().equals(trackerDim)) {
					continue;
				}
				double dx = anomaly.originX() - tracker.getX();
				double dy = anomaly.originY() - tracker.getY();
				double dz = anomaly.originZ() - tracker.getZ();
				double distSq = dx * dx + dy * dy + dz * dz;
				if (distSq <= radiusSq) {
					// Render purple vertical particle beam at exact departure point exclusively for this tracker!
					for (double yOffset = 0.0D; yOffset <= 6.0D; yOffset += 0.5D) {
						level.sendParticles(
							tracker,
							purpleBeam,
							true,
							true,
							anomaly.originX(),
							anomaly.originY() + yOffset,
							anomaly.originZ(),
							1,
							0.04D, 0.0D, 0.04D, 0.0D
						);
					}
					level.sendParticles(
						tracker,
						ParticleTypes.PORTAL,
						true,
						true,
						anomaly.originX(),
						anomaly.originY() + 1.0D,
						anomaly.originZ(),
						6,
						0.25D, 0.5D, 0.25D, 0.1D
					);

					if (distSq < closestDistSq) {
						closestDistSq = distSq;
						closest = anomaly;
					}

					// First-time chat log per anomaly ID for easy multi-point triangulation
					Set<Long> seen = notifiedAnomaliesByTracker.computeIfAbsent(tracker.getUUID(), k -> ConcurrentHashMap.newKeySet());
					if (seen.add(anomaly.id())) {
						int remSec = Math.max(1, (int) Math.ceil((anomaly.expiresAtMs() - now) / 1000.0));
						String localizedCardinal = TrackingItems.cardinalFromBearing(anomaly.bearingDegrees(), trackerLang);
						if (trackerLang == Lang.EN) {
							ModUtil.sendChat(tracker, "§5§l[TP Tracker] §dSpatial Anomaly spotted at §7["
								+ (int) Math.floor(anomaly.originX()) + ", " + (int) Math.floor(anomaly.originZ())
								+ "] §d➔ Teleport heading: §f§l" + localizedCardinal + " §e(" + anomaly.bearingDegrees() + "°) §8[Expires in " + remSec + "s]");
						} else {
							ModUtil.sendChat(tracker, "§5§l[Traceur TP] §dAnomalie Spatiale repérée en §7["
								+ (int) Math.floor(anomaly.originX()) + ", " + (int) Math.floor(anomaly.originZ())
								+ "] §d➔ Cap de téléportation : §f§l" + localizedCardinal + " §e(" + anomaly.bearingDegrees() + "°) §8[Expire dans " + remSec + "s]");
						}
					}
				}
			}

			if (closest != null) {
				String localizedCardinal = TrackingItems.cardinalFromBearing(closest.bearingDegrees(), trackerLang);
				if (trackerLang == Lang.EN) {
					ModUtil.sendActionBar(tracker, "§5✦ TP Anomaly ➔ Heading: §d§l" + localizedCardinal + " §f(" + closest.bearingDegrees() + "°)");
				} else {
					ModUtil.sendActionBar(tracker, "§5✦ Anomalie TP ➔ Direction : §d§l" + localizedCardinal + " §f(" + closest.bearingDegrees() + "°)");
				}
			}
		}
	}
}
