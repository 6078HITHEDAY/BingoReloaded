package io.github.steaf23.bingoreloadedcompanion.client.config;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

public enum Feature {
	BORDERS, CHAT, MISSING, STEPS, PLANNER, LINE, INVENTORY, CONTAINER, SHOPPING, SMELTING, EXPAND, GLOW;

	public String key() {
		return name().toLowerCase(Locale.ROOT);
	}

	public static Set<Feature> activeHelpers(Set<Feature> enabled) {
		var helpers = EnumSet.noneOf(Feature.class);
		helpers.addAll(enabled);
		helpers.remove(EXPAND);
		helpers.remove(GLOW);
		return Set.copyOf(helpers);
	}

	public static boolean canOpenPlanner(Set<Feature> enabled) {
		return enabled.contains(PLANNER);
	}

	public static boolean canExpandFromHud(Set<Feature> enabled) {
		return enabled.contains(PLANNER) && enabled.contains(EXPAND);
	}

	public static boolean tracksShopping(Set<Feature> enabled) {
		return enabled.contains(PLANNER) || enabled.contains(SHOPPING) || highlightsSlots(enabled);
	}

	public static boolean highlightsSlots(Set<Feature> enabled) {
		return enabled.contains(INVENTORY) || enabled.contains(CONTAINER);
	}

	public static boolean showsTaskDetails(Set<Feature> enabled) {
		return enabled.contains(MISSING) || enabled.contains(STEPS) || enabled.contains(SMELTING);
	}

	public static boolean needsImmediateCraftCheck(Set<Feature> enabled) {
		return enabled.contains(BORDERS) || enabled.contains(CHAT);
	}

	public static Set<Feature> load(Path file) throws IOException {
		if (!Files.exists(file)) {
			save(file, Set.of());
			return Set.of();
		}
		var json = JsonParser.parseString(Files.readString(file));
		if (!json.isJsonObject()) throw new IOException("Expected feature settings object");
		var enabled = EnumSet.noneOf(Feature.class);
		for (var feature : values()) {
			var flag = json.getAsJsonObject().get(feature.key());
			if (flag != null && flag.isJsonPrimitive() && flag.getAsJsonPrimitive().isBoolean()
					&& flag.getAsBoolean()) enabled.add(feature);
		}
		return Set.copyOf(enabled);
	}

	public static void save(Path file, Set<Feature> enabled) throws IOException {
		var json = new JsonObject();
		for (var feature : values()) json.addProperty(feature.key(), enabled.contains(feature));
		var temp = Files.createTempFile(file.getParent(), "bingo-features", ".tmp");
		try {
			Files.writeString(temp, new GsonBuilder().setPrettyPrinting().create().toJson(json) + "\n");
			Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
		} finally {
			Files.deleteIfExists(temp);
		}
	}
}
