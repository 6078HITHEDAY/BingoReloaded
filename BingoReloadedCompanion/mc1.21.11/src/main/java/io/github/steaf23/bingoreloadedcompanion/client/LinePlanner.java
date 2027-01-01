package io.github.steaf23.bingoreloadedcompanion.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToLongFunction;
import java.util.stream.IntStream;

final class LinePlanner {
	private static final List<List<Integer>> SMALL = lines(3);
	private static final List<List<Integer>> STANDARD = lines(5);

	private LinePlanner() {}

	// Heuristic units: unfinished item, unpriced objective, material deficit, craft.
	static long effort(int remaining, int unknown, CraftingPlanner.Plan<?> plan) {
		return remaining + 32L * unknown + 4 * plan.cost() + plan.crafts();
	}

	// Row-major order gives stable ties: rows, columns, then diagonals.
	static List<Integer> best(int size, ToLongFunction<List<Integer>> score) {
		List<Integer> best = List.of();
		long minimum = Long.MAX_VALUE;
		var candidates = size == 3 ? SMALL : size == 5 ? STANDARD : lines(size);
		for (var line : candidates) {
			long cost = score.applyAsLong(line);
			if (cost < minimum) {
				minimum = cost;
				best = line;
			}
		}
		return best;
	}

	private static List<List<Integer>> lines(int size) {
		var lines = new ArrayList<List<Integer>>();
		for (int i = 0; i < 2 * size + 2; i++) {
			int start = i < size ? i * size : i < 2 * size ? i - size : i == 2 * size ? 0 : size - 1;
			int step = i < size ? 1 : i < 2 * size ? size : i == 2 * size ? size + 1 : size - 1;
			lines.add(IntStream.range(0, size).mapToObj(n -> start + n * step).toList());
		}
		return List.copyOf(lines);
	}
}
