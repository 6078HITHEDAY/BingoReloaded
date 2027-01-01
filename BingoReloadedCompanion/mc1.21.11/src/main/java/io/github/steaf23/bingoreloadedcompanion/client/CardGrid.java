package io.github.steaf23.bingoreloadedcompanion.client;

public final class CardGrid {
	private CardGrid() {}
	private static final int PITCH = 22;
	public static final int HUD_SIZE = 5 * PITCH;

	public static int position(int coordinate, int size) {
		return (coordinate + (size == 3 ? 1 : 0)) * PITCH;
	}

	// Coordinates are relative to the HUD origin, before GUI scaling.
	public static int cell(double x, double y, int size) {
		int offset = position(0, size);
		x -= offset;
		y -= offset;
		if (x < 0 || y < 0 || x >= PITCH * size || y >= PITCH * size) return -1;
		return (int) (y / PITCH) * size + (int) (x / PITCH);
	}
}
