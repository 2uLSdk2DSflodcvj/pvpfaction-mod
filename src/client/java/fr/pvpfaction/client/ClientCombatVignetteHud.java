package fr.pvpfaction.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class ClientCombatVignetteHud {
	private ClientCombatVignetteHud() {
	}

	public static void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || !ClientCombatState.isInCombat()) {
			return;
		}

		int w = graphics.guiWidth();
		int h = graphics.guiHeight();
		int borderThickness = Math.max(18, Math.min(w, h) / 10);

		// Smooth sinusoidal pulse (~0.10 to ~0.26 alpha)
		double wave = 0.5D + 0.5D * Math.sin(System.currentTimeMillis() / 220.0D);
		int edgeAlpha = (int) Math.round(26 + wave * 42); // 26..68 out of 255
		int edgeColor = (edgeAlpha << 24) | 0xB00000;
		int transparentRed = 0x00B00000;

		// Top & Bottom vertical gradients
		graphics.fillGradient(0, 0, w, borderThickness, edgeColor, transparentRed);
		graphics.fillGradient(0, h - borderThickness, w, h, transparentRed, edgeColor);

		// Left & Right stepped soft borders
		int steps = 6;
		int stepWidth = Math.max(2, borderThickness / steps);
		for (int i = 0; i < steps; i++) {
			int stepAlpha = (edgeAlpha * (steps - i)) / (steps + 2);
			int stepCol = (stepAlpha << 24) | 0xB00000;
			int x0 = i * stepWidth;
			int x1 = x0 + stepWidth;
			graphics.fill(x0, 0, x1, h, stepCol);
			graphics.fill(w - x1, 0, w - x0, h, stepCol);
		}
	}
}
