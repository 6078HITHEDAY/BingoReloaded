package io.github.steaf23.bingoreloadedcompanion.client.hud;

import io.github.steaf23.bingoreloadedcompanion.card.BingoCard;
import org.jetbrains.annotations.Nullable;

final class CompletionGlow {
	private static final int DURATION = 900;
	private boolean enabled;
	private long[] until = new long[0];

	void setEnabled(boolean enabled) {
		this.enabled = enabled;
		if (!enabled) until = new long[0];
	}

	void update(@Nullable BingoCard previous, @Nullable BingoCard current, long now) {
		if (!enabled) return;
		if (current == null || previous == null || current.size() != previous.size() || current.mode() != previous.mode()) {
			until = new long[0];
			return;
		}
		if (until.length == 0) until = new long[current.tasks().size()];
		for (int i = 0; i < until.length; i++) {
			var old = previous.tasks().get(i);
			var next = current.tasks().get(i);
			if (!next.completion().completed() || !old.sameObjective(next)) until[i] = 0;
			else if (!old.completion().completed()) until[i] = now + DURATION;
		}
	}

	int alpha(int index, long now) {
		if (until.length == 0 || until[index] <= now) return 0;
		return (int) Math.clamp((until[index] - now) * 255 / DURATION, 0, 255);
	}
}
