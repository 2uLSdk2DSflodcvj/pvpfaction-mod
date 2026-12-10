package fr.pvpfaction.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

public final class ClientScoreboardHud {
	private static final int HEADER_BG_COLOR = 0x78000000;
	private static final int BODY_BG_COLOR = 0x55000000;
	private static final int ACCENT_LINE_COLOR = 0xAAFFAA00;
	private static final int PADDING_X = 6;
	private static final int PADDING_Y = 4;
	private static final int RIGHT_MARGIN = 3;
	private static final int LINE_HEIGHT = 10;

	private ClientScoreboardHud() {
	}

	public static void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			return;
		}

		ClientScoreboardState.Snapshot snap = ClientScoreboardState.get();
		if (!snap.visible() || snap.lines().isEmpty()) {
			return;
		}

		Font font = mc.font;
		Component titleComp = Component.literal(snap.title());
		int maxWidth = font.width(titleComp);

		List<Component> lineComponents = new ArrayList<>(snap.lines().size());
		for (String raw : snap.lines()) {
			Component comp = Component.literal(raw);
			lineComponents.add(comp);
			int w = font.width(comp);
			if (w > maxWidth) {
				maxWidth = w;
			}
		}

		int boxWidth = maxWidth + PADDING_X * 2;
		int headerHeight = 13;
		int bodyHeight = lineComponents.size() * LINE_HEIGHT + PADDING_Y * 2;
		int totalHeight = headerHeight + 1 + bodyHeight;

		int screenWidth = graphics.guiWidth();
		int screenHeight = graphics.guiHeight();

		int xRight = screenWidth - RIGHT_MARGIN;
		int xLeft = xRight - boxWidth;
		int yTop = Math.max(8, (screenHeight - totalHeight) / 2);

		// Header background + subtle gold separator + body background
		graphics.fill(xLeft, yTop, xRight, yTop + headerHeight, HEADER_BG_COLOR);
		graphics.fill(xLeft, yTop + headerHeight, xRight, yTop + headerHeight + 1, ACCENT_LINE_COLOR);
		graphics.fill(xLeft, yTop + headerHeight + 1, xRight, yTop + totalHeight, BODY_BG_COLOR);

		// Centered bold server title
		int titleX = xLeft + (boxWidth - font.width(titleComp)) / 2;
		graphics.text(font, titleComp, titleX, yTop + 3, 0xFFFFFFFF, true);

		// Crisp no-flicker lines
		int cursorY = yTop + headerHeight + 1 + PADDING_Y;
		for (Component line : lineComponents) {
			if (!line.getString().isEmpty()) {
				graphics.text(font, line, xLeft + PADDING_X, cursorY, 0xFFFFFFFF, true);
			}
			cursorY += LINE_HEIGHT;
		}
	}
}
