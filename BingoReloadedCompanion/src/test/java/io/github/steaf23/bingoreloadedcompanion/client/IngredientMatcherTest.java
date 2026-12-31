package io.github.steaf23.bingoreloadedcompanion.client;

import java.util.List;
import org.junit.Test;

import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertFalse;

public class IngredientMatcherTest {
	private record Stack(String name, int amount) {}

	private static boolean fits(List<Stack> stacks, int crafts, String... slots) {
		return IngredientMatcher.fits(stacks, List.of(slots), crafts,
				(slot, stack) -> slot.contains(stack.name()), Stack::amount);
	}

	@Test
	public void handlesOverlappingChoices() {
		var oak = new Stack("oak", 1);
		var birch = new Stack("birch", 1);
		var mixed = List.of(oak, birch);
		assertTrue(fits(mixed, 1, "oak|birch", "oak"));
		assertFalse(fits(mixed, 1, "oak", "oak"));
		assertFalse(fits(List.of(oak, new Stack("birch", 8)), 1, "oak", "oak", "oak|birch"));
	}

	@Test
	public void checksRepeatedCraftsAndSplitStacks() {
		var oak = new Stack("oak", 1);
		var mixed = List.of(oak, new Stack("birch", 1));
		assertTrue(fits(mixed, 2, "oak|birch"));
		assertFalse(fits(mixed, 3, "oak|birch"));
		assertTrue(fits(List.of(oak, new Stack("oak", 7)), 2, "oak", "oak", "oak", "oak"));
		assertFalse(fits(List.of(oak, new Stack("oak", 6)), 2, "oak", "oak", "oak", "oak"));
		assertTrue(fits(List.of(new Stack("oak", 9)), 1, "oak", "oak", "oak", "oak", "oak", "oak", "oak", "oak", "oak"));
		assertFalse(fits(mixed, 1));
	}
}
