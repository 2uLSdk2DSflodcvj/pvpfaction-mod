package fr.pvpfaction.mixin;

import fr.pvpfaction.ModContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ServerExplosion;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

@Mixin(ServerExplosion.class)
public abstract class ServerExplosionMixin {
	@Shadow
	@Final
	private ServerLevel level;

	@Inject(method = "calculateExplodedPositions", at = @At("RETURN"), cancellable = true)
	private void pvpfaction$protectClaimedAndServerZoneBlocksFromExplosions(CallbackInfoReturnable<List<BlockPos>> cir) {
		ModContext ctx = ModContext.get();
		if (ctx == null) {
			return;
		}
		List<BlockPos> original = cir.getReturnValue();
		if (original == null || original.isEmpty()) {
			return;
		}
		List<BlockPos> filtered = new ArrayList<>(original.size());
		for (BlockPos pos : original) {
			if (!ctx.claims().isBlockProtectedFromExplosion(this.level, pos)) {
				filtered.add(pos);
			}
		}
		if (filtered.size() != original.size()) {
			cir.setReturnValue(filtered);
		}
	}
}
