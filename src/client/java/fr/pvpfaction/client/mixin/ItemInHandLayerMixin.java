package fr.pvpfaction.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.pvpfaction.logic.Combat18Helper;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandLayer.class)
public abstract class ItemInHandLayerMixin<S extends ArmedEntityRenderState> {
	@Inject(
		method = "submitArmWithItem",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V"
		)
	)
	private void pvpfaction$orientSwordInThirdPersonGuardStance(
		S state,
		ItemStackRenderState itemState,
		ItemStack stack,
		HumanoidArm arm,
		PoseStack poseStack,
		SubmitNodeCollector collector,
		int packedLight,
		CallbackInfo ci
	) {
		if (state.getArmPose(arm) == HumanoidModel.ArmPose.BLOCK && Combat18Helper.isSword(stack)) {
			int sign = (arm == HumanoidArm.RIGHT) ? 1 : -1;
			// Angle the sword diagonally across the player's torso in 3rd-person guard posture (1.8.9 style)
			poseStack.translate(sign * -0.06F, 0.04F, -0.08F);
			poseStack.rotateDegrees(Axis.YP, sign * -45.0F);
			poseStack.rotateDegrees(Axis.XP, -25.0F);
			poseStack.rotateDegrees(Axis.ZP, sign * -45.0F);
		}
	}
}
