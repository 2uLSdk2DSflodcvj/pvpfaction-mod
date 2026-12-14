package fr.pvpfaction.network;

import fr.pvpfaction.PvpFactionMod;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class PvpNetworking {
	public static final int PROMPT_RENAME_FACTION = 0;
	public static final int PROMPT_CREATE_FACTION = 1;

	private PvpNetworking() {
	}

	/**
	 * Ordered to match the 6 quick-access InventoryScreen buttons (top to bottom):
	 * 1. Ma Faction (/f menu)
	 * 2. Liste des Factions
	 * 3. Vente d'Objets (/sell)
	 * 4. Boutique des Grades (/ranks)
	 * 5. Classement Richesse
	 * 6. Classement Gloire & Primes
	 */
	public enum GuiType {
		MY_FACTION_MENU,
		FACTIONS_LIST,
		SELL_SHOP,
		RANKS_SHOP,
		WEALTH_LEADERBOARD,
		GLORY_LEADERBOARD
	}

	public record OpenMenuRequestPayload(int menuOrdinal) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<OpenMenuRequestPayload> TYPE =
			new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(PvpFactionMod.MOD_ID, "open_menu_request"));

		public static final StreamCodec<RegistryFriendlyByteBuf, OpenMenuRequestPayload> CODEC =
			StreamCodec.composite(
				ByteBufCodecs.VAR_INT,
				OpenMenuRequestPayload::menuOrdinal,
				OpenMenuRequestPayload::new
			);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	public record OpenTextPromptPayload(int promptType, String initialValue) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<OpenTextPromptPayload> TYPE =
			new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(PvpFactionMod.MOD_ID, "open_text_prompt"));

		public static final StreamCodec<RegistryFriendlyByteBuf, OpenTextPromptPayload> CODEC =
			StreamCodec.composite(
				ByteBufCodecs.VAR_INT,
				OpenTextPromptPayload::promptType,
				ByteBufCodecs.STRING_UTF8,
				OpenTextPromptPayload::initialValue,
				OpenTextPromptPayload::new
			);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	public record SubmitTextPromptPayload(int promptType, String submittedText) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<SubmitTextPromptPayload> TYPE =
			new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(PvpFactionMod.MOD_ID, "submit_text_prompt"));

		public static final StreamCodec<RegistryFriendlyByteBuf, SubmitTextPromptPayload> CODEC =
			StreamCodec.composite(
				ByteBufCodecs.VAR_INT,
				SubmitTextPromptPayload::promptType,
				ByteBufCodecs.STRING_UTF8,
				SubmitTextPromptPayload::submittedText,
				SubmitTextPromptPayload::new
			);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	public record SwitchBankTabPayload(int tabIndex) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<SwitchBankTabPayload> TYPE =
			new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(PvpFactionMod.MOD_ID, "switch_bank_tab"));

		public static final StreamCodec<RegistryFriendlyByteBuf, SwitchBankTabPayload> CODEC =
			StreamCodec.composite(
				ByteBufCodecs.VAR_INT,
				SwitchBankTabPayload::tabIndex,
				SwitchBankTabPayload::new
			);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	public record ModVersionHandshakePayload(String clientVersion) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<ModVersionHandshakePayload> TYPE =
			new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(PvpFactionMod.MOD_ID, "version_handshake"));

		public static final StreamCodec<RegistryFriendlyByteBuf, ModVersionHandshakePayload> CODEC =
			StreamCodec.composite(
				ByteBufCodecs.STRING_UTF8,
				ModVersionHandshakePayload::clientVersion,
				ModVersionHandshakePayload::new
			);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	public record CombatStateSyncPayload(int combatSecondsRemaining, int egaCooldownSecondsRemaining) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<CombatStateSyncPayload> TYPE =
			new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(PvpFactionMod.MOD_ID, "combat_state_sync"));

		public static final StreamCodec<RegistryFriendlyByteBuf, CombatStateSyncPayload> CODEC =
			StreamCodec.composite(
				ByteBufCodecs.VAR_INT,
				CombatStateSyncPayload::combatSecondsRemaining,
				ByteBufCodecs.VAR_INT,
				CombatStateSyncPayload::egaCooldownSecondsRemaining,
				CombatStateSyncPayload::new
			);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	public record ScoreboardSyncPayload(boolean visible, String title, List<String> lines) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<ScoreboardSyncPayload> TYPE =
			new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(PvpFactionMod.MOD_ID, "scoreboard_sync"));

		public static final StreamCodec<RegistryFriendlyByteBuf, ScoreboardSyncPayload> CODEC =
			StreamCodec.composite(
				ByteBufCodecs.BOOL,
				ScoreboardSyncPayload::visible,
				ByteBufCodecs.STRING_UTF8,
				ScoreboardSyncPayload::title,
				ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.collection(ArrayList::new)),
				ScoreboardSyncPayload::lines,
				ScoreboardSyncPayload::new
			);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	public record SellPricesSyncPayload(double bonusMultiplier, Map<String, Double> basePrices) implements CustomPacketPayload {
		public static final CustomPacketPayload.Type<SellPricesSyncPayload> TYPE =
			new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(PvpFactionMod.MOD_ID, "sell_prices_sync"));

		public static final StreamCodec<RegistryFriendlyByteBuf, SellPricesSyncPayload> CODEC =
			StreamCodec.composite(
				ByteBufCodecs.DOUBLE,
				SellPricesSyncPayload::bonusMultiplier,
				ByteBufCodecs.map(HashMap::new, ByteBufCodecs.STRING_UTF8, ByteBufCodecs.DOUBLE),
				SellPricesSyncPayload::basePrices,
				SellPricesSyncPayload::new
			);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	private static boolean registered = false;

	public static synchronized void registerPayloads() {
		if (registered) {
			return;
		}
		registered = true;
		PayloadTypeRegistry.serverboundPlay().register(OpenMenuRequestPayload.TYPE, OpenMenuRequestPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(SubmitTextPromptPayload.TYPE, SubmitTextPromptPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(SwitchBankTabPayload.TYPE, SwitchBankTabPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ModVersionHandshakePayload.TYPE, ModVersionHandshakePayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(OpenTextPromptPayload.TYPE, OpenTextPromptPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(CombatStateSyncPayload.TYPE, CombatStateSyncPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(ScoreboardSyncPayload.TYPE, ScoreboardSyncPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(SellPricesSyncPayload.TYPE, SellPricesSyncPayload.CODEC);
	}
}
