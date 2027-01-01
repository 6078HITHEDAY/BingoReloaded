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

	@Test public void hudOnlyFlagsDoNotActivateRecipeHelpers() {
		assertTrue(Feature.activeHelpers(Set.of(Feature.EXPAND, Feature.GLOW)).isEmpty());
		assertEquals(Set.of(Feature.BORDERS), Feature.activeHelpers(Set.of(Feature.EXPAND, Feature.GLOW, Feature.BORDERS)));
	}

	@Test public void taskDetailsRequireMissingStepsOrSmelting() {
		assertFalse(Feature.showsTaskDetails(Set.of()));
		assertFalse(Feature.showsTaskDetails(Set.of(Feature.BORDERS, Feature.CHAT, Feature.PLANNER)));
		assertTrue(Feature.showsTaskDetails(Set.of(Feature.MISSING)));
		assertTrue(Feature.showsTaskDetails(Set.of(Feature.STEPS)));
		assertTrue(Feature.showsTaskDetails(Set.of(Feature.SMELTING)));
		assertTrue(Feature.showsTaskDetails(Set.of(Feature.BORDERS, Feature.STEPS)));
	}

	@Test public void compositeCapabilitiesRequireTheirPrerequisites() {
		assertFalse(Feature.canExpandFromHud(Set.of(Feature.EXPAND)));
		assertTrue(Feature.canExpandFromHud(Set.of(Feature.EXPAND, Feature.PLANNER)));
		assertTrue(Feature.canOpenPlanner(Set.of(Feature.PLANNER)));
		assertFalse(Feature.canOpenPlanner(Set.of(Feature.EXPAND)));
		assertTrue(Feature.highlightsSlots(Set.of(Feature.INVENTORY)));
		assertTrue(Feature.highlightsSlots(Set.of(Feature.CONTAINER)));
		assertFalse(Feature.highlightsSlots(Set.of(Feature.SHOPPING)));
		assertTrue(Feature.tracksShopping(Set.of(Feature.PLANNER)));
		assertTrue(Feature.tracksShopping(Set.of(Feature.SHOPPING)));
		assertTrue(Feature.tracksShopping(Set.of(Feature.INVENTORY)));
		assertFalse(Feature.tracksShopping(Set.of(Feature.BORDERS)));
		assertTrue(Feature.needsImmediateCraftCheck(Set.of(Feature.BORDERS)));
		assertTrue(Feature.needsImmediateCraftCheck(Set.of(Feature.CHAT)));
		assertFalse(Feature.needsImmediateCraftCheck(Set.of(Feature.PLANNER)));
	}
}
