package io.github.steaf23.bingoreloadedcompanion.client;

import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.ToIntFunction;

final class IngredientMatcher {
	private IngredientMatcher() {}

	// Each bit represents one occupied recipe slot. A stack may fit several slots,
	// but each individual item may be spent only once.
	static <S, C> boolean fits(List<S> stacks, List<C> slots, int crafts,
			BiPredicate<C, S> accepts, ToIntFunction<S> amount) {
		if (slots.isEmpty() || slots.size() > 9 || crafts < 1) return false;
		int all = (1 << slots.size()) - 1;
		int[] supply = new int[all + 1];
		int total = 0;
		for (S stack : stacks) {
			int mask = 0;
			for (int i = 0; i < slots.size(); i++) {
				if (accepts.test(slots.get(i), stack)) mask |= 1 << i;
			}
			if (mask != 0) {
				int count = amount.applyAsInt(stack);
				supply[mask] += count;
				total += count;
			}
		}
		if (total < slots.size() * crafts) return false;

		// Subset sums give the supply usable only outside a given set of slots.
		// Hall's condition must hold for every set (at most 511 per recipe).
		for (int bit = 1; bit <= all; bit <<= 1) {
			for (int mask = 1; mask <= all; mask++) {
				if ((mask & bit) != 0) supply[mask] += supply[mask ^ bit];
			}
		}
		for (int mask = 1; mask <= all; mask++) {
			if (total - supply[all ^ mask] < Integer.bitCount(mask) * crafts) return false;
		}
		return true;
	}
}
