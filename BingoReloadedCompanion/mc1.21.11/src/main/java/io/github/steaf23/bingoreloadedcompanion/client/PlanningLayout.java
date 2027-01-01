package io.github.steaf23.bingoreloadedcompanion.client;

public record PlanningLayout(int width, int height, int cardSize) {
	public int pitch() {
		return Math.min(25, (height - 64) / cardSize);
	}

	public int top() {
		return (height - Math.max(110, pitch() * cardSize)) / 2;
	}

	public int bottom() {
		return height - top();
	}

	public int left() {
		return width / 2 - 10 - pitch() * cardSize;
	}

	public int rightX() {
		return width / 2 + 8;
	}

	public int endX() {
		return Math.min(width - 8, width / 2 + 183);
	}

	public int cellAt(double x, double y) {
		double col = (x - left()) / pitch();
		double row = (y - top()) / pitch();
		if (col < 0 || row < 0 || col >= cardSize || row >= cardSize) return -1;
		return (int) row * cardSize + (int) col;
	}

	public boolean overReset(double x, double y, int selectionCount) {
		return selectionCount > 0 && x >= left() && x < left() + 64 && y >= bottom() + 3 && y < bottom() + 20;
	}

	public boolean overSwitch(double x, double y, boolean stepsFeatureEnabled) {
		return stepsFeatureEnabled && x >= endX() - 44 && x < endX() && y >= top() - 19 && y < top() - 3;
	}

	public ShoppingHit shoppingWindow(int scroll, int itemCount) {
		return new ShoppingHit(rightX(), endX(), top(), (height - 2 * top()) / ShoppingHit.HEIGHT, scroll, itemCount);
	}

	public int stepRows() {
		return Math.max(0, (bottom() - top()) / 12);
	}

	public static int clampScroll(int scroll, int totalRows, int visibleRows) {
		return Math.clamp(scroll, 0, Math.max(0, totalRows - Math.max(0, visibleRows)));
	}
}
