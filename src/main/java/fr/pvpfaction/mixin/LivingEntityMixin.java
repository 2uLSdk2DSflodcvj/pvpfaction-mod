package fr.pvpfaction.mixin;

import fr.pvpfaction.ModContext;
import fr.pvpfaction.logic.Combat18Helper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
	@Shadow
	protected ItemStack useItem;

	@Shadow
	public abstract ItemStack getItemInHand(InteractionHand hand);

	@Shadow
	public abstract void stopUsingItem();

	@Unique
	private long pvpfaction$lastKnockbackTick = -1L;

	/**
	 * Bloque la seconde passe de recul vanilla 1.9+ (causeExtraKnockback appelée par Player.attack après hurtServer),
	 * qui doublait le vecteur de knockback en sprint et propulsait aléatoirement les joueurs à 5-6 blocs !
	 */
	@Inject(method = "causeExtraKnockback", at = @At("HEAD"), cancellable = true)
	private void pvpfaction$preventVanillaDoubleExtraKnockback(
		Entity target,
		float extraStrength,
		Vec3 preAttackVelocity,
		DamageSource source,
		float attackStrength,
		boolean flag,
		CallbackInfo ci
	) {
		ModContext ctx = ModContext.get();
		if (ctx != null && !ctx.config().enable18Knockback) {
			return;
		}
		LivingEntity self = (LivingEntity) (Object) this;
		if (self instanceof Player && target instanceof LivingEntity) {
			ci.cancel();
		}
	}

	@Inject(
		method = "knockback(DDDLnet/minecraft/world/damagesource/DamageSource;FZ)V",
		at = @At("HEAD"),
		cancellable = true
	)
	private void pvpfaction$classic18Knockback(
		double strength,
		double dirX,
		double dirZ,
		DamageSource source,
		float extraFactor,
		boolean ignoreResistance,
		CallbackInfo ci
	) {
		ModContext ctx = ModContext.get();
		if (ctx != null && !ctx.config().enable18Knockback) {
			return;
		}
		LivingEntity self = (LivingEntity) (Object) this;
		boolean involvesPlayer = (self instanceof Player) || (source != null && source.getEntity() instanceof Player);
		if (!involvesPlayer) {
			return;
		}

		// Anti-multi-application guard: never stack knockback twice within the exact same server tick!
		long currentTick = self.level().getGameTime();
		if (this.pvpfaction$lastKnockbackTick == currentTick) {
			ci.cancel();
			return;
		}
		this.pvpfaction$lastKnockbackTick = currentTick;

		double resistScale = 1.0D;
		if (!ignoreResistance) {
			double kbRes = self.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
			resistScale = Math.max(0.0D, 1.0D - kbRes);
		}
		if (resistScale <= 0.0D || strength <= 0.0D) {
			ci.cancel();
			return;
		}

		boolean attackerSprinting = false;
		int kbEnchantLevel = 0;
		if (source != null && source.getEntity() instanceof Player attacker) {
			// Consume the sprint flag once so it applies on this exact hit and never twice
			attackerSprinting = Combat18Helper.consumeCapturedSprintAttack(attacker.getUUID()) || attacker.isSprinting();
			if (source.getDirectEntity() == attacker) {
				kbEnchantLevel = Combat18Helper.getKnockbackEnchantLevel(attacker);
			}
		}

		Vec3 newVel = Combat18Helper.compute18KnockbackVelocity(self, resistScale, dirX, dirZ, attackerSprinting, kbEnchantLevel);
		self.setDeltaMovement(newVel);
		self.needsSync = true;
		self.syncVelocity = true;
		ci.cancel();
	}

	@Inject(method = "startUsingItem", at = @At("HEAD"), cancellable = true)
	private void pvpfaction$blockEnchantedGoldenAppleStart(InteractionHand hand, CallbackInfo ci) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (!(self instanceof ServerPlayer serverPlayer)) {
			return;
		}
		ItemStack stack = getItemInHand(hand);
		if (stack.is(Items.ENCHANTED_GOLDEN_APPLE)) {
			ModContext ctx = ModContext.get();
			if (ctx != null && !ctx.combat().checkCanUseEnchantedGoldenApple(serverPlayer, true)) {
				ci.cancel();
			}
		}
	}

	@Inject(method = "updatingUsingItem", at = @At("HEAD"), cancellable = true)
	private void pvpfaction$cancelEnchantedGoldenAppleIfCombatStarts(CallbackInfo ci) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (!(self instanceof ServerPlayer serverPlayer)) {
			return;
		}
		if (!this.useItem.isEmpty() && this.useItem.is(Items.ENCHANTED_GOLDEN_APPLE)) {
			ModContext ctx = ModContext.get();
			if (ctx != null && !ctx.combat().checkCanUseEnchantedGoldenApple(serverPlayer, true)) {
				this.stopUsingItem();
				ci.cancel();
			}
		}
	}

	@Inject(method = "completeUsingItem", at = @At("HEAD"), cancellable = true)
	private void pvpfaction$onCompleteEnchantedGoldenApple(CallbackInfo ci) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (!(self instanceof ServerPlayer serverPlayer)) {
			return;
		}
		if (!this.useItem.isEmpty() && this.useItem.is(Items.ENCHANTED_GOLDEN_APPLE)) {
			ModContext ctx = ModContext.get();
			if (ctx != null) {
				if (!ctx.combat().checkCanUseEnchantedGoldenApple(serverPlayer, true)) {
					this.stopUsingItem();
					ci.cancel();
					return;
				}
				ctx.combat().onEnchantedGoldenAppleConsumed(serverPlayer, this.useItem.copy());
			}
		}
	}
}
