package fr.pvpfaction.storage;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

public final class ItemStackSerializer {
	private ItemStackSerializer() {
	}

	public static String serializeContainer(Container container, HolderLookup.Provider registries) {
		List<ItemStack> list = new ArrayList<>(container.getContainerSize());
		boolean anyNonEmpty = false;
		for (int i = 0; i < container.getContainerSize(); i++) {
			ItemStack stack = container.getItem(i);
			if (!stack.isEmpty()) {
				anyNonEmpty = true;
			}
			list.add(stack.copy());
		}
		if (!anyNonEmpty) {
			return "";
		}
		try {
			RegistryOps<Tag> ops = registries.createSerializationContext(NbtOps.INSTANCE);
			CompoundTag root = new CompoundTag();
			root.store("items", ItemStack.OPTIONAL_CODEC.listOf(), ops, list);
			ByteArrayOutputStream baos = new ByteArrayOutputStream();
			NbtIo.writeCompressed(root, baos);
			return Base64.getEncoder().encodeToString(baos.toByteArray());
		} catch (Exception e) {
			e.printStackTrace();
			return "";
		}
	}

	public static void deserializeIntoContainer(String base64, SimpleContainer container, HolderLookup.Provider registries) {
		container.clearContent();
		if (base64 == null || base64.isBlank()) {
			return;
		}
		try {
			byte[] bytes = Base64.getDecoder().decode(base64);
			CompoundTag root = NbtIo.readCompressed(new ByteArrayInputStream(bytes), NbtAccounter.unlimitedHeap());
			RegistryOps<Tag> ops = registries.createSerializationContext(NbtOps.INSTANCE);
			Optional<List<ItemStack>> decoded = root.read("items", ItemStack.OPTIONAL_CODEC.listOf(), ops);
			if (decoded.isPresent()) {
				List<ItemStack> items = decoded.get();
				int max = Math.min(items.size(), container.getContainerSize());
				for (int i = 0; i < max; i++) {
					ItemStack stack = items.get(i);
					container.setItem(i, stack != null ? stack.copy() : ItemStack.EMPTY);
				}
			}
		} catch (Exception e) {
			e.printStackTrace();
		}
	}
}
