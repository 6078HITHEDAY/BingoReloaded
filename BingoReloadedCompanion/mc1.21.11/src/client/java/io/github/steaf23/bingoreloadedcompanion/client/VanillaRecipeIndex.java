package io.github.steaf23.bingoreloadedcompanion.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;
import net.minecraft.client.Minecraft;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Util;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.BlastingRecipe;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmokingRecipe;
import org.jetbrains.annotations.Nullable;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

final class VanillaRecipeIndex {
	record FastCook(Item station, int ticks) {}
	private record Conversion(Item input, Item output) {}

	private final CraftingPlanner<Item> planner = new CraftingPlanner<>();
	private final Map<Conversion, FastCook> fastCooking = new HashMap<>();
	private final Map<Item, Integer> fuels = new HashMap<>();
	private CompletableFuture<ArrayDeque<JsonObject>> loading;

	boolean ensureLoaded(Minecraft client, boolean includeSmelting) {
		if (loading == null) {
			if (includeSmelting) loadFuels(client);
			loading = CompletableFuture.supplyAsync(() -> readVanillaRecipes(includeSmelting), Util.ioPool())
					.exceptionally(error -> {
						LogUtils.getLogger().warn("Could not load local crafting recipes", error);
						return new ArrayDeque<>();
					});
		}
		if (!loading.isDone()) return false;

		var pending = loading.join();
		if (!pending.isEmpty()) {
			var ops = client.level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
			for (int i = 0; i < 48 && !pending.isEmpty(); i++) {
				Recipe.CODEC.parse(ops, pending.remove()).result()
						.ifPresent(recipe -> index(recipe, client.level.registryAccess()));
			}
			if (!pending.isEmpty()) return false;
		}
		return true;
	}

	CraftingPlanner<Item> planner() {
		return planner;
	}

	int fuelBurnTime(Item item) {
		return fuels.getOrDefault(item, 0);
	}

	int coalBurnTime() {
		return fuels.getOrDefault(Items.COAL, 1600);
	}

	Set<Item> fuelItems() {
		return fuels.keySet();
	}

	@Nullable FastCook fastCook(Item input, Item output) {
		return fastCooking.get(new Conversion(input, output));
	}

	void clear() {
		if (loading != null) loading.cancel(false);
		loading = null;
		fastCooking.clear();
		fuels.clear();
		planner.clear();
	}

	private void loadFuels(Minecraft client) {
		var values = client.level.fuelValues();
		for (Item item : values.fuelItems()) {
			var stack = new ItemStack(item);
			if (item != Items.COAL && item != Items.CHARCOAL && item != Items.COAL_BLOCK
					&& item != Items.LAVA_BUCKET && item != Items.BAMBOO && item != Items.STICK
					&& item != Items.DRIED_KELP_BLOCK && !stack.is(ItemTags.LOGS) && !stack.is(ItemTags.PLANKS)) continue;
			int duration = values.burnDuration(stack);
			if (duration > 0) fuels.put(item, duration);
		}
	}

	private void index(Recipe<?> recipe, HolderLookup.Provider registries) {
		ItemStack output;
		if (recipe instanceof ShapedRecipe shaped) output = shaped.assemble(CraftingInput.EMPTY, registries);
		else if (recipe instanceof ShapelessRecipe shapeless) output = shapeless.assemble(CraftingInput.EMPTY, registries);
		else if (recipe instanceof AbstractCookingRecipe cooking) {
			var inputs = cooking.input().items().map(holder -> holder.value()).toList();
			if (inputs.isEmpty()) return;
			output = cooking.assemble(new SingleRecipeInput(new ItemStack(inputs.getFirst())), registries);
			if (output.isEmpty() || output.is(Items.IRON_NUGGET) || output.is(Items.GOLD_NUGGET)
					|| output.is(Items.COPPER_NUGGET)) return;
			if (recipe instanceof BlastingRecipe || recipe instanceof SmokingRecipe) {
				Item station = recipe instanceof BlastingRecipe ? Items.BLAST_FURNACE : Items.SMOKER;
				for (Item input : inputs) {
					fastCooking.put(new Conversion(input, output.getItem()), new FastCook(station, cooking.cookingTime()));
				}
			} else {
				boolean stockOnly = output.is(Items.DIAMOND) || output.is(Items.COAL) || output.is(Items.EMERALD)
						|| output.is(Items.LAPIS_LAZULI) || output.is(Items.REDSTONE) || output.is(Items.QUARTZ);
				planner.add(output.getItem(), output.getCount(), List.of(inputs), cooking.cookingTime(), stockOnly);
			}
			return;
		} else return;
		var slots = recipe.placementInfo().ingredients().stream()
				.map(ingredient -> ingredient.items().map(holder -> holder.value()).toList()).toList();
		if (output.isEmpty() || slots.isEmpty()) return;
		planner.add(output.getItem(), output.getCount(), slots);
	}

	private static ArrayDeque<JsonObject> readVanillaRecipes(boolean cooking) {
		var result = new ArrayDeque<JsonObject>();
		try (var pack = ServerPacksSource.createVanillaPackSource()) {
			pack.listResources(PackType.SERVER_DATA, "minecraft", "recipe", (id, source) -> {
				if (!id.getPath().endsWith(".json")) return;
				try (var reader = new InputStreamReader(source.get(), StandardCharsets.UTF_8)) {
					var json = JsonParser.parseReader(reader).getAsJsonObject();
					String type = json.get("type").getAsString();
					if (type.equals("minecraft:crafting_shaped") || type.equals("minecraft:crafting_shapeless")
							|| cooking && (type.equals("minecraft:smelting") || type.equals("minecraft:blasting")
							|| type.equals("minecraft:smoking"))) {
						if (id.getPath().contains("_from_smelting_raw_")) result.addFirst(json);
						else result.add(json);
					}
				} catch (Exception error) {
					LogUtils.getLogger().warn("Skipping crafting recipe {}", id, error);
				}
			});
		}
		return result;
	}
}
