package io.github.steaf23.bingoreloadedcompanion.client.hud;

import io.github.steaf23.bingoreloadedcompanion.card.BingoCard;
import io.github.steaf23.bingoreloadedcompanion.card.Task;
import net.minecraft.resources.Identifier;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;

public class CompletionGlowTest {
	private final CompletionGlow glow = new CompletionGlow();
	private final BingoCard pending = card(1, false);
	private final BingoCard done = card(1, true);

	private BingoCard card(int amount, boolean completed) {
		var state = completed ? new Task.TaskCompletion(true, "Alice", "Blue", 1) : Task.TaskCompletion.INCOMPLETE;
		return new BingoCard(null, 1, List.of(new Task(state, Identifier.parse("test:collect"), null, amount)));
	}

	@Test public void replacementAndResetCancelTheOldTimer() {
		glow.setEnabled(true);
		glow.update(null, done, 10);
		assertEquals(0, glow.alpha(0, 10));
		glow.update(done, pending, 20);
		glow.update(pending, done, 30);
		assertEquals(255, glow.alpha(0, 30));
		glow.update(done, card(2, true), 40);
		assertEquals(0, glow.alpha(0, 40));
		glow.update(card(2, true), pending, 50);
		glow.update(pending, done, 60);
		glow.update(done, pending, 70);
		assertEquals(0, glow.alpha(0, 70));
	}

	@Test public void repeatedSyncDoesNotRestartAndDisablingClears() {
		glow.update(pending, done, 0);
		assertEquals(0, glow.alpha(0, 0));
		glow.setEnabled(true);
		glow.update(pending, done, 100);
		glow.update(done, done, 300);
		assertEquals(127, glow.alpha(0, 550));
		assertEquals(0, glow.alpha(0, 1000));
		glow.update(done, pending, 1100);
		glow.update(pending, done, 1200);
		glow.setEnabled(false);
		glow.setEnabled(true);
		assertEquals(0, glow.alpha(0, 1201));
	}
}
