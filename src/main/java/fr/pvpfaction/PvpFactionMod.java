package fr.pvpfaction;

import fr.pvpfaction.command.ModCommands;
import fr.pvpfaction.i18n.I18n;
import fr.pvpfaction.logic.ChatFormatHelper;
import fr.pvpfaction.logic.Combat18Helper;
import fr.pvpfaction.logic.TrackingItems;
import fr.pvpfaction.logic.TungstenPickaxe3x3Helper;
import fr.pvpfaction.logic.Weapon18ComponentModifier;
import fr.pvpfaction.manager.DuelManager;
import fr.pvpfaction.model.Rank;
import fr.pvpfaction.network.PvpNetworking;
import fr.pvpfaction.registry.ModBlocks;
import fr.pvpfaction.registry.ModEffects;
import fr.pvpfaction.registry.ModEntities;
import fr.pvpfaction.registry.ModItems;
import fr.pvpfaction.registry.ModWorldgen;
import fr.pvpfaction.updater.ModUpdaterCore;
import fr.pvpfaction.util.ModUtil;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.FlintAndSteelItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class PvpFactionMod implements ModInitializer {
	public static final String MOD_ID = "pvpfaction";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
	// Dedicated server grace window (100 ticks = 5s) for incoming clients to report their mod version
	private static final Map<UUID, Integer> PENDING_VERSION_HANDSHAKES = new ConcurrentHashMap<>();

	@Override
	public void onInitialize() {
		ModBlocks.register();
		ModItems.register();
		ModWorldgen.register();
		ModEffects.register();
		ModEntities.register();
		Weapon18ComponentModifier.register();
		PvpNetworking.registerPayloads();

		// Global chat formatting: [Faction] [Grade] [Pseudo] : [Message] (localized per viewer FR/EN!)
		ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((message, sender, params) -> {
			ModContext ctx = ModContext.get();
			MinecraftServer server = sender.level().getServer();
			if (ctx == null || server == null) {
				return true;
			}
			var profile = ctx.players().getOrCreate(sender);
			var faction = ctx.factions().getPlayerFaction(sender.getUUID());
			String senderName = sender.getScoreboardName();
			String rawContent = message.signedContent();
			I18n.broadcast(server, lang -> ChatFormatHelper.formatGlobalChatString(faction, profile.getRank(), senderName, rawContent, lang));
			return false;
		});

		// Inventory 6 quick-access buttons packet handler
		ServerPlayNetworking.registerGlobalReceiver(PvpNetworking.OpenMenuRequestPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			ModContext ctx = ModContext.get();
			if (ctx == null || player == null) {
				return;
			}
			if (ctx.duels().isInDuel(player.getUUID())) {
				I18n.sendActionBar(player,
					"§c✖ Menus désactivés pendant un duel !",
					"§c✖ Menus are disabled during a duel!");
				return;
			}
			int ord = payload.menuOrdinal();
			PvpNetworking.GuiType[] values = PvpNetworking.GuiType.values();
			if (ord >= 0 && ord < values.length) {
				switch (values[ord]) {
					case MY_FACTION_MENU -> ctx.guis().openMyFactionMenuGui(player);
					case FACTIONS_LIST -> ctx.guis().openFactionsListGui(player, 0);
					case SELL_SHOP -> {
						if (ctx.combat().isInCombat(player.getUUID())) {
							ctx.combat().playBlockedAlertAndNotify(player, I18n.pick(player,
								"§c✖ Boutique de vente (/sell) bloquée en combat !",
								"§c✖ Sell shop (/sell) is blocked in combat!"));
						} else {
							ctx.economy().openSellGui(player);
						}
					}
					case RANKS_SHOP -> ctx.guis().openRanksGui(player);
					case WEALTH_LEADERBOARD -> ctx.guis().openWealthLeaderboardGui(player, 0);
					case GLORY_LEADERBOARD -> ctx.guis().openGloryLeaderboardGui(player, 0);
				}
			}
		});

		// Faction Rename / Create client text-prompt submission handler
		ServerPlayNetworking.registerGlobalReceiver(PvpNetworking.SubmitTextPromptPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			ModContext ctx = ModContext.get();
			if (ctx == null || player == null) {
				return;
			}
			MinecraftServer server = player.level().getServer();
			if (server == null) {
				return;
			}
			String text = payload.submittedText() != null ? payload.submittedText().trim() : "";
			if (!text.isEmpty()) {
				if (payload.promptType() == PvpNetworking.PROMPT_RENAME_FACTION) {
					ctx.factions().renameFaction(player, text, server);
				} else if (payload.promptType() == PvpNetworking.PROMPT_CREATE_FACTION) {
					ctx.factions().createFaction(player, text, server);
				}
			}
			ctx.guis().openMyFactionMenuGui(player);
		});

		// Faction Bank Tab 1 / Tab 2 switcher packet handler (108-slot upgrade)
		ServerPlayNetworking.registerGlobalReceiver(PvpNetworking.SwitchBankTabPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			ModContext ctx = ModContext.get();
			if (ctx == null || player == null) {
				return;
			}
			ctx.factions().openFactionBank(player, payload.tabIndex());
		});

		// Client/Server mod version verification handshake on join
		ServerPlayNetworking.registerGlobalReceiver(PvpNetworking.ModVersionHandshakePayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			if (player == null) {
				return;
			}
			PENDING_VERSION_HANDSHAKES.remove(player.getUUID());
			String serverVersion = ModUpdaterCore.resolveCurrentModVersion();
			String clientVersion = ModUpdaterCore.normalizeVersionString(payload.clientVersion());
			if (!ModUpdaterCore.areVersionsEqual(serverVersion, clientVersion)) {
				LOGGER.warn("Déconnexion de {} : version client v{} != version serveur v{}",
					player.getScoreboardName(), clientVersion, serverVersion);
				player.connection.disconnect(buildOutdatedVersionDisconnectMessage(player, serverVersion));
			}
		});

		// Commands registration
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> ModCommands.registerAll(dispatcher));

		// Server lifecycle
		ServerLifecycleEvents.SERVER_STARTED.register(ModContext::init);
		ServerLifecycleEvents.SERVER_STOPPING.register(ModContext::shutdown);

		// Village Smuggler natural spawning on chunk load (>= 12 living villagers within 64m, max 1 per village)
		ServerChunkEvents.CHUNK_LOAD.register((level, chunk, generated) -> {
			ModContext ctx = ModContext.get();
			if (ctx != null && level == level.getServer().overworld()) {
				ctx.tracking().onChunkLoaded(level, chunk);
			}
		});

		// Main tick loop
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			ModContext ctx = ModContext.get();
			if (ctx != null) {
				ctx.combat().tick(server);
				ctx.teleports().tick(server);
				ctx.claims().tickZoneNotifications(server);
				ctx.players().tickOnlinePowerRegeneration(server);
				ctx.scoreboard().tick(server);
				ctx.tracking().tick(server);
			}
			if (!PENDING_VERSION_HANDSHAKES.isEmpty()) {
				String serverVersion = ModUpdaterCore.resolveCurrentModVersion();
				var it = PENDING_VERSION_HANDSHAKES.entrySet().iterator();
				while (it.hasNext()) {
					var entry = it.next();
					int rem = entry.getValue() - 1;
					if (rem <= 0) {
						it.remove();
						ServerPlayer target = server.getPlayerList().getPlayer(entry.getKey());
						if (target != null) {
							LOGGER.warn("Déconnexion de {} : aucun paquet de version reçu (serveur v{})",
								target.getScoreboardName(), serverVersion);
							target.connection.disconnect(buildOutdatedVersionDisconnectMessage(target, serverVersion));
						}
					} else {
						entry.setValue(rem);
					}
				}
			}
		});

		// Player Join & Disconnect (Anti-Combat-Log, Anti-Duel-Kit-Leak & Mod Version Check)
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			ModContext ctx = ModContext.get();
			if (ctx == null) return;
			ServerPlayer player = handler.player;
			if (server.isDedicatedServer()) {
				PENDING_VERSION_HANDSHAKES.put(player.getUUID(), 100);
			}
			ctx.players().getOrCreate(player);
			scrubAnyResidualDuelKitItems(player);
			ctx.combat().syncClientState(player);
			ctx.scoreboard().forceSyncPlayer(player, server);
		});

		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			ServerPlayer player = handler.player;
			PENDING_VERSION_HANDSHAKES.remove(player.getUUID());
			ModContext ctx = ModContext.get();
			if (ctx == null) return;
			Combat18Helper.clearPlayer(player.getUUID());
			TungstenPickaxe3x3Helper.clearPlayer(player.getUUID());
			ctx.scoreboard().clearPlayer(player.getUUID());
			ctx.combat().handleDisconnect(player, server);
		});

		// Respawn at global /setspawn (if player has no valid bed/anchor or global spawn is configured)
		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
			ModContext ctx = ModContext.get();
			if (ctx != null && !alive) {
				if (newPlayer.getRespawnConfig() == null) {
					ctx.teleports().teleportToSpawnImmediate(newPlayer, newPlayer.level().getServer());
				}
				ctx.combat().syncClientState(newPlayer);
				ctx.scoreboard().forceSyncPlayer(newPlayer, newPlayer.level().getServer());
			}
		});

		// === DAMAGE & PVP AUTHORIZATION (SafeZone, Duels isolation, Friendly Fire) ===
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			ModContext ctx = ModContext.get();
			if (ctx == null) {
				return true;
			}
			if (entity instanceof ServerPlayer victim) {
				ServerPlayer attacker = resolvePlayerAttacker(source);

				// 1. PvP Damage Check
				if (attacker != null && !attacker.getUUID().equals(victim.getUUID())) {
					return ctx.combat().canPlayersPvp(attacker, victim, true);
				}

				// 2. Duel Isolation against external mobs/environment if needed
				if (ctx.duels().isInDuel(victim.getUUID()) && attacker == null && source.getEntity() != null) {
					return false;
				}

				// 3. SafeZone protection: fall damage & monster damage disabled in SafeZone!
				if (!ctx.duels().isInDuel(victim.getUUID()) && ctx.claims().isInSafeZone(victim)) {
					if (source.is(DamageTypeTags.IS_FALL) || source.getEntity() instanceof Enemy) {
						return false;
					}
				}
			}
			return true;
		});

		// === AFTER DAMAGE: Cancel Warmup + Trigger Combat Tag ===
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, baseDamageTaken, damageTaken, blocked) -> {
			ModContext ctx = ModContext.get();
			if (ctx == null || !(entity instanceof ServerPlayer victim)) {
				return;
			}
			if (damageTaken > 0.001F) {
				ctx.teleports().cancelWarmup(victim, I18n.pick(victim,
					"§c✖ Téléportation annulée : vous avez subi des dégâts !",
					"§c✖ Teleport cancelled: you took damage!"));
			}
			ServerPlayer attacker = resolvePlayerAttacker(source);
			if (attacker != null && !attacker.getUUID().equals(victim.getUUID()) && damageTaken > 0.001F) {
				ctx.combat().tagPlayers(attacker, victim);
			}
		});

		// === DUEL LETHAL INTERCEPT (Zero drops, instant kit wipe, 2x bet payout) ===
		ServerLivingEntityEvents.ALLOW_DEATH.register((entity, damageSource, damageAmount) -> {
			ModContext ctx = ModContext.get();
			if (ctx != null && entity instanceof ServerPlayer player) {
				if (ctx.duels().handlePotentialLethalDamage(player, player.level().getServer())) {
					return false; // Prevent vanilla death & item drops
				}
			}
			return true;
		});

		// === OPEN PVP DEATH, PVE DEATH & BOSS GLORY ===
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, damageSource) -> {
			ModContext ctx = ModContext.get();
			if (ctx == null) {
				return;
			}
			MinecraftServer server = entity.level().getServer();
			if (server == null) {
				return;
			}

			if (entity instanceof ServerPlayer victim) {
				// Safety: if somehow in duel, clean up without Glory/Bounty impact
				if (ctx.duels().isInDuel(victim.getUUID())) {
					ctx.duels().handlePotentialLethalDamage(victim, server);
					return;
				}

				// Record death location for /back (Philosophe: valid up to 10 minutes after death)
				ctx.teleports().recordDeathLocation(victim);
				var victimBackProf = ctx.players().getOrCreate(victim);
				if (victimBackProf.getRank().isAtLeast(Rank.PHILOSOPHE)) {
					int maxMin = Math.max(1, ctx.config().backMaxSecondsAfterDeath / 60);
					I18n.sendChat(victim,
						"§6✦ §eAvantage Philosophe : §fTapez §6/back §fpour retourner sur votre lieu de mort §7(max " + maxMin + " min)§f.",
						"§6✦ §ePhilosopher Perk: §fType §6/back §fto return to your death location §7(max " + maxMin + " min)§f.");
				}

				ServerPlayer killer = resolvePlayerAttacker(damageSource);
				if (killer == null && victim.getKillCredit() instanceof ServerPlayer creditPlayer) {
					killer = creditPlayer;
				}
				// Fallback to Combat Tag last attacker if knocked into void/lava during PvP!
				if (killer == null) {
					var tag = ctx.combat().getTag(victim.getUUID());
					if (tag != null && tag.lastAttackerUuid() != null) {
						killer = server.getPlayerList().getPlayer(tag.lastAttackerUuid());
					}
				}

				ctx.combat().clearOnDeath(victim.getUUID(), victim);

				if (killer != null && !killer.getUUID().equals(victim.getUUID())) {
					var killerProf = ctx.players().getOrCreate(killer);
					var victimProf = ctx.players().getOrCreate(victim);
					ctx.glory().processOpenPvpKill(killerProf, killer, victimProf, victim, server);
					ctx.bounties().tryClaimBounty(killerProf, killer, victimProf, server);
				} else {
					ctx.glory().processEnvironmentalOrMobDeath(victim);
				}
			} else {
				// Non-player entity died: check Ender Dragon (+150) & Wither (+75)
				ServerPlayer killer = resolvePlayerAttacker(damageSource);
				if (killer == null && entity.getKillCredit() instanceof ServerPlayer creditPlayer) {
					killer = creditPlayer;
				}
				if (killer != null) {
					ctx.glory().processBossKillIfApplicable(entity, killer, server);
				}
			}
		});

		// === TERRITORY BLOCK & INTERACTION PROTECTIONS + TUNGSTEN PICKAXE 3x3 ===
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> {
			ModContext ctx = ModContext.get();
			if (ctx != null && player instanceof ServerPlayer sp && level instanceof ServerLevel sl) {
				return ctx.claims().canPlayerModifyOrInteractBlock(sp, sl, pos, true);
			}
			return true;
		});

		PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
			if (player instanceof ServerPlayer sp && level instanceof ServerLevel sl) {
				TungstenPickaxe3x3Helper.onBlockBroken(sl, sp, pos, state);
			}
		});

		AttackBlockCallback.EVENT.register((player, level, hand, pos, direction) -> {
			ModContext ctx = ModContext.get();
			if (ctx != null && player instanceof ServerPlayer sp && level instanceof ServerLevel sl) {
				if (!ctx.claims().canPlayerModifyOrInteractBlock(sp, sl, pos, false)) {
					return InteractionResult.FAIL;
				}
				TungstenPickaxe3x3Helper.recordHitFace(sp.getUUID(), pos, direction);
			}
			return InteractionResult.PASS;
		});

		// === SMUGGLER NPC INTERACTION (Contrebandier) ===
		UseEntityCallback.EVENT.register((player, level, hand, entity, hitResult) -> {
			ModContext ctx = ModContext.get();
			if (ctx != null && ctx.tracking().isSmuggler(entity)) {
				if (player instanceof ServerPlayer sp && hand == net.minecraft.world.InteractionHand.MAIN_HAND) {
					ctx.tracking().openSmugglerBarterGui(sp);
				}
				return InteractionResult.SUCCESS;
			}
			return InteractionResult.PASS;
		});

		UseBlockCallback.EVENT.register((player, level, hand, hitResult) -> {
			ModContext ctx = ModContext.get();
			if (ctx == null || !(player instanceof ServerPlayer sp) || !(level instanceof ServerLevel sl)) {
				return InteractionResult.PASS;
			}
			ItemStack held = sp.getItemInHand(hand);
			// Raider Compass scan even when right-clicking while looking at a block (and prevent vanilla Lodestone overwrite!)
			if (TrackingItems.isRaiderCompass(held)) {
				ctx.tracking().handleRaiderCompassUse(sp, hand);
				return InteractionResult.SUCCESS;
			}
			// Block Enchanted Golden Apple even when right-clicking a block!
			if (held.is(Items.ENCHANTED_GOLDEN_APPLE) && !ctx.combat().checkCanUseEnchantedGoldenApple(sp, true)) {
				return InteractionResult.FAIL;
			}

			BlockPos targetPos = hitResult.getBlockPos();
			// Check interaction on clicked block (chests, doors, buttons, trapdoors, levers, etc.)
			if (!ctx.claims().canPlayerModifyOrInteractBlock(sp, sl, targetPos, true)) {
				return InteractionResult.FAIL;
			}
			// Check block placement on adjacent face
			if (held.getItem() instanceof BlockItem || held.getItem() instanceof BucketItem || held.getItem() instanceof FlintAndSteelItem) {
				BlockPos placePos = targetPos.relative(hitResult.getDirection());
				if (!ctx.claims().canPlayerModifyOrInteractBlock(sp, sl, placePos, true)) {
					return InteractionResult.FAIL;
				}
			}
			return InteractionResult.PASS;
		});

		UseItemCallback.EVENT.register((player, level, hand) -> {
			ItemStack held = player.getItemInHand(hand);
			if (player instanceof ServerPlayer sp) {
				ModContext ctx = ModContext.get();
				if (ctx != null) {
					// 0. Raider Compass scan (250m Nature container radar)
					if (TrackingItems.isRaiderCompass(held)) {
						ctx.tracking().handleRaiderCompassUse(sp, hand);
						return InteractionResult.SUCCESS;
					}
					// 1. Strict Enchanted Golden Apple check
					if (held.is(Items.ENCHANTED_GOLDEN_APPLE) && !ctx.combat().checkCanUseEnchantedGoldenApple(sp, true)) {
						sp.stopUsingItem();
						return InteractionResult.FAIL;
					}
					// 2. Bucket protection in claims
					if (held.getItem() instanceof BucketItem && level instanceof ServerLevel sl) {
						if (!ctx.claims().canPlayerModifyOrInteractBlock(sp, sl, sp.blockPosition(), true)) {
							return InteractionResult.FAIL;
						}
					}
					// 3. 1.8 Sword Block-Hit transition grace window (150ms during left+right click combos)
					if (Combat18Helper.canStartSwordBlocking(sp, hand)) {
						Combat18Helper.activateSwordBlockHit(sp, 150L);
					}
				}
			}
			return InteractionResult.PASS;
		});

		LOGGER.info("Mod PvP 1.8 / Faction / Économie (Minecraft 26.3) chargé avec succès !");
	}

	private static ServerPlayer resolvePlayerAttacker(DamageSource source) {
		if (source == null) {
			return null;
		}
		Entity responsible = source.getEntity();
		if (responsible instanceof ServerPlayer sp) {
			return sp;
		}
		Entity direct = source.getDirectEntity();
		if (direct instanceof ServerPlayer sp) {
			return sp;
		}
		return null;
	}

	private static Component buildOutdatedVersionDisconnectMessage(ServerPlayer player, String serverVersion) {
		boolean en = false;
		try {
			en = (ModContext.get() != null) && I18n.isEn(player);
		} catch (Exception ignored) {
		}
		if (en) {
			return Component.literal(
				"§cYour mod is not up to date (Required version: v" + serverVersion + ").\n"
					+ "§eRestart Minecraft to apply the automatic update."
			);
		}
		return Component.literal(
			"§cVotre mod n'est pas à jour (Version requise : v" + serverVersion + ").\n"
				+ "§eRelancez Minecraft pour appliquer la mise à jour automatique."
		);
	}

	private static void scrubAnyResidualDuelKitItems(ServerPlayer player) {
		var inv = player.getInventory().getNonEquipmentItems();
		for (int i = 0; i < inv.size(); i++) {
			if (DuelManager.isDuelKitStack(inv.get(i))) {
				inv.set(i, ItemStack.EMPTY);
			}
		}
		for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.OFFHAND}) {
			if (DuelManager.isDuelKitStack(player.getItemBySlot(slot))) {
				player.setItemSlot(slot, ItemStack.EMPTY);
			}
		}
	}
}
