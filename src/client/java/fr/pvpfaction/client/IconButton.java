package fr.pvpfaction.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

public class IconButton extends Button {
	private final ItemStack iconStack;

	public IconButton(int x, int y, int size, ItemStack iconStack, Component tooltipText, OnPress onPress) {
		super(x, y, size, size, Component.empty(), onPress, DEFAULT_NARRATION);
		this.iconStack = iconStack;
		if (tooltipText != null) {
			this.setTooltip(Tooltip.create(tooltipText));
		}
	}

	@Override
	protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		this.extractDefaultSprite(graphics);
		int iconX = this.getX() + (this.getWidth() - 16) / 2;
		int iconY = this.getY() + (this.getHeight() - 16) / 2;
		graphics.fakeItem(this.iconStack, iconX, iconY);
	}
}
