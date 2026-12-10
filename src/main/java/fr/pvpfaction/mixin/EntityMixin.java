package fr.pvpfaction.mixin;

import fr.pvpfaction.manager.WildernessTrackingManager;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Set;

@Mixin(Entity.class)
public abstract class EntityMixin {
	@Shadow
	public abstract Set<String> entityTags();

	@Inject(method = "canRide", at = @At("HEAD"), cancellable = true)
	private void pvpfaction$preventSmugglerBoatOrMinecart(Entity vehicle, CallbackInfoReturnable<Boolean> cir) {
		if (this.entityTags().contains(WildernessTrackingManager.SMUGGLER_ENTITY_TAG)) {
			cir.setReturnValue(false);
		}
	}
}
