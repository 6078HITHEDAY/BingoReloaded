package io.github.steaf23.bingoreloadedcompanion.client;

import io.github.steaf23.bingoreloadedcompanion.client.CraftingPlanner.Target;
import org.junit.Test;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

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
}
