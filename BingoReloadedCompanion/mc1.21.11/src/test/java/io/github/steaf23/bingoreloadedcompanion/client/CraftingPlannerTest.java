package io.github.steaf23.bingoreloadedcompanion.client;

import org.junit.Test;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class CraftingPlannerTest {
	private final CraftingPlanner<String> planner = new CraftingPlanner<>();

	public CraftingPlannerTest() {
		var plank = List.of("oak", "birch");
		planner.add("oak", 4, List.of(List.of("oak_log")));
		planner.add("birch", 4, List.of(List.of("birch_log")));
		planner.add("chest", 1, Collections.nCopies(8, plank));
		planner.add("stick", 4, Collections.nCopies(2, plank));
		planner.add("torch", 4, List.of(List.of("stick"), List.of("coal")));
	}

	@Test
	public void chestUsesTwoLogs() {
		assertEquals(3, planner.crafts(Map.of("oak_log", 2), "chest", 1));
		assertEquals(Integer.MAX_VALUE, planner.crafts(Map.of("oak_log", 1), "chest", 1));
		assertEquals(3, planner.crafts(Map.of("oak_log", 1, "birch_log", 1), "chest", 1));
		assertEquals(2, planner.crafts(Map.of("birch", 4, "oak_log", 1), "chest", 1));
	}

	@Test
	public void countsExistingTargetsAndReusesBatchSurplus() {
		var stock = Map.of("torch", 2, "coal", 4, "oak_log", 1);
		assertEquals(6, planner.crafts(stock, "torch", 18));
		assertEquals(Integer.MAX_VALUE, planner.crafts(stock, "torch", 19));
		assertEquals(0, planner.crafts(stock, "torch", 2));
	}

	@Test
	public void branchesCannotSpendTheSameLogTwice() {
		planner.add("crate", 1, List.of(List.of("chest"), List.of("stick")));
		assertEquals(Integer.MAX_VALUE, planner.crafts(Map.of("oak_log", 2), "crate", 1));
		assertEquals(6, planner.crafts(Map.of("oak_log", 3), "crate", 1));
	}

	@Test
	public void cyclicRecipesTerminateAndFailedAttemptsRestoreStock() {
		planner.add("ingot", 1, Collections.nCopies(9, List.of("nugget")));
		planner.add("nugget", 9, List.of(List.of("ingot")));
		assertEquals(Integer.MAX_VALUE, planner.crafts(Map.of("nugget", 8), "ingot", 1));
		planner.add("tool", 1, List.of(List.of("ingot"), List.of("gem")));
		planner.add("tool", 1, List.of(List.of("ingot"), List.of("stick")));
		assertEquals(2, planner.crafts(Map.of("nugget", 9, "stick", 1), "tool", 1));
	}

	@Test
	public void reservesPlanksAndUsesBambooForSticks() {
		planner.add("stick", 1, Collections.nCopies(2, List.of("bamboo")));
		planner.add("sword", 1, List.of(List.of("stick"), List.of("oak", "birch"), List.of("oak", "birch")));
		assertEquals(2, planner.crafts(Map.of("oak", 2, "bamboo", 2), "sword", 1));
		assertEquals(Integer.MAX_VALUE, planner.crafts(Map.of("oak", 2, "bamboo", 1), "sword", 1));
	}

	@Test
	public void prefersEnoughDyeFromOneBatch() {
		planner.add("blue", 1, List.of(List.of("lapis")));
		planner.add("pink", 2, List.of(List.of("red"), List.of("white")));
		planner.add("magenta", 3, List.of(List.of("blue"), List.of("red"), List.of("pink")));
		planner.add("magenta", 4, List.of(List.of("blue"), List.of("red"), List.of("red"), List.of("white")));
		assertEquals(2, planner.crafts(Map.of("lapis", 1, "white", 1, "red", 2), "magenta", 4));
	}

	@Test
	public void ironBlockAndLogsMakeHopper() {
		planner.add("iron", 9, List.of(List.of("iron_block")));
		planner.add("hopper", 1, List.of(List.of("chest"), List.of("iron"), List.of("iron"),
				List.of("iron"), List.of("iron"), List.of("iron")));
		assertEquals(5, planner.crafts(Map.of("iron_block", 1, "oak_log", 2), "hopper", 1));
		assertEquals(Integer.MAX_VALUE, planner.crafts(Map.of("iron", 4, "oak_log", 2), "hopper", 1));
	}

	@Test
	public void redstoneBlockSuppliesDustAndTorchesForRepeater() {
		planner.add("dust", 9, List.of(List.of("redstone_block")));
		planner.add("redstone_torch", 1, List.of(List.of("dust"), List.of("stick")));
		planner.add("repeater", 1, List.of(List.of("redstone_torch"), List.of("dust"),
				List.of("redstone_torch"), List.of("stone"), List.of("stone"), List.of("stone")));
		assertEquals(4, planner.crafts(Map.of("redstone_block", 1, "stick", 2, "stone", 3), "repeater", 1));
	}

	@Test
	public void directCraftsMatchesSingleStepAndIgnoresSmelting() {
		assertTrue(planner.hasCraftingRecipe("chest"));
		planner.add("iron", 1, List.of(List.of("raw_iron")), 200);
		assertFalse(planner.hasCraftingRecipe("iron"));
		assertEquals(Integer.MAX_VALUE, planner.directCrafts(Map.of("raw_iron", 1), "iron", 1));
		assertEquals(1, planner.directCrafts(Map.of("oak", 4, "birch", 4), "chest", 1));
		assertEquals(Integer.MAX_VALUE, planner.directCrafts(Map.of("oak_log", 2), "chest", 1));
		assertEquals(3, planner.crafts(Map.of("oak_log", 2), "chest", 1));
		assertEquals(0, planner.directCrafts(Map.of("oak", 4, "birch", 4), "chest", 0));
	}

	@Test
	public void directCraftsPicksSmallerBatchCountAcrossRecipes() {
		planner.add("bundle", 1, List.of(List.of("string")));
		planner.add("bundle", 4, Collections.nCopies(4, List.of("string")));
		assertEquals(1, planner.directCrafts(Map.of("string", 4), "bundle", 4));
	}
}
