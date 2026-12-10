package fr.pvpfaction.storage;

import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Exposes the first N slots (e.g., 27 slots for default /f bank Tier 0) of a backing
 * 54-slot AutoSaveContainer so upgrading to 54 slots preserves all items live.
 */
public class FirstNContainerView implements Container {
	private final SimpleContainer backing;
	private final int size;

	public FirstNContainerView(SimpleContainer backing, int size) {
		this.backing = backing;
		this.size = Math.min(size, backing.getContainerSize());
	}

	@Override
	public int getContainerSize() {
		return size;
	}

	@Override
	public boolean isEmpty() {
		for (int i = 0; i < size; i++) {
			if (!backing.getItem(i).isEmpty()) {
				return false;
			}
		}
		return true;
	}

	@Override
	public ItemStack getItem(int slot) {
		return (slot >= 0 && slot < size) ? backing.getItem(slot) : ItemStack.EMPTY;
	}

	@Override
	public ItemStack removeItem(int slot, int amount) {
		return (slot >= 0 && slot < size) ? backing.removeItem(slot, amount) : ItemStack.EMPTY;
	}

	@Override
	public ItemStack removeItemNoUpdate(int slot) {
		return (slot >= 0 && slot < size) ? backing.removeItemNoUpdate(slot) : ItemStack.EMPTY;
	}

	@Override
	public void setItem(int slot, ItemStack stack) {
		if (slot >= 0 && slot < size) {
			backing.setItem(slot, stack);
		}
	}

	@Override
	public void setChanged() {
		backing.setChanged();
	}

	@Override
	public boolean stillValid(Player player) {
		return backing.stillValid(player);
	}

	@Override
	public void clearContent() {
		for (int i = 0; i < size; i++) {
			backing.setItem(i, ItemStack.EMPTY);
		}
		backing.setChanged();
	}
}
