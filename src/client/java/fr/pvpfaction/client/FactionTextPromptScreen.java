package fr.pvpfaction.client;

import fr.pvpfaction.network.PvpNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/**
 * Clean client-side text input dialog used by the Faction Leader to rename their faction
 * (or by a factionless player to create a new faction) directly from /f menu.
 */
public class FactionTextPromptScreen extends Screen {
	private final int promptType;
	private final String initialValue;
	private EditBox nameBox;

	public FactionTextPromptScreen(int promptType, String initialValue) {
		super(Component.translatable(
			promptType == PvpNetworking.PROMPT_RENAME_FACTION
				? "pvpfaction.prompt.rename_title"
				: "pvpfaction.prompt.create_title"
		));
		this.promptType = promptType;
		this.initialValue = initialValue != null ? initialValue : "";
	}

	@Override
	protected void init() {
		int centerX = this.width / 2;
		int centerY = this.height / 2;

		this.nameBox = new EditBox(this.font, centerX - 90, centerY - 12, 180, 20, Component.translatable("pvpfaction.prompt.field_label"));
		this.nameBox.setMaxLength(16);
		this.nameBox.setValue(this.initialValue);
		this.nameBox.setHint(Component.translatable("pvpfaction.prompt.hint"));
		this.addRenderableWidget(this.nameBox);
		this.setInitialFocus(this.nameBox);

		this.addRenderableWidget(
			Button.builder(Component.translatable("pvpfaction.prompt.confirm"), btn -> submitAndClose())
				.bounds(centerX - 92, centerY + 18, 88, 20)
				.build()
		);
		this.addRenderableWidget(
			Button.builder(Component.translatable("pvpfaction.prompt.cancel"), btn -> cancelAndReopenMenu())
				.bounds(centerX + 4, centerY + 18, 88, 20)
				.build()
		);
	}

	private void submitAndClose() {
		String entered = this.nameBox != null ? this.nameBox.getValue().trim() : "";
		if (ClientPlayNetworking.canSend(PvpNetworking.SubmitTextPromptPayload.TYPE)) {
			ClientPlayNetworking.send(new PvpNetworking.SubmitTextPromptPayload(this.promptType, entered));
		}
		this.onClose();
	}

	private void cancelAndReopenMenu() {
		if (ClientPlayNetworking.canSend(PvpNetworking.OpenMenuRequestPayload.TYPE)) {
			ClientPlayNetworking.send(new PvpNetworking.OpenMenuRequestPayload(PvpNetworking.GuiType.MY_FACTION_MENU.ordinal()));
		}
		this.onClose();
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == 257 || event.key() == 335) { // Enter or Numpad Enter
			submitAndClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		int centerX = this.width / 2;
		int centerY = this.height / 2;

		// Subtle framed dialog backdrop
		int boxLeft = centerX - 110;
		int boxTop = centerY - 48;
		int boxRight = centerX + 110;
		int boxBottom = centerY + 50;
		graphics.fill(boxLeft - 1, boxTop - 1, boxRight + 1, boxBottom + 1, 0xCCFFAA00);
		graphics.fill(boxLeft, boxTop, boxRight, boxBottom, 0xE0141414);

		super.extractRenderState(graphics, mouseX, mouseY, partialTick);

		int titleX = centerX - this.font.width(this.title) / 2;
		graphics.text(this.font, this.title, titleX, centerY - 38, 0xFFFFFFFF, true);

		Component sub = Component.translatable("pvpfaction.prompt.allowed_chars");
		int subX = centerX - this.font.width(sub) / 2;
		graphics.text(this.font, sub, subX, centerY - 25, 0xFFAAAAAA, false);
	}
}
