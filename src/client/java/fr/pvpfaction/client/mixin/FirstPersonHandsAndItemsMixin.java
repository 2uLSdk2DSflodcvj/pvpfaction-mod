package fr.pvpfaction.client.mixin;

import fr.pvpfaction.logic.Combat18Helper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.FirstPersonHandsAndItems;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FirstPersonHandsAndItems.class)
public abstract class FirstPersonHandsAndItemsMixin {
	@Inject(method = "itemUsed", at = @At("HEAD"), cancellable = true)
	private void pvpfaction$preventEquipDipOnSwordBlock(InteractionHand hand, CallbackInfo ci) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player != null && Combat18Helper.isSword(player.getItemInHand(hand))) {
			// Classic 1.8.9: raising sword into guard or Block-Hitting does not dip the sword off-screen
			ci.cancel();
		}
	}
}
