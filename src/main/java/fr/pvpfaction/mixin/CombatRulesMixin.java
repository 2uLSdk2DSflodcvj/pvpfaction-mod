package fr.pvpfaction.mixin;

import fr.pvpfaction.ModContext;
import fr.pvpfaction.logic.Combat18Helper;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(CombatRules.class)
public abstract class CombatRulesMixin {
	@Inject(method = "getDamageAfterAbsorb", at = @At("HEAD"), cancellable = true)
	private static void pvpfaction$classic18ArmorFormula(
		LivingEntity entity,
		float damage,
		DamageSource source,
		float armorValue,
		float armorToughness,
		CallbackInfoReturnable<Float> cir
	) {
		ModContext ctx = ModContext.get();
		if (ctx == null || ctx.config().enable18DamageAndArmor) {
			cir.setReturnValue(Combat18Helper.calculate18ArmorAfterAbsorb(damage, armorValue, armorToughness));
		}
	}
}
