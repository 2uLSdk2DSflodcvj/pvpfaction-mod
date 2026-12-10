package fr.pvpfaction.mixin;

import fr.pvpfaction.manager.WildernessTrackingManager;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WanderingTrader.class)
public abstract class WanderingTraderMixin {
	@Inject(method = "maybeDespawn", at = @At("HEAD"), cancellable = true)
	private void pvpfaction$preventSmugglerDespawn(CallbackInfo ci) {
		WanderingTrader self = (WanderingTrader) (Object) this;
		if (self.entityTags().contains(WildernessTrackingManager.SMUGGLER_ENTITY_TAG)) {
			ci.cancel();
		}
	}
}
