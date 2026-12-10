package fr.pvpfaction.mixin;

import fr.pvpfaction.ModContext;
import fr.pvpfaction.logic.Combat18Helper;
import fr.pvpfaction.logic.CraftSignatureHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Item.class)
public abstract class ItemMixin {
	@Inject(method = "getUseAnimation", at = @At("HEAD"), cancellable = true)
	private void pvpfaction$swordBlockAnimation(ItemStack stack, CallbackInfoReturnable<ItemUseAnimation> cir) {
		ModContext ctx = ModContext.get();
		if ((ctx == null || ctx.config().enable18SwordBlocking) && Combat18Helper.isSword(stack)) {
			cir.setReturnValue(ItemUseAnimation.BLOCK);
		}
	}

	@Inject(method = "getUseDuration", at = @At("HEAD"), cancellable = true)
	private void pvpfaction$swordBlockDuration(ItemStack stack, LivingEntity entity, CallbackInfoReturnable<Integer> cir) {
		ModContext ctx = ModContext.get();
		if ((ctx == null || ctx.config().enable18SwordBlocking) && Combat18Helper.isSword(stack)) {
			cir.setReturnValue(72000);
		}
	}

	@Inject(method = "use", at = @At("HEAD"), cancellable = true)
	private void pvpfaction$startSwordBlockingOnRightClick(
		Level level,
		Player player,
		InteractionHand hand,
		CallbackInfoReturnable<InteractionResult> cir
	) {
		ModContext ctx = ModContext.get();
		if (ctx != null && !ctx.config().enable18SwordBlocking) {
			return;
		}
		if (Combat18Helper.canStartSwordBlocking(player, hand)) {
			player.startUsingItem(hand);
			cir.setReturnValue(InteractionResult.CONSUME);
		}
	}

	@Inject(method = "onCraftedBy", at = @At("HEAD"))
	private void pvpfaction$signCraftedEquipment(ItemStack stack, Player player, CallbackInfo ci) {
		if (player != null && !player.level().isClientSide() && stack != null && !stack.isEmpty()) {
			CraftSignatureHelper.signCraftedStack(stack, player.getScoreboardName());
		}
	}
}
