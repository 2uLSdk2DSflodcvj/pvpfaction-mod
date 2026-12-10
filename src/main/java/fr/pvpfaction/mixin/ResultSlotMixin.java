package fr.pvpfaction.mixin;

import fr.pvpfaction.logic.CraftSignatureHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Intercepts crafting completion in both 2x2 inventory and 3x3 crafting table
 * across normal clicks, Shift-click quick-moves, and hotbar swaps.
 */
@Mixin(ResultSlot.class)
public abstract class ResultSlotMixin {
	@Shadow
	@Final
	private Player player;

	@Inject(method = "checkTakeAchievements", at = @At("HEAD"))
	private void pvpfaction$signCraftedWeaponOrArmor(ItemStack stack, CallbackInfo ci) {
		if (this.player != null && !this.player.level().isClientSide() && stack != null && !stack.isEmpty()) {
			CraftSignatureHelper.signCraftedStack(stack, this.player.getScoreboardName());
		}
	}
}
