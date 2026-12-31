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

	record Target<T>(T item, int amount) {}
	record Plan<T>(Map<T, Integer> missing, int crafts) {
		long cost() {
			return missing.values().stream().mapToLong(Integer::longValue).sum();
		}
	}

	// Reserve finished targets first. All selected cells share stock and batch leftovers.
	Plan<T> estimate(Map<T, Integer> inventory, List<Target<T>> targets) {
		var state = new Ledger(inventory);
		var pending = new ArrayList<Target<T>>();
		for (var target : targets) {
			int left = state.reserve(List.of(target.item()), target.amount());
			if (left > 0) pending.add(new Target<>(target.item(), left));
		}
		for (var target : pending) {
			state = new Estimate().supply(state, List.of(target.item()), target.amount());
		}
		return new Plan<>(Map.copyOf(state.missing), state.crafts);
	}

	private class Ledger {
		Map<T, Integer> stock;
		Map<T, Integer> missing = new HashMap<>();
		int crafts;
		long cost;

		Ledger(Map<T, Integer> inventory) {
			stock = new HashMap<>(inventory);
		}

		Ledger(Ledger before) {
			this(before.stock);
			missing.putAll(before.missing);
			crafts = before.crafts;
			cost = before.cost;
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

	}

	// Try alternatives on isolated ledgers. A missing item is a shopping suggestion,
	// never evidence for the existing green/amber craftability indicators.
	private final class Estimate {
		private final Set<T> path = new HashSet<>();
		private int budget = 512;

		Ledger supply(Ledger state, List<T> choices, int count) {
			count = state.reserve(choices, count);
			while (count > 0) {
				Ledger best = null;
				int produced = 0;
				outer: for (T item : choices) {
					if (path.size() >= 8 || budget <= 0) break;
					if (!path.add(item)) continue;
					for (var recipe : recipes.getOrDefault(item, List.of())) {
						if (--budget < 0) break;
						var trial = new Ledger(state);
						var needed = new ArrayList<List<T>>();
						for (var slot : recipe.slots()) {
							if (trial.reserve(slot, 1) > 0) needed.add(slot);
						}
						// Avoid chasing reversible storage recipes (ingot -> block -> ingot).
						if (needed.stream().anyMatch(slot -> slot.stream().allMatch(path::contains))) continue;
						for (var slot : needed) trial = supply(trial, slot, 1);
						if (trial.cost > state.cost && needed.size() == recipe.slots().size() && reversible(item, recipe)) continue;
						trial.crafts++;
						if (best == null || trial.cost < best.cost ||
								(trial.cost == best.cost && trial.crafts < best.crafts)) {
							best = trial;
							produced = recipe.output();
							if (produced > count) trial.stock.merge(item, produced - count, Integer::sum);
						}
					}
					path.remove(item);
					if (best != null && best.cost == state.cost) break outer;
				}
				if (best == null) {
					state.missing.merge(choices.getFirst(), count, Integer::sum);
					state.cost += count;
					break;
				}
				state = best;
				count -= produced;
			}
			return state;
		}

		private boolean reversible(T item, Recipe<T> recipe) {
			// Expand storage blocks into ingots, but avoid recommending a pile of
			// nuggets when the ingot also has a block unpacking recipe.
			if (recipe.slots().size() > 1 && recipes.get(item).stream().noneMatch(r -> r.output() > 1)) return false;
			if (recipe.slots().getFirst().size() != 1 || recipe.slots().stream().distinct().count() != 1) return false;
			var source = recipe.slots().getFirst().getFirst();
			return recipes.getOrDefault(source, List.of()).stream().anyMatch(reverse ->
					reverse.slots().stream().allMatch(slot -> slot.contains(item)));
		}
	}

	private final class Search extends Ledger {
		private final Set<T> path = new HashSet<>();
		// Bound work on the server thread even with cyclic or heavily branching data packs.
		private int remaining = 4096;

		Search(Map<T, Integer> inventory) {
			super(inventory);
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
