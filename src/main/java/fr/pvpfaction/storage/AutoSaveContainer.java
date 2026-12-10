package fr.pvpfaction.storage;

import net.minecraft.world.SimpleContainer;

import java.util.function.Consumer;

public class AutoSaveContainer extends SimpleContainer {
	private final Consumer<SimpleContainer> onSave;
	private boolean ready = false;

	public AutoSaveContainer(int size, Consumer<SimpleContainer> onSave) {
		super(size);
		this.onSave = onSave;
	}

	public void markReady() {
		this.ready = true;
	}

	@Override
	public void setChanged() {
		super.setChanged();
		if (ready && onSave != null) {
			onSave.accept(this);
		}
	}
}
