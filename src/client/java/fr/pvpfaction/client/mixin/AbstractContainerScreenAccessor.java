package fr.pvpfaction.client.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractContainerScreen.class)
public interface AbstractContainerScreenAccessor {
	@Accessor("leftPos")
	int pvpfaction$getLeftPos();

	@Accessor("topPos")
	int pvpfaction$getTopPos();

	@Accessor("imageWidth")
	int pvpfaction$getImageWidth();

	@Accessor("imageHeight")
	int pvpfaction$getImageHeight();

	@Accessor("hoveredSlot")
	Slot pvpfaction$getHoveredSlot();
}
