package io.github.steaf23.bingoreloadedcompanion.client.config;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

import static org.junit.Assert.*;

public class FeatureTest {
	@Rule public TemporaryFolder folder = new TemporaryFolder();

	private Path file() {
		return folder.getRoot().toPath().resolve("features.json");
	}

	@Test public void firstRunLeavesEveryHelperOff() throws IOException {
		assertTrue(Feature.load(file()).isEmpty());
		String saved = Files.readString(file());
		for (var feature : Feature.values()) {
			assertTrue(saved.contains("\"" + feature.key() + "\": false"));
		}
		assertTrue(Feature.load(file()).isEmpty());
	}

	@Test public void eachFeatureCanBeEnabledAloneAndReset() throws IOException {
		for (var feature : Feature.values()) {
			Feature.save(file(), Set.of(feature));
			assertEquals(Set.of(feature), Feature.load(file()));
		}
		Feature.save(file(), Set.of());
		assertTrue(Feature.load(file()).isEmpty());
	}

	@Test public void missingAndNonBooleanFlagsAreNotEnabled() throws IOException {
		Files.writeString(file(), """
				{"inventory": true, "line": "true", "steps": null, "future": true, "planner": 1}
				""");
		assertEquals(Set.of(Feature.INVENTORY), Feature.load(file()));
	}

	@Test public void rejectsBadRootWithoutOverwritingIt() throws IOException {
		Files.writeString(file(), "[]");
		assertThrows(IOException.class, () -> Feature.load(file()));
		assertEquals("[]", Files.readString(file()));
	}

	@Test public void oldSettingsKeepNewHudOptionsOffUntilExplicitlyAdded() throws IOException {
		Files.writeString(file(), """
				{"planner": true, "chat": true}
				""");
		assertEquals(Set.of(Feature.PLANNER, Feature.CHAT), Feature.load(file()));
		Files.writeString(file(), """
				{"planner": true, "chat": true, "expand": true, "glow": true}
				""");
		assertEquals(Set.of(Feature.PLANNER, Feature.CHAT, Feature.EXPAND, Feature.GLOW), Feature.load(file()));
	}
}
