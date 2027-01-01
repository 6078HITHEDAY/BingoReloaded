package io.github.steaf23.bingoreloadedcompanion.client;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class ShoppingHitTest {
	private int hit(double x, double y, int count) {
		return new ShoppingHit(20, 100, 10, 2, 3, count).index(x, y);
	}

	@Test
	public void mapsScrolledRows() {
		assertEquals(3, hit(20, 10, 8));
		assertEquals(3, hit(99.9, 27.9, 8));
		assertEquals(4, hit(50, 28, 8));
	}

	@Test
	public void ignoresMarginsAndUnrenderedRows() {
		assertEquals(-1, hit(19, 10, 8));
		assertEquals(-1, hit(100, 10, 8));
		assertEquals(-1, hit(20, 9, 8));
		assertEquals(-1, hit(20, 46, 8));
		assertEquals(3, hit(20, 28, 4));
		assertEquals(-1, hit(20, 28, 1));
		assertEquals(-1, hit(20, 10, 0));
	}

	@Test public void lookupBeforeRedrawUsesOnlyReachableOffsets() {
		assertEquals(0, new ShoppingHit(20, 100, 10, 6, 0, 2).scrollBy(1));
		assertEquals(1, new ShoppingHit(20, 100, 10, 6, 3, 8).scrollBy(-1));
		assertEquals(0, new ShoppingHit(20, 100, 10, 6, 1, 2).index(20, 10));
		assertEquals(0, new ShoppingHit(20, 100, 10, 6, -1, 8).index(20, 10));
		assertEquals(2, new ShoppingHit(20, 100, 10, 6, 3, 8).index(20, 10));
	}
}
