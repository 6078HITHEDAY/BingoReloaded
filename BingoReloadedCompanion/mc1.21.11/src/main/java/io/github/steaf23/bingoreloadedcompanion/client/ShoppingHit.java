package io.github.steaf23.bingoreloadedcompanion.client;

final class ShoppingHit {
	static final int HEIGHT = 18;

	static int index(double x, double y, int left, int right, int top, int bottom, int scroll, int count) {
		if (x < left || x >= right || y < top || scroll < 0) return -1;
		int row = (int) ((y - top) / HEIGHT);
		if (row >= (bottom - top) / HEIGHT || row + scroll >= count) return -1;
		return row + scroll;
	}
}
