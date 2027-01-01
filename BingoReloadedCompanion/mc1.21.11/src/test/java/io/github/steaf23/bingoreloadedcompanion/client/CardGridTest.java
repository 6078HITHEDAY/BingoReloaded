package io.github.steaf23.bingoreloadedcompanion.client;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class CardGridTest {
	@Test public void centeredSmallCardLeavesMarginsFree() {
		assertEquals(-1, CardGrid.cell(21.99, 22, 3));
		assertEquals(-1, CardGrid.cell(22, 21.99, 3));
		assertEquals(0, CardGrid.cell(22, 22, 3));
		assertEquals(4, CardGrid.cell(44, 44, 3));
		assertEquals(8, CardGrid.cell(87.99, 87.99, 3));
		assertEquals(-1, CardGrid.cell(88, 22, 3));
		assertEquals(-1, CardGrid.cell(22, 88, 3));
	}

	@Test public void fullCardUsesExclusiveRightAndBottomEdges() {
		assertEquals(110, CardGrid.HUD_SIZE);
		assertEquals(0, CardGrid.cell(0, 0, 5));
		assertEquals(5, CardGrid.cell(0, 22, 5));
		assertEquals(24, CardGrid.cell(109.99, 109.99, 5));
		assertEquals(-1, CardGrid.cell(110, 0, 5));
		assertEquals(-1, CardGrid.cell(0, 110, 5));
	}

	@Test public void everyDrawnCellMapsBackToItsIndex() {
		for (int size : new int[]{3, 5}) {
			for (int i = 0; i < size * size; i++) {
				int x = CardGrid.position(i % size, size);
				int y = CardGrid.position(i / size, size);
				assertEquals(i, CardGrid.cell(x, y, size));
				assertEquals(i, CardGrid.cell(x + 21.99, y + 21.99, size));
			}
		}
	}
}
