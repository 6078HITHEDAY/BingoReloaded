package io.github.steaf23.bingoreloadedcompanion.client;

import io.github.steaf23.bingoreloadedcompanion.client.CraftingPlanner.Target;
import org.junit.Test;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertSame;

public class PlanningTest {
	private final CraftingPlanner<String> planner = new CraftingPlanner<>();

	private void recipe(String item, int output, String ingredient, int count) {
		planner.add(item, output, Collections.nCopies(count, List.of(ingredient)));
	}

	@Test public void sharedMaterialsAreSpentOnce() {
		recipe("bucket", 1, "iron", 3);
		recipe("shears", 1, "iron", 2);
		var stock = Map.of("iron", 3);
		var plan = planner.estimate(stock, List.of(new Target<>("bucket", 1), new Target<>("shears", 1)));
		assertEquals(Map.of("iron", 2), plan.missing());
		assertEquals(3, (int) stock.get("iron"));
	}

	@Test public void reservesFinishedTargetsBeforeUsingIngredients() {
		recipe("hopper", 1, "chest", 1);
		recipe("chest", 1, "plank", 8);
		var plan = planner.estimate(Map.of("chest", 1, "plank", 5),
				List.of(new Target<>("hopper", 1), new Target<>("chest", 1)));
		assertEquals(Map.of("plank", 3), plan.missing());
	}

	@Test public void leftoverPlanksAreSharedAcrossTargets() {
		recipe("plank", 4, "log", 1);
		recipe("sticks", 4, "plank", 2);
		recipe("plate", 1, "plank", 2);
		var plan = planner.estimate(Map.of(), List.of(new Target<>("sticks", 3), new Target<>("plate", 1)));
		assertEquals(Map.of("log", 1), plan.missing());
		assertEquals(3, plan.crafts());
	}

	@Test public void usesAvailableAlternativesAndPartialOutputs() {
		recipe("oak", 4, "log", 1);
		recipe("birch", 4, "birch_log", 1);
		planner.add("chest", 1, Collections.nCopies(8, List.of("oak", "birch")));
		var plan = planner.estimate(Map.of("chest", 1, "oak", 4, "birch_log", 1), List.of(new Target<>("chest", 2)));
		assertTrue(plan.missing().isEmpty());
		assertEquals(2, plan.crafts());
	}

	@Test public void avoidsReversibleStorageLoops() {
		recipe("iron", 9, "block", 1);
		recipe("block", 1, "iron", 9);
		recipe("iron", 1, "nugget", 9);
		recipe("nugget", 9, "iron", 1);
		var targets = List.of(new Target<>("iron", 3));
		assertEquals(Map.of("iron", 3), planner.estimate(Map.of(), targets).missing());
		assertTrue(planner.estimate(Map.of("block", 1), targets).missing().isEmpty());
		assertEquals(Map.of("iron", 9), planner.estimate(Map.of(), List.of(new Target<>("block", 1))).missing());
	}

	@Test public void recommendationChangesWithInventoryAndSharedCosts() {
		recipe("bucket", 1, "iron", 3);
		recipe("shears", 1, "iron", 2);
		var tasks = List.of("bucket", "shears", "done", "apple", "done", "apple", "other", "other", "other");
		for (int iron : List.of(0, 5)) {
			var best = LinePlanner.best(3, line -> {
				var items = line.stream().map(tasks::get).filter(item -> !item.equals("done")).toList();
				var targets = items.stream().map(item -> new Target<>(item, 1)).toList();
				return LinePlanner.effort(items.size(), 0, planner.estimate(Map.of("iron", iron), targets));
			});
			assertEquals(iron == 0 ? List.of(2, 4, 6) : List.of(0, 1, 2), best);
		}
	}

	@Test public void checksRowsColumnsAndBothDiagonals() {
		for (var wanted : List.of(List.of(3,4,5), List.of(1,4,7), List.of(0,4,8), List.of(2,4,6))) {
			assertEquals(wanted, LinePlanner.best(3, line -> line.stream().filter(i -> !wanted.contains(i)).count()));
		}
		assertEquals(List.of(0,1,2,3,4), LinePlanner.best(5, line -> 0));
		assertEquals(List.of(4,8,12,16,20), LinePlanner.best(5, line ->
				line.stream().filter(i -> !Set.of(4,8,12,16,20).contains(i)).count()));
	}

	@Test public void boatKeepsOakEvenWhenChestIsFirst() {
		planner.add("chest", 1, Collections.nCopies(8, List.of("oak", "birch")));
		recipe("boat", 1, "oak", 5);
		var targets = List.of(new Target<>("chest", 1), new Target<>("boat", 1));
		var stock = Map.of("oak", 5, "birch", 8);
		for (var order : List.of(targets, targets.reversed())) {
			var plan = planner.estimate(stock, order);
			assertTrue(plan.missing().isEmpty());
			assertEquals(2, plan.crafts());
			for (var step : plan.steps()) {
				assertEquals(step.output().equals("boat") ? Map.of("oak", 5) : Map.of("birch", 8), step.inputs());
			}
		}
	}

	@Test public void reservesOnlyRequiredBatchesAndReleasesSurplus() {
		planner.add("plate", 1, Collections.nCopies(2, List.of("oak", "birch")));
		recipe("slab", 6, "oak", 3);
		var plan = planner.estimate(Map.of("oak", 7, "birch", 1),
				List.of(new Target<>("plate", 1), new Target<>("slab", 4), new Target<>("slab", 3)));
		assertTrue(plan.missing().isEmpty());
		assertEquals(Map.of("oak", 1, "birch", 1), plan.steps().getFirst().inputs());
		assertEquals(3, plan.crafts());
	}

	@Test public void protectsSpecificInputsOfMixedRecipes() {
		planner.add("plate", 1, List.of(List.of("oak", "birch")));
		planner.add("mixed", 1, List.of(List.of("oak"), List.of("oak", "birch")));
		var plan = planner.estimate(Map.of("oak", 1, "birch", 2),
				List.of(new Target<>("plate", 1), new Target<>("mixed", 1)));
		assertTrue(plan.missing().isEmpty());
		assertEquals(Map.of("oak", 1, "birch", 1), plan.steps().getLast().inputs());
	}

	@Test public void identicalRequestsReuseOnlyTheCurrentInventory() {
		recipe("bucket", 1, "iron", 3);
		var stock = new java.util.HashMap<>(Map.of("iron", 1));
		var snapshot = planner.new Snapshot(stock, item -> 0);
		var targets = new java.util.ArrayList<>(List.of(new Target<>("bucket", 1)));
		var plan = snapshot.plan(targets);
		targets.clear();
		stock.put("iron", 3);
		targets.add(new Target<>("bucket", 1));
		assertSame(plan, snapshot.plan(targets));
		assertEquals(Map.of("iron", 2), plan.missing());
		var updated = planner.new Snapshot(stock, item -> 0);
		assertTrue(updated.plan(targets).missing().isEmpty());
	}

	@Test public void cacheKeysIncludeAmountsAndFuelIsSpecificToSnapshot() {
		planner.add("glass", 1, List.of(List.of("sand")), 200);
		var stock = Map.of("sand", 1, "coal", 1);
		var cold = planner.new Snapshot(stock, item -> 0);
		var hot = planner.new Snapshot(stock, item -> item.equals("coal") ? 1600 : 0);
		var one = List.of(new Target<>("glass", 1));
		assertEquals(200, cold.plan(one).fuelShortfall());
		assertEquals(0, hot.plan(one).fuelShortfall());
		assertEquals(Map.of("sand", 1), hot.plan(List.of(new Target<>("glass", 2))).missing());
	}
}
