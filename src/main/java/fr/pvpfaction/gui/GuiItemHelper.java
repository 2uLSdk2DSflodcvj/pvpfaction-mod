package fr.pvpfaction.gui;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.ResolvableProfile;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class GuiItemHelper {
	private GuiItemHelper() {
	}

	public static ItemStack createIcon(Item item, String displayName, List<String> loreLines) {
		ItemStack stack = new ItemStack(item);
		stack.set(DataComponents.CUSTOM_NAME, Component.literal(displayName));
		if (loreLines != null && !loreLines.isEmpty()) {
			List<Component> comps = new ArrayList<>(loreLines.size());
			for (String line : loreLines) {
				comps.add(Component.literal(line));
			}
			stack.set(DataComponents.LORE, new ItemLore(comps));
		}
		return stack;
	}

	public static ItemStack createIcon(Item item, String displayName, String... loreLines) {
		return createIcon(item, displayName, List.of(loreLines));
	}

	public static ItemStack createPlayerHead(ServerPlayer onlinePlayer, UUID fallbackUuid, String playerName, String displayName, List<String> loreLines) {
		ItemStack stack = createIcon(Items.PLAYER_HEAD, displayName, loreLines);
		if (onlinePlayer != null) {
			stack.set(DataComponents.PROFILE, ResolvableProfile.createResolved(onlinePlayer.getGameProfile()));
		} else if (playerName != null && !playerName.isBlank()) {
			stack.set(DataComponents.PROFILE, ResolvableProfile.createUnresolved(playerName));
		} else if (fallbackUuid != null) {
			stack.set(DataComponents.PROFILE, ResolvableProfile.createUnresolved(fallbackUuid));
		}
		return stack;
	}
}
