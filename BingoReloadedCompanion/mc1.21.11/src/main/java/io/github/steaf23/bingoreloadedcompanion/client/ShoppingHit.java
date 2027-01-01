package io.github.steaf23.bingoreloadedcompanion.client;

record ShoppingHit(int left, int right, int top, int rows, int scroll, int count) {
	static final int HEIGHT = 18;

	ShoppingHit {
		scroll = clamp(scroll, count, rows);
	}

	private static int clamp(int offset, int count, int rows) {
		return Math.clamp(offset, 0, Math.max(0, count - rows));
	}

	int scrollBy(int delta) {
		return clamp(scroll + delta, count, rows);
	}

	int index(double x, double y) {
		if (x < left || x >= right || y < top) return -1;
		int row = (int) ((y - top) / HEIGHT);
		return row < rows && row + scroll < count ? row + scroll : -1;
	}
}
