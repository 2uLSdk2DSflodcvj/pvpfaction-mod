package fr.pvpfaction.logic;

import fr.pvpfaction.ModContext;
import fr.pvpfaction.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Handles 3x3 area mining for the Endgame Tungsten Pickaxe ({@link ModItems#TUNGSTEN_PICKAXE}):
 * - Automatically orients the 3x3 plane perpendicular to the block face being mined (vertical tunnel walls or horizontal floor/ceiling).
 * - Respects Faction Claims, SafeZones, WarZones, BlockEntities (containers/spawners), unbreakable blocks, and hardness tiers.
 * - Uses {@code ServerPlayerGameMode.destroyBlock} with recursion protection so Fortune, Silk Touch, Unbreaking, XP, and durability work natively.
 * - Holding Sneak (Shift) temporarily mines 1x1 for precision building (configurable in {@code ModConfig}).
 */
public final class TungstenPickaxe3x3Helper {
	public static final float PLATINUM_MINING_SPEED = 16.0F;
	public static final float TITANIUM_MINING_SPEED = 24.0F;
	public static final float TUNGSTEN_MINING_SPEED = 35.0F;

	private static final long HIT_FACE_EXPIRY_MS = 15_000L;

	private record HitFaceEntry(BlockPos pos, Direction face, long timestampMs) {
	}

	private static final Map<UUID, HitFaceEntry> LAST_HIT_FACES = new ConcurrentHashMap<>();
	private static final Set<UUID> ACTIVE_3X3_BREAKERS = ConcurrentHashMap.newKeySet();

	private TungstenPickaxe3x3Helper() {
	}

	public static void recordHitFace(UUID playerUuid, BlockPos pos, Direction face) {
		if (playerUuid != null && pos != null && face != null) {
			LAST_HIT_FACES.put(playerUuid, new HitFaceEntry(pos.immutable(), face, System.currentTimeMillis()));
		}
	}

	public static void clearPlayer(UUID playerUuid) {
		if (playerUuid != null) {
			LAST_HIT_FACES.remove(playerUuid);
			ACTIVE_3X3_BREAKERS.remove(playerUuid);
		}
	}

	public static Direction resolveMiningFace(ServerPlayer player, BlockPos brokenPos) {
		HitFaceEntry entry = LAST_HIT_FACES.get(player.getUUID());
		long now = System.currentTimeMillis();
		if (entry != null && (now - entry.timestampMs()) <= HIT_FACE_EXPIRY_MS && entry.pos().equals(brokenPos)) {
			return entry.face();
		}
		return fallbackFaceFromLook(player.getXRot(), player.getDirection());
	}

	public static Direction fallbackFaceFromLook(float pitchDegrees, Direction horizontalFacing) {
		if (pitchDegrees > 50.0F) {
			return Direction.UP;
		}
		if (pitchDegrees < -50.0F) {
			return Direction.DOWN;
		}
		return horizontalFacing != null ? horizontalFacing.getOpposite() : Direction.NORTH;
	}

	/**
	 * Computes the 8 surrounding block positions in the 3x3 plane perpendicular to {@code minedFace}.
	 */
	public static List<BlockPos> compute3x3Neighbors(BlockPos center, Direction minedFace) {
		List<BlockPos> neighbors = new ArrayList<>(8);
		Direction.Axis axis = (minedFace != null ? minedFace : Direction.NORTH).getAxis();
		for (int a = -1; a <= 1; a++) {
			for (int b = -1; b <= 1; b++) {
				if (a == 0 && b == 0) {
					continue;
				}
				switch (axis) {
					case Y -> neighbors.add(center.offset(a, 0, b)); // Horizontal 3x3 (XZ plane)
					case Z -> neighbors.add(center.offset(a, b, 0)); // North/South wall 3x3 (XY plane)
					case X -> neighbors.add(center.offset(0, b, a)); // East/West wall 3x3 (ZY plane)
				}
			}
		}
		return neighbors;
	}

	/**
	 * Prevents instant-breaking ultra-hard blocks (e.g. Obsidian 50.0, Ancient Debris 30.0) by mining soft Netherrack/Stone next to them,
	 * while allowing all standard stones, deepslate, and endgame ores/blocks (up to hardness 20.0, including Tungsten Ore 12.0 & Tungsten Block 15.0)
	 * to break seamlessly together, AND allowing 3x3 Obsidian mining when Obsidian itself is mined.
	 */
	public static boolean isNeighborHardnessCompatible(float centerHardness, float neighborHardness) {
		if (centerHardness < 0.0F || neighborHardness < 0.0F) {
			return false;
		}
		return neighborHardness <= 20.0F || neighborHardness <= (centerHardness * 2.0F);
	}

	public static void onBlockBroken(ServerLevel level, ServerPlayer player, BlockPos centerPos, BlockState centerState) {
		if (level == null || player == null || centerPos == null || centerState == null) {
			return;
		}
		UUID uuid = player.getUUID();
		if (ACTIVE_3X3_BREAKERS.contains(uuid) || player.isSpectator()) {
			return;
		}

		ModContext ctx = ModContext.get();
		if (ctx != null && !ctx.config().tungstenPickaxe3x3Enabled) {
			return;
		}
		if ((ctx == null || ctx.config().tungstenPickaxeSneakPrecision1x1) && player.isShiftKeyDown()) {
			return;
		}

		ItemStack held = player.getMainHandItem();
		if (!held.is(ModItems.TUNGSTEN_PICKAXE)) {
			return;
		}

		float centerHardness = centerState.getDestroySpeed(level, centerPos);
		if (centerHardness < 0.0F || !centerState.is(BlockTags.MINEABLE_WITH_PICKAXE)) {
			return;
		}

		Direction face = resolveMiningFace(player, centerPos);
		List<BlockPos> neighbors = compute3x3Neighbors(centerPos, face);

		ACTIVE_3X3_BREAKERS.add(uuid);
		try {
			for (BlockPos targetPos : neighbors) {
				ItemStack currentTool = player.getMainHandItem();
				if (!currentTool.is(ModItems.TUNGSTEN_PICKAXE)) {
					break; // Stop immediately if the pickaxe ran out of durability
				}
				if (!level.isLoaded(targetPos)) {
					continue;
				}
				BlockState targetState = level.getBlockState(targetPos);
				if (targetState.isAir() || !targetState.is(BlockTags.MINEABLE_WITH_PICKAXE)) {
					continue;
				}
				// Never destroy containers, spawners, beacons, furnaces, shulkers, signs, etc. in AoE
				if (level.getBlockEntity(targetPos) != null) {
					continue;
				}
				float targetHardness = targetState.getDestroySpeed(level, targetPos);
				if (targetHardness < 0.0F) {
					continue;
				}
				if (!player.isCreative()) {
					if (!currentTool.isCorrectToolForDrops(targetState)) {
						continue;
					}
					if (!isNeighborHardnessCompatible(centerHardness, targetHardness)) {
						continue;
					}
				}
				// Enforce Faction Claims, SafeZone, and WarZone protections on every neighbor block silently
				if (ctx != null && !ctx.claims().canPlayerModifyOrInteractBlock(player, level, targetPos, false)) {
					continue;
				}
				player.gameMode.destroyBlock(targetPos);
			}
		} finally {
			ACTIVE_3X3_BREAKERS.remove(uuid);
		}
	}
}
