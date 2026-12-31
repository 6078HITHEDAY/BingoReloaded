package io.github.steaf23.bingoreloadedcompanion.card;

import java.util.List;

public record BingoCard(BingoGamemode mode, int size, List<Task> tasks) {
	public boolean hasValidGrid() {
		return size > 0 && (long) size * size == tasks.size();
	}
}
