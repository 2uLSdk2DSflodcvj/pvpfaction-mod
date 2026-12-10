package fr.pvpfaction.mixin;

import fr.pvpfaction.ModContext;
import fr.pvpfaction.logic.Combat18Helper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
public abstract class PlayerMixin {
	@Unique
	private static final ThreadLocal<Boolean> WAS_SPRINTING_ON_ATTACK = ThreadLocal.withInitial(() -> Boolean.FALSE);

	@Inject(method = "getAttackStrengthScale", at = @At("HEAD"), cancellable = true)
	private void pvpfaction$noAttackCooldownScale(float adjustTicks, CallbackInfoReturnable<Float> cir) {
		ModContext ctx = ModContext.get();
		if (ctx == null || ctx.config().disableAttackCooldown) {
			cir.setReturnValue(1.0F);
		}
	}

	@Inject(method = "getCurrentItemAttackStrengthDelay", at = @At("HEAD"), cancellable = true)
	private void pvpfaction$zeroAttackDelay(CallbackInfoReturnable<Float> cir) {
		ModContext ctx = ModContext.get();
		if (ctx == null || ctx.config().disableAttackCooldown) {
			cir.setReturnValue(0.0F);
		}
	}

	@Inject(method = "cannotAttackWithItem", at = @At("HEAD"), cancellable = true)
	private void pvpfaction$allowImmediateAttack(ItemStack stack, int ticks, CallbackInfoReturnable<Boolean> cir) {
		ModContext ctx = ModContext.get();
		if (ctx == null || ctx.config().disableAttackCooldown) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "isSweepAttack", at = @At("HEAD"), cancellable = true)
	private void pvpfaction$disableSweepAttack(boolean fullStrength, boolean critical, boolean sprintHit, CallbackInfoReturnable<Boolean> cir) {
		ModContext ctx = ModContext.get();
		if (ctx == null || ctx.config().disableSweepAttack) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "causeExtraKnockback", at = @At("HEAD"), cancellable = true)
	private void pvpfaction$cancelPlayerVanillaExtraKnockback(
		Entity target,
		float extraStrength,
		Vec3 preAttackVelocity,
		DamageSource source,
		float attackStrength,
		boolean flag,
		CallbackInfo ci
	) {
		ModContext ctx = ModContext.get();
		if ((ctx == null || ctx.config().enable18Knockback) && target instanceof LivingEntity) {
			ci.cancel();
		}
	}

	@Inject(method = "attack", at = @At("HEAD"))
	private void pvpfaction$captureSprintStateBeforeAttack(Entity target, CallbackInfo ci) {
		Player self = (Player) (Object) this;
		boolean sprinting = self.isSprinting();
		WAS_SPRINTING_ON_ATTACK.set(sprinting);
		Combat18Helper.setCapturedSprintAttack(self.getUUID(), sprinting);
	}

	@Inject(method = "attack", at = @At("RETURN"))
	private void pvpfaction$apply18WTapSprintReset(Entity target, CallbackInfo ci) {
		Player self = (Player) (Object) this;
		boolean wasSprinting = WAS_SPRINTING_ON_ATTACK.get();
		WAS_SPRINTING_ON_ATTACK.remove();
		Combat18Helper.clearCapturedSprintAttack(self.getUUID());
		ModContext ctx = ModContext.get();
		if ((ctx == null || ctx.config().enable18Knockback) && wasSprinting && target.isAttackable()) {
			self.setDeltaMovement(self.getDeltaMovement().multiply(0.6D, 1.0D, 0.6D));
			self.setSprinting(false);
		}
	}

	@ModifyVariable(method = "hurtServer", at = @At("HEAD"), argsOnly = true)
	private float pvpfaction$recalibrate18SharpnessAndBlockHit(float amount, ServerLevel level, DamageSource source) {
		ModContext ctx = ModContext.get();
		if (ctx != null && !ctx.config().enable18DamageAndArmor) {
			return amount;
		}
		Player self = (Player) (Object) this;
		float adjusted = amount;

		// Base axe/sword damages are already natively set via DefaultItemComponentEvents.MODIFY;
		// here we apply the 1.8 Sharpness bonus difference (+1.25*lvl vs 0.5*lvl+0.5)
		if (source.getDirectEntity() instanceof Player attacker && amount > 0.5F) {
			ItemStack weapon = attacker.getMainHandItem();
			adjusted += Combat18Helper.getExtra18SharpnessDiff(attacker, weapon);
			adjusted = Math.max(1.0F, adjusted);
		}

		// 1.8 Sword Blocking: reduces incoming melee, projectile/arrow, and explosion damage by 50%
		if (self instanceof ServerPlayer
			&& (ctx == null || ctx.config().enable18SwordBlocking)
			&& Combat18Helper.isActivelySwordBlocking(self)
			&& Combat18Helper.shouldSwordBlockReduceDamage(source)) {
			adjusted *= 0.5F;
		}
		return adjusted;
	}

	@Inject(method = "canDropItems", at = @At("HEAD"), cancellable = true)
	private void pvpfaction$preventDroppingItemsInDuel(CallbackInfoReturnable<Boolean> cir) {
		Player self = (Player) (Object) this;
		ModContext ctx = ModContext.get();
		if (ctx != null && ctx.duels().isInDuel(self.getUUID())) {
			cir.setReturnValue(false);
		}
	}
}
