package io.github.steaf23.bingoreloadedcompanion.client;

public final class CardGrid {
	private CardGrid() {}

	// Coordinates are relative to the HUD origin, before GUI scaling.
	public static int cell(double x, double y, int size) {
		int offset = size == 3 ? 22 : 0;
		x -= offset;
		y -= offset;
		if (x < 0 || y < 0 || x >= 22 * size || y >= 22 * size) return -1;
		return (int) (y / 22) * size + (int) (x / 22);
	}

	public static int glowAlpha(long remainingMillis) {
		return (int) Math.clamp(remainingMillis * 255 / 900, 0, 255);
	}
}
