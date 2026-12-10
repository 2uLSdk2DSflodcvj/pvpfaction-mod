package fr.pvpfaction.mixin;

import fr.pvpfaction.logic.CraftSignatureHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Signs crafted weapons & armor directly inside the server crafting result preview
 * for both 2x2 inventory and 3x3 crafting table so the signature is immediately
 * visible in the output slot and preserved across click, Shift-click, drop, and hotbar swap.
 */
@Mixin(CraftingMenu.class)
public abstract class CraftingMenuMixin {
	@Inject(
		method = "slotChangedCraftingGrid",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/inventory/ResultContainer;setItem(ILnet/minecraft/world/item/ItemStack;)V",
			shift = At.Shift.AFTER
		)
	)
	private static void pvpfaction$signAssembledCraftingResult(
		AbstractContainerMenu menu,
		ServerLevel level,
		Player player,
		CraftingContainer craftSlots,
		ResultContainer resultSlots,
		RecipeHolder<CraftingRecipe> recipeHint,
		CallbackInfo ci
	) {
		if (player == null) {
			return;
		}
		ItemStack result = resultSlots.getItem(0);
		if (!result.isEmpty()) {
			CraftSignatureHelper.signCraftedStack(result, player.getScoreboardName());
		}
	}
}
