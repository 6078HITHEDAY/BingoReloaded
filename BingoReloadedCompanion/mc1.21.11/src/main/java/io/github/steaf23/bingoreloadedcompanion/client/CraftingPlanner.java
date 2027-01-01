package io.github.steaf23.bingoreloadedcompanion.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToIntFunction;

/** Plans on a private inventory. Only ordinary material choices can be simulated by counts. */
final class CraftingPlanner<T> {
	private record Recipe<T>(int output, List<List<T>> slots, int ticks, boolean stockOnly) {}
	private final Map<T, List<Recipe<T>>> recipes = new HashMap<>();

	void add(T type, int output, List<List<T>> slots) {
		add(type, output, slots, 0);
	}

	void add(T type, int output, List<List<T>> slots, int ticks) {
		add(type, output, slots, ticks, false);
	}

	void add(T type, int output, List<List<T>> slots, int ticks, boolean stockOnly) {
		if (output < 1 || slots.isEmpty() || slots.stream().anyMatch(List::isEmpty)) return;
		// Reserve specific ingredients before flexible ones (e.g. oak before any plank).
		var ordered = slots.stream().sorted(Comparator.comparingInt(List::size)).toList();
		var options = recipes.computeIfAbsent(type, key -> new ArrayList<>());
		options.add(new Recipe<>(output, ordered, ticks, stockOnly));
		// A smaller batch can otherwise exhaust the ingredients for a larger one.
		options.sort(Comparator.comparingInt(Recipe<T>::output).reversed());
	}

	void clear() {
		recipes.clear();
	}

	boolean hasCraftingRecipe(T target) {
		for (var recipe : recipes.getOrDefault(target, List.of())) {
			if (recipe.ticks() == 0) return true;
		}
		return false;
	}

	int directCrafts(Map<T, Integer> inventory, T target, int missing) {
		if (missing <= 0) return 0;
		int best = Integer.MAX_VALUE;
		var available = List.copyOf(inventory.keySet());
		for (var recipe : recipes.getOrDefault(target, List.of())) {
			if (recipe.ticks() > 0) continue;
			int batches = Math.ceilDiv(missing, recipe.output());
			if (batches < best && IngredientMatcher.fits(available, recipe.slots(), batches, List::contains, inventory::get)) {
				best = batches;
			}
		}
		return best;
	}

	int crafts(Map<T, Integer> inventory, T target, int required) {
		var search = new Search(inventory);
		return search.take(List.of(target), required) ? search.crafts : Integer.MAX_VALUE;
	}

	record Target<T>(T item, int amount) {}
	record Step<T>(Map<T, Integer> inputs, T output, int amount, int ticks) {}
	// Immutable tail shared across speculative branches, including their rollback.
	private record Trace<T>(Step<T> step, Trace<T> previous) {}

	record Plan<T>(Map<T, Integer> missing, int crafts, List<Step<T>> steps, int heat, int fuelShortfall) {
		long cost() {
			return missing.values().stream().mapToLong(Integer::longValue).sum();
		}
	}

	// A cache belongs to exactly one inventory, recipe index and fuel table.
	// Target order matters for material allocation. Never key by mutable selections.
	final class Snapshot {
		private final Map<T, Integer> inventory;
		private final ToIntFunction<T> burnTime;
		private final Map<List<Target<T>>, Plan<T>> plans = new HashMap<>();

		Snapshot(Map<T, Integer> inventory, ToIntFunction<T> burnTime) {
			this.inventory = Map.copyOf(inventory);
			this.burnTime = burnTime;
		}

		Plan<T> plan(List<Target<T>> targets) {
			var key = List.copyOf(targets);
			var cached = plans.get(key);
			if (cached != null) return cached;
			var result = estimate(inventory, key, burnTime);
			// Bound the number of custom selections retained between inventory changes.
			if (plans.size() >= 64) plans.clear();
			plans.put(key, result);
			return result;
		}
	}

	// Reserve finished targets first. All selected cells share stock and batch leftovers.
	Plan<T> estimate(Map<T, Integer> inventory, List<Target<T>> targets) {
		return estimate(inventory, targets, item -> 0);
	}

	Plan<T> estimate(Map<T, Integer> inventory, List<Target<T>> targets, ToIntFunction<T> burnTime) {
		var state = new Ledger(inventory);
		var pending = new LinkedHashMap<T, Integer>();
		for (var target : targets) {
			int left = state.reserve(List.of(target.item()), target.amount());
			if (left > 0) pending.merge(target.item(), left, Integer::sum);
		}
		var reserved = pending.size() > 1 ? reserveSpecific(state, pending) : Map.<T, Map<T, Integer>>of();
		var estimate = new Estimate();
		for (var target : pending.entrySet()) {
			var held = reserved.get(target.getKey());
			if (held != null) {
				for (var entry : held.entrySet()) state.stock.merge(entry.getKey(), entry.getValue(), Integer::sum);
			}
			state = estimate.target(state, target.getKey(), target.getValue());
		}
		var steps = new ArrayList<Step<T>>();
		for (var node = state.trace; node != null; node = node.previous()) {
			steps.add(node.step());
			// A newly produced type had its original stock exhausted by supply().
			if (state.heat > 0) state.stock.remove(node.step().output());
		}
		int shortfall = state.heat;
		// Only unused inventory is safe to count as fuel. Never burn planned outputs.
		for (var entry : state.stock.entrySet()) {
			if (shortfall <= 0) break;
			int unused = Math.min(entry.getValue(), inventory.getOrDefault(entry.getKey(), 0));
			if (unused > 0) shortfall -= unused * burnTime.applyAsInt(entry.getKey());
		}
		return new Plan<>(Map.copyOf(state.missing), state.crafts, List.copyOf(steps.reversed()),
				state.heat, Math.max(0, shortfall));
	}

	// Protect mandatory inputs before any target can spend them on a flexible slot.
	// Don't commit stock to a particular recipe when the output has alternatives.
	private Map<T, Map<T, Integer>> reserveSpecific(Ledger state, Map<T, Integer> pending) {
		var reserved = new HashMap<T, Map<T, Integer>>();
		for (var target : pending.entrySet()) {
			var options = recipes.get(target.getKey());
			if (options == null || options.size() != 1) continue;
			var recipe = options.getFirst();
			int batches = Math.ceilDiv(target.getValue(), recipe.output());
			for (var slot : recipe.slots()) {
				if (slot.size() != 1) break; // slots sorted by number of choices
				int held = batches - state.reserve(slot, batches);
				if (held > 0) reserved.computeIfAbsent(target.getKey(), key -> new HashMap<>())
						.merge(slot.getFirst(), held, Integer::sum);
			}
		}
		return reserved;
	}

	private class Ledger {
		Map<T, Integer> stock;
		Map<T, Integer> missing = new HashMap<>();
		int crafts;
		long cost;
		Trace<T> trace;
		int heat;
		T taken;

		Ledger(Map<T, Integer> inventory) {
			stock = new HashMap<>(inventory);
		}

		Ledger(Ledger before) {
			this(before.stock);
			missing.putAll(before.missing);
			crafts = before.crafts;
			cost = before.cost;
			trace = before.trace;
			heat = before.heat;
		}

		boolean hasAny(List<T> choices) {
			for (T type : choices) if (stock.getOrDefault(type, 0) > 0) return true;
			return false;
		}

		int reserve(List<T> choices, int count) {
			for (T type : choices) {
				int available = stock.getOrDefault(type, 0);
				if (available == 0) continue;
				int used = Math.min(count, available);
				taken = type;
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
		private int budget;

		Ledger target(Ledger state, T type, int count) {
			budget = 512;
			return supply(state, List.of(type), count);
		}

		Ledger supply(Ledger state, List<T> choices, int count) {
			count = state.reserve(choices, count);
			while (count > 0) {
				Ledger best = null;
				int produced = 0;
				outer: for (T item : choices) {
					if (path.size() >= 8 || budget <= 0) break;
					if (!path.add(item)) continue;
					recipesForItem: for (var recipe : recipes.getOrDefault(item, List.of())) {
						if (--budget < 0) break;
						if (recipe.stockOnly() && !state.hasAny(recipe.slots().getFirst())) continue;
						// Reject impossible cycles before copying inventory and constructing a trace.
						if (blocked(state, recipe)) continue;
						var trial = new Ledger(state);
						var inputs = new LinkedHashMap<T, Integer>();
						var needed = new ArrayList<List<T>>();
						for (var slot : recipe.slots()) {
							if (trial.reserve(slot, 1) == 0) inputs.merge(trial.taken, 1, Integer::sum);
							else if (path.containsAll(slot)) continue recipesForItem;
							else needed.add(slot);
						}

						for (var slot : needed) {
							trial = supply(trial, slot, 1);
							inputs.merge(trial.taken, 1, Integer::sum);
						}
						if (trial.cost > state.cost && needed.size() == recipe.slots().size() && reversible(item, recipe)) continue;
						trial.crafts++;
						trial.heat += recipe.ticks();
						if (best == null || trial.cost < best.cost ||
								(trial.cost == best.cost && (trial.heat < best.heat ||
										(trial.heat == best.heat && trial.crafts < best.crafts)))) {
							trial.taken = item;
							trial.trace = new Trace<>(new Step<>(inputs, item, recipe.output(), recipe.ticks()), trial.trace);
							best = trial;
							produced = recipe.output();
							if (produced > count) trial.stock.merge(item, produced - count, Integer::sum);
							if (best.cost == state.cost && best.heat == state.heat && best.crafts == state.crafts + 1) break;
						}
					}
					path.remove(item);
					if (best != null && best.cost == state.cost && best.heat == state.heat) break outer;
				}
				if (best == null) {
					state.taken = choices.getFirst();
					state.missing.merge(state.taken, count, Integer::sum);
					state.cost += count;
					break;
				}
				state = best;
				count -= produced;
			}
			return state;
		}

		private boolean blocked(Ledger state, Recipe<T> recipe) {
			for (var slot : recipe.slots()) {
				if (slot.size() > path.size() || !path.containsAll(slot)) continue;
				if (!state.hasAny(slot)) return true;
			}
			return false;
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
					if (recipe.ticks() > 0) continue;
					if (recipe.slots().size() == 1 && path.containsAll(recipe.slots().getFirst())
							&& !hasAny(recipe.slots().getFirst())) continue;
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
