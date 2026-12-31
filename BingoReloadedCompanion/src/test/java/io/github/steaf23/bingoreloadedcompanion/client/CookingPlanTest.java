package io.github.steaf23.bingoreloadedcompanion.client;

import io.github.steaf23.bingoreloadedcompanion.client.CraftingPlanner.Target;
import org.junit.Test;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.*;

public class CookingPlanTest {
	private final CraftingPlanner<String> planner = new CraftingPlanner<>();

	private CraftingPlanner.Plan<String> bucket(Map<String, Integer> stock) {
		planner.add("iron", 1, List.of(List.of("raw")), 200);
		planner.add("bucket", 1, Collections.nCopies(3, List.of("iron")));
		return planner.estimate(stock, List.of(new Target<>("bucket", 1)), item -> item.equals("coal") ? 1600 : 0);
	}

	@Test public void smeltingPrecedesCraftingAndSharesFuel() {
		var stock = Map.of("raw", 3, "coal", 1);
		var plan = bucket(stock);
		assertTrue(plan.missing().isEmpty());
		assertEquals(600, plan.heat());
		assertEquals(0, plan.fuelShortfall());
		assertEquals(4, plan.steps().size());
		assertEquals(Map.of("raw", 1), plan.steps().getFirst().inputs());
		assertEquals(Map.of("iron", 3), plan.steps().getLast().inputs());
		assertEquals("bucket", plan.steps().getLast().output());
		assertEquals(Integer.MAX_VALUE, planner.crafts(stock, "bucket", 1));
	}

	@Test public void partialStockAndMissingFuel() {
		var plan = bucket(Map.of("iron", 1, "raw", 1));
		assertEquals(Map.of("raw", 1), plan.missing());
		assertEquals(400, plan.fuelShortfall());
	}

	@Test public void fuelCannotAlsoBeATargetOrIngredient() {
		planner.add("charcoal", 1, List.of(List.of("log")), 200);
		var plan = planner.estimate(Map.of("log", 2), List.of(new Target<>("charcoal", 1),
				new Target<>("log", 1)), item -> 300);
		assertEquals(200, plan.fuelShortfall());
	}

	@Test public void discardedBranchesLeaveNoStepsOrHeat() {
		planner.add("stone", 1, List.of(List.of("cobble")), 200);
		planner.add("stone", 1, List.of(List.of("brick")));
		var plan = planner.estimate(Map.of("brick", 1), List.of(new Target<>("stone", 1)));
		assertEquals(0, plan.heat());
		assertEquals(1, plan.steps().size());
		assertEquals(Map.of("brick", 1), plan.steps().getFirst().inputs());
	}

	@Test public void recordsActualTagChoiceAndBatchYield() {
		planner.add("plank", 4, List.of(List.of("oak", "birch")));
		planner.add("stick", 4, Collections.nCopies(2, List.of("plank")));
		var plan = planner.estimate(Map.of("birch", 1), List.of(new Target<>("stick", 8)));
		assertEquals(3, plan.steps().size());
		assertEquals(Map.of("birch", 1), plan.steps().getFirst().inputs());
		assertEquals(4, plan.steps().getFirst().amount());
		assertEquals(Map.of("plank", 2), plan.steps().getLast().inputs());
	}

	@Test public void prefersCraftingOverSmeltingWhenBothAreAvailable() {
		planner.add("iron", 1, List.of(List.of("raw")), 200);
		planner.add("iron", 9, List.of(List.of("block")));
		var plan = planner.estimate(Map.of("block", 1, "raw", 1), List.of(new Target<>("iron", 1)));
		assertEquals(0, plan.heat());
		assertEquals(Map.of("block", 1), plan.steps().getFirst().inputs());
	}

	@Test public void batchLeftoversDoNotRestoreConsumedFuel() {
		planner.add("plank", 4, List.of(List.of("log")));
		planner.add("glass", 1, List.of(List.of("sand")), 200);
		var plan = planner.estimate(Map.of("plank", 1, "log", 1, "sand", 1),
				List.of(new Target<>("plank", 2), new Target<>("glass", 1)), item -> 300);
		assertEquals(200, plan.fuelShortfall());
	}

	@Test public void silkTouchOreIsOptional() {
		planner.add("diamond", 1, List.of(List.of("ore")), 200, true);
		var targets = List.of(new Target<>("diamond", 2));
		var plan = planner.estimate(Map.of("ore", 1), targets);
		assertEquals(Map.of("diamond", 1), plan.missing());
		assertEquals(200, plan.heat());
	}
}
