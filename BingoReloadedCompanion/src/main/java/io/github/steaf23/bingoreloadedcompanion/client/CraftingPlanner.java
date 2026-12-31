package io.github.steaf23.bingoreloadedcompanion.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Plans on a private inventory. Only ordinary material choices can be simulated by counts. */
final class CraftingPlanner<T> {
	private record Recipe<T>(int output, List<List<T>> slots) {}
	private final Map<T, List<Recipe<T>>> recipes = new HashMap<>();

	void add(T type, int output, List<List<T>> slots) {
		if (output < 1 || slots.isEmpty() || slots.stream().anyMatch(List::isEmpty)) return;
		// Reserve specific ingredients before flexible ones (e.g. oak before any plank).
		var ordered = slots.stream().sorted(Comparator.comparingInt(List::size)).toList();
		var options = recipes.computeIfAbsent(type, key -> new ArrayList<>());
		options.add(new Recipe<>(output, ordered));
		// A smaller batch can otherwise exhaust the ingredients for a larger one.
		options.sort(Comparator.comparingInt(Recipe<T>::output).reversed());
	}

	void clear() {
		recipes.clear();
	}

	int crafts(Map<T, Integer> inventory, T target, int required) {
		var search = new Search(inventory);
		return search.take(List.of(target), required) ? search.crafts : Integer.MAX_VALUE;
	}

	private final class Search {
		private final Set<T> path = new HashSet<>();
		private Map<T, Integer> stock;
		private int crafts;
		// Bound work on the server thread even with cyclic or heavily branching data packs.
		private int remaining = 4096;

		Search(Map<T, Integer> inventory) {
			stock = new HashMap<>(inventory);
		}

		int reserve(List<T> choices, int count) {
			for (T type : choices) {
				int available = stock.getOrDefault(type, 0);
				if (available == 0) continue;
				int used = Math.min(count, available);
				stock.put(type, available - used);
				count -= used;
				if (count == 0) break;
			}
			return count;
		}

		boolean take(List<T> choices, int count) {
			count = reserve(choices, count);
			while (count > 0) {
				int produced = makeOneBatch(choices, count);
				if (produced == 0) return false;
				count -= produced;
			}
			return true;
		}

		private boolean supply(Recipe<T> recipe) {
			// Reserve every available ingredient before making the missing ones.
			// For example, a sword needs its planks even if sticks can be made from bamboo.
			List<List<T>> missing = new ArrayList<>();
			for (var slot : recipe.slots()) {
				if (reserve(slot, 1) != 0) missing.add(slot);
			}
			for (var slot : missing) {
				if (!take(slot, 1)) return false;
			}
			return true;
		}

		private int makeOneBatch(List<T> choices, int needed) {
			if (path.size() >= 8) return 0;
			for (T type : choices) {
				if (--remaining < 0) return 0;
				var options = recipes.get(type);
				if (options == null || !path.add(type)) continue;
				for (var recipe : options) {
					var before = stock;
					int previousCrafts = crafts;
					stock = new HashMap<>(before);
					if (supply(recipe)) {
						path.remove(type);
						crafts++;
						int used = Math.min(needed, recipe.output());
						if (recipe.output() > used) stock.merge(type, recipe.output() - used, Integer::sum);
						return used;
					}
					stock = before;
					crafts = previousCrafts;
					if (remaining < 0) break;
				}
				path.remove(type);
			}
			return 0;
		}
	}
}
