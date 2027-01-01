package io.github.steaf23.bingoreloadedcompanion.client;

public enum Craftability {
	DIRECT(0x46F578), RECURSIVE(0xFFB52E), SMELT(0x53DFFF);

	private final int color;

	Craftability(int color) {
		this.color = color;
	}

	public int color() {
		return color;
	}
}
