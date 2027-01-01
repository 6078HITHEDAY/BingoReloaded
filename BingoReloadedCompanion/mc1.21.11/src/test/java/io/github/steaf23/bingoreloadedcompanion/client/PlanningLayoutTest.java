package io.github.steaf23.bingoreloadedcompanion.client;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PlanningLayoutTest {
	@Test
	public void mapsGridCellsAndRejectsOutsideClicks() {
		assertGrid(new PlanningLayout(480, 270, 3), 3, 155, 80, 25);
		assertGrid(new PlanningLayout(480, 270, 5), 5, 105, 72, 25);
	}

	@Test
	public void resetAndSwitchButtonsRespectFeatureAndSelectionGuards() {
		var layout = new PlanningLayout(480, 270, 3);
		assertFalse(layout.overReset(155, 193, 0));
		assertFalse(layout.overReset(154.99, 193, 1));
		assertFalse(layout.overReset(219, 193, 1));
		assertFalse(layout.overReset(155, 192.99, 1));
		assertFalse(layout.overReset(155, 210, 1));
		assertTrue(layout.overReset(155, 193, 1));
		assertTrue(layout.overReset(218.99, 209.99, 2));

		assertFalse(layout.overSwitch(379, 61, false));
		assertFalse(layout.overSwitch(378.99, 61, true));
		assertFalse(layout.overSwitch(423, 61, true));
		assertFalse(layout.overSwitch(379, 60.99, true));
		assertFalse(layout.overSwitch(379, 77, true));
		assertTrue(layout.overSwitch(379, 61, true));
		assertTrue(layout.overSwitch(422.99, 76.99, true));
	}

	@Test
	public void clampScrollBoundsNegativeAndOverflowingStepOffsets() {
		assertEquals(0, PlanningLayout.clampScroll(-3, 4, 8));
		assertEquals(0, PlanningLayout.clampScroll(5, 4, 8));
		assertEquals(0, PlanningLayout.clampScroll(-1, 10, 4));
		assertEquals(6, PlanningLayout.clampScroll(9, 10, 4));
		assertEquals(3, PlanningLayout.clampScroll(3, 10, 4));
		assertEquals(0, PlanningLayout.clampScroll(2, 0, 4));
	}

	private static void assertGrid(PlanningLayout layout, int size, int left, int top, int pitch) {
		assertEquals(pitch, layout.pitch());
		assertEquals(left, layout.left());
		assertEquals(top, layout.top());
		for (int row = 0; row < size; row++) {
			for (int col = 0; col < size; col++) {
				int index = row * size + col;
				double x0 = left + col * pitch;
				double y0 = top + row * pitch;
				assertEquals(index, layout.cellAt(x0, y0));
				assertEquals(index, layout.cellAt(x0 + pitch - 0.01, y0 + pitch - 0.01));
			}
		}
		assertEquals(-1, layout.cellAt(left - 0.01, top));
		assertEquals(-1, layout.cellAt(left, top - 0.01));
		assertEquals(-1, layout.cellAt(left + size * pitch, top));
		assertEquals(-1, layout.cellAt(left, top + size * pitch));
	}
}
