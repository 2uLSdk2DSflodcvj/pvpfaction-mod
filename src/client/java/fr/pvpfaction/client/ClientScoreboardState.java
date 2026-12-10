package fr.pvpfaction.client;

import java.util.List;

public final class ClientScoreboardState {
	public record Snapshot(boolean visible, String title, List<String> lines) {
	}

	private static volatile Snapshot current = new Snapshot(false, "", List.of());

	private ClientScoreboardState() {
	}

	public static void update(boolean visible, String title, List<String> lines) {
		current = new Snapshot(visible, title != null ? title : "", lines != null ? List.copyOf(lines) : List.of());
	}

	public static void reset() {
		current = new Snapshot(false, "", List.of());
	}

	public static Snapshot get() {
		return current;
	}
}
