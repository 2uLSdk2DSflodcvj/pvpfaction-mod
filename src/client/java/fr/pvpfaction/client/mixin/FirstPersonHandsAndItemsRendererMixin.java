package fr.pvpfaction.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.pvpfaction.logic.Combat18Helper;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
public abstract class FirstPersonHandsAndItemsRendererMixin {
	@Shadow
	private void swingArm(float swingProgress, PoseStack poseStack, int armSign, HumanoidArm arm) {
	}

	@Inject(
		method = "submitArmWithItem",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/FirstPersonHandsAndItemsRenderer;applyItemArmTransform(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/entity/HumanoidArm;F)V",
			shift = At.Shift.AFTER,
			ordinal = 0
		)
	)
	private void pvpfaction$apply18CombinedBlockHitSwingInFirstPerson(
		PlayerRenderState playerState,
		FirstPersonHandsAndItemsRenderState handsState,
		float partialTick,
		float pitch,
		InteractionHand hand,
		float swingProgress,
		ItemStack stack,
		float equipProgress,
		PoseStack poseStack,
		SubmitNodeCollector collector,
		int packedLight,
		CallbackInfo ci
	) {
		if (!Combat18Helper.isSword(stack) || swingProgress <= 0.0F || playerState.avatarRenderState == null) {
			return;
		}
		HumanoidArm mainArm = playerState.avatarRenderState.mainArm;
		HumanoidArm arm = (hand == InteractionHand.MAIN_HAND) ? mainArm : mainArm.getOpposite();
		int sign = (arm == HumanoidArm.RIGHT) ? 1 : -1;
		// Apply 1.8 swing right before vanilla's BLOCK matrix (-102.25°, 13.365°, 78.05°) for authentic 1.8 Block-Hit!
		this.swingArm(swingProgress, poseStack, sign, arm);
	}
}
