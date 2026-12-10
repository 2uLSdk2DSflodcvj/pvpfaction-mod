package fr.pvpfaction.client.mixin;

import fr.pvpfaction.logic.Combat18Helper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public abstract class MinecraftClientMixin {
	@Shadow
	protected int missTime;

	@Shadow
	public LocalPlayer player;

	@Shadow
	public MultiPlayerGameMode gameMode;

	@Shadow
	@Final
	public Options options;

	@Shadow
	private boolean startAttack() {
		return false;
	}

	@Inject(method = "startAttack", at = @At("HEAD"))
	private void pvpfaction$removeClientMissCooldown(CallbackInfoReturnable<Boolean> cir) {
		// Minecraft 1.8 PvP spam-click: swinging at air before hitting a player never adds a 10-tick attack lock
		this.missTime = 0;
	}

	@Inject(method = "handleKeybinds", at = @At("HEAD"))
	private void pvpfaction$allow18BlockHitWhileSwordBlocking(CallbackInfo ci) {
		if (this.player == null || this.gameMode == null) {
			return;
		}
		if (this.player.isUsingItem()
			&& this.player.getUsedItemHand() == InteractionHand.MAIN_HAND
			&& Combat18Helper.isSword(this.player.getUseItem())) {
			// In 1.9+, holding right-click consumes keyAttack clicks without swinging/attacking.
			// Here we restore classic 1.8.9 Block-Hit: left-click attacks cleanly and re-engages sword block if right-click stays held!
			boolean attacked = false;
			while (this.options.keyAttack.consumeClick()) {
				if (!attacked) {
					this.gameMode.releaseUsingItem(this.player);
					attacked = true;
				}
				this.startAttack();
			}
			if (attacked && this.options.keyUse.isDown() && Combat18Helper.canStartSwordBlocking(this.player, InteractionHand.MAIN_HAND)) {
				this.gameMode.useItem(this.player, InteractionHand.MAIN_HAND);
			}
		}
	}
}
