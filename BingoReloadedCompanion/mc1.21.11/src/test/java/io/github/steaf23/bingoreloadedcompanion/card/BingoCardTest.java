package io.github.steaf23.bingoreloadedcompanion.card;

import org.junit.Test;

import java.util.Collections;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class BingoCardTest {
	private boolean valid(int size, int count) {
		return new BingoCard(null, size, Collections.nCopies(count, null)).hasValidGrid();
	}

	@Test public void rejectsEmptyIncompleteAndOversizedCards() {
		assertFalse(valid(0, 0));
		assertFalse(valid(3, 0));
		assertFalse(valid(3, 8));
		assertFalse(valid(5, 26));
		assertFalse(valid(-3, 9));
		assertFalse(valid(65536, 0));
	}

	@Test public void acceptsCompleteGrids() {
		assertTrue(valid(3, 9));
		assertTrue(valid(5, 25));
	}
}
