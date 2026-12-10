package fr.pvpfaction.mixin;

import fr.pvpfaction.ModContext;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FishingHook.class)
public abstract class FishingHookMixin {
	@Shadow
	public abstract Player getPlayerOwner();

	@Inject(method = "onHitEntity", at = @At("HEAD"), cancellable = true)
	private void pvpfaction$pvp18FishingRodImpact(EntityHitResult hitResult, CallbackInfo ci) {
		ModContext ctx = ModContext.get();
		if (ctx != null && !ctx.config().enableFishingRodPvp) {
			return;
		}
		FishingHook hook = (FishingHook) (Object) this;
		if (!(hook.level() instanceof ServerLevel serverLevel)) {
			return;
		}
		Player owner = getPlayerOwner();
		Entity hitEntity = hitResult.getEntity();
		if (!(owner instanceof ServerPlayer attacker) || !(hitEntity instanceof ServerPlayer victim)) {
			return;
		}
		if (attacker.getUUID().equals(victim.getUUID())) {
			ci.cancel();
			return;
		}

		// Verify PvP rules (SafeZone, Duel isolation, Faction/Ally Friendly Fire)
		if (!ctx.combat().canPlayersPvp(attacker, victim, true)) {
			hook.discard();
			ci.cancel();
			return;
		}

		// Save health & invulnerability so 0 real HP is lost and sword hits are NEVER blocked by i-frames!
		float prevHealth = victim.getHealth();
		float prevAbsorption = victim.getAbsorptionAmount();

		// Compute knockback direction from hook/thrower toward victim (1.8 rod combo knockback)
		double dx = hook.getX() - victim.getX();
		double dz = hook.getZ() - victim.getZ();
		if (dx * dx + dz * dz < 1.0E-4D) {
			dx = attacker.getX() - victim.getX();
			dz = attacker.getZ() - victim.getZ();
		}

		boolean hurtTriggered = victim.hurtServer(serverLevel, hook.damageSources().thrown(hook, attacker), 0.0001F);
		victim.setHealth(prevHealth);
		victim.setAbsorptionAmount(prevAbsorption);

		// Reset invulnerability ticks immediately so the next sword swing lands cleanly!
		victim.damageCooldownTime = 0;

		if (!hurtTriggered) {
			victim.indicateDamage(dx, dz);
		}
		double norm = Math.sqrt(dx * dx + dz * dz);
		if (norm > 1.0E-4D) {
			double nx = dx / norm;
			double nz = dz / norm;
			Vec3 cur = victim.getDeltaMovement();
			double vy = victim.onGround() ? Math.min(0.36D, (cur.y / 2.0D) + 0.35D) : cur.y;
			victim.setDeltaMovement((cur.x / 2.0D) - nx * 0.36D, vy, (cur.z / 2.0D) - nz * 0.36D);
			victim.syncVelocity = true;
		}

		// Trigger Combat Tag (unless in /duel, which CombatManager ignores automatically)
		ctx.combat().tagPlayers(attacker, victim);
		hook.discard();
		ci.cancel();
	}

	@Inject(method = "pullEntity", at = @At("HEAD"), cancellable = true)
	private void pvpfaction$disableVanillaRodPullOnPlayers(Entity entity, CallbackInfo ci) {
		ModContext ctx = ModContext.get();
		if ((ctx == null || ctx.config().enableFishingRodPvp) && entity instanceof Player) {
			ci.cancel();
		}
	}
}
