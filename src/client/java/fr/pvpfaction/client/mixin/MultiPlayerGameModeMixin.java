package fr.pvpfaction.client.mixin;

import fr.pvpfaction.client.ClientCombatState;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin {
	@Inject(method = "useItem", at = @At("HEAD"), cancellable = true)
	private void pvpfaction$blockClientEnchantedGoldenAppleInCombat(
		Player player,
		InteractionHand hand,
		CallbackInfoReturnable<InteractionResult> cir
	) {
		ItemStack stack = player.getItemInHand(hand);
		if (!stack.is(Items.ENCHANTED_GOLDEN_APPLE)) {
			return;
		}
		int combatSec = ClientCombatState.getCombatSecondsRemaining();
		if (combatSec > 0) {
			player.stopUsingItem();
			player.playSound(SoundEvents.NOTE_BLOCK_BASS.value(), 1.0F, 0.5F);
			if (player instanceof LocalPlayer lp) {
				lp.sendOverlayMessage(Component.translatable("pvpfaction.combat.ega_blocked", combatSec));
			}
			cir.setReturnValue(InteractionResult.FAIL);
			return;
		}
		int egaCd = ClientCombatState.getEgaCooldownSecondsRemaining();
		if (egaCd > 0) {
			player.stopUsingItem();
			player.playSound(SoundEvents.NOTE_BLOCK_BASS.value(), 1.0F, 0.6F);
			if (player instanceof LocalPlayer lp) {
				lp.sendOverlayMessage(Component.translatable("pvpfaction.combat.ega_cooldown", egaCd));
			}
			cir.setReturnValue(InteractionResult.FAIL);
		}
	}
}
