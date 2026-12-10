package fr.pvpfaction.mixin;

import fr.pvpfaction.ModContext;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.level.gamerules.GameRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FoodData.class)
public abstract class FoodDataMixin {
	@Shadow
	private int foodLevel;
	@Shadow
	private float saturationLevel;
	@Shadow
	private float exhaustionLevel;
	@Shadow
	private int tickTimer;

	@Shadow
	public abstract void addExhaustion(float exhaustion);

	@Inject(method = "tick", at = @At("HEAD"), cancellable = true)
	private void pvpfaction$classic18NaturalRegeneration(ServerPlayer player, CallbackInfo ci) {
		ModContext ctx = ModContext.get();
		if (ctx != null && !ctx.config().enable18NaturalRegen) {
			return;
		}
		ServerLevel level = (ServerLevel) player.level();
		Difficulty difficulty = level.getDifficulty();

		if (this.exhaustionLevel > 4.0F) {
			this.exhaustionLevel -= 4.0F;
			if (this.saturationLevel > 0.0F) {
				this.saturationLevel = Math.max(this.saturationLevel - 1.0F, 0.0F);
			} else if (difficulty != Difficulty.PEACEFUL) {
				this.foodLevel = Math.max(this.foodLevel - 1, 0);
			}
		}

		boolean naturalRegen = level.getGameRules().get(GameRules.NATURAL_HEALTH_REGENERATION);
		if (naturalRegen && this.foodLevel >= 18 && player.isHurt()) {
			// Minecraft 1.8.9: heals 1 HP every 80 ticks (4 seconds), no rapid saturation burst
			this.tickTimer++;
			if (this.tickTimer >= 80) {
				player.heal(1.0F);
				this.addExhaustion(3.0F);
				this.tickTimer = 0;
			}
		} else if (this.foodLevel <= 0) {
			this.tickTimer++;
			if (this.tickTimer >= 80) {
				if (player.getHealth() > 10.0F || difficulty == Difficulty.HARD || (player.getHealth() > 1.0F && difficulty == Difficulty.NORMAL)) {
					player.hurtServer(level, player.damageSources().starve(), 1.0F);
				}
				this.tickTimer = 0;
			}
		} else {
			this.tickTimer = 0;
		}

		ci.cancel();
	}
}
