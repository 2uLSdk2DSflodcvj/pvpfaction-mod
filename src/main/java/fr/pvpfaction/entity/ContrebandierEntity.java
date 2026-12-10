package fr.pvpfaction.entity;

import fr.pvpfaction.ModContext;
import fr.pvpfaction.manager.WildernessTrackingManager;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.Level;

public class ContrebandierEntity extends WanderingTrader {
	public ContrebandierEntity(EntityType<? extends WanderingTrader> entityType, Level level) {
		super(entityType, level);
		if (!level.isClientSide()) {
			initSmugglerProperties();
		}
	}

	public final void initSmugglerProperties() {
		if (this.level().isClientSide()) {
			return; // Never mutate server tags or touch AbstractVillager.offers on the client!
		}
		this.addTag(WildernessTrackingManager.SMUGGLER_ENTITY_TAG);
		if (this.getCustomName() == null) {
			this.setCustomName(Component.translatable("pvpfaction.entity.smuggler_name"));
		}
		this.setCustomNameVisible(true);
		this.setPersistenceRequired();
		this.setDespawnDelay(-1);
		this.offers = new MerchantOffers();
	}

	@Override
	protected void updateTrades(ServerLevel level) {
		// Contrebandier uses our custom relic barter GUI; never populate vanilla WanderingTrader trades
		this.offers = new MerchantOffers();
	}

	@Override
	public InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (!this.level().isClientSide() && player instanceof ServerPlayer sp && hand == InteractionHand.MAIN_HAND) {
			ModContext ctx = ModContext.get();
			if (ctx != null) {
				ctx.tracking().openSmugglerBarterGui(sp);
			}
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	public void tick() {
		if (!this.level().isClientSide()) {
			if (!this.entityTags().contains(WildernessTrackingManager.SMUGGLER_ENTITY_TAG)) {
				initSmugglerProperties();
			}
			this.setDespawnDelay(-1);
		}
		super.tick();
	}

	@Override
	protected boolean canRide(Entity vehicle) {
		return false;
	}

	@Override
	public boolean canBeLeashed() {
		return false;
	}

	@Override
	public boolean removeWhenFarAway(double distanceToClosestPlayer) {
		return false;
	}
}
