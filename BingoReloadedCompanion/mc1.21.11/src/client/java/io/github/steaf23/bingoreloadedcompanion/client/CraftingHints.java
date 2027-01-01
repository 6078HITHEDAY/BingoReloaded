package io.github.steaf23.bingoreloadedcompanion.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;
import io.github.steaf23.bingoreloadedcompanion.card.BingoCard;
import io.github.steaf23.bingoreloadedcompanion.card.BingoGamemode;
import io.github.steaf23.bingoreloadedcompanion.card.Task;
import io.github.steaf23.bingoreloadedcompanion.client.config.Feature;
import io.github.steaf23.bingoreloadedcompanion.client.hud.BingoCardHudElement.Craftability;
import io.github.steaf23.bingoreloadedcompanion.client.hud.BingoCardHudElement.ShoppingRow;
import io.github.steaf23.bingoreloadedcompanion.client.hud.BingoCardHudElement;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;

final class CraftingHints {
	private static final Identifier ITEM_TASK = Identifier.parse("bingoreloaded:item");
	private record Target(Item item, int count) {}
	private record Hint(Item item, int missing, int crafts) {}
	private record Formula(int output, List<List<Item>> slots) {}

	private final CraftingPlanner<Item> planner = new CraftingPlanner<>();
	private final Map<Item, List<Formula>> recipes = new HashMap<>();
	private final Set<Target> previous = new HashSet<>();
	private CompletableFuture<ArrayDeque<JsonObject>> loading;
	private @Nullable BingoCard card;
	private final BingoCardHudElement hud;
	private @Nullable Map<Item, Integer> lastCounts;
	private int ticks;
	private Set<Feature> features = Set.of();

	void configure(Set<Feature> enabled) {
		hud.setGlowEnabled(enabled.contains(Feature.GLOW));
		// HUD-only settings do not require a recipe scan.
		var helpers = java.util.EnumSet.noneOf(Feature.class);
		helpers.addAll(enabled);
		helpers.remove(Feature.EXPAND);
		helpers.remove(Feature.GLOW);
		enabled = Set.copyOf(helpers);
		if (features.equals(enabled) && !enabled.isEmpty()) return;
		if (features.contains(Feature.SMELTING) != enabled.contains(Feature.SMELTING) || enabled.isEmpty()) {
			clearRecipes();
		}
		features = enabled;
		if (!enabled.contains(Feature.CHAT)) previous.clear();
		if (!enabled.contains(Feature.PLANNER)) selected.clear();
		invalidate();
	}

	boolean showSteps() {
		return features.contains(Feature.STEPS);
	}

	private final Set<Integer> selected = new TreeSet<>();
	private List<Integer> recommended = List.of();
	private final Map<Integer, List<Component>> details = new HashMap<>();
	private CraftingPlanner<Item>.Snapshot snapshot;
	private Map<Task, Craftability> readyTasks = Map.of();
	private List<ShoppingRow> shopping = List.of();

	private final Set<Item> goals = new HashSet<>();
	private final Set<Item> materials = new HashSet<>();
	private final Map<Conversion, FastCook> fastCooking = new HashMap<>();
	private record Conversion(Item input, Item output) {}
	private record FastCook(Item station, int ticks) {}
	private final Map<Item, Integer> fuels = new HashMap<>();
	private List<Component> path = List.of();

	List<Component> path() { return path; }

	int slotColor(ItemStack stack) {
		if (!ready() || hud.isHidden() || stack.isEmpty()) return 0;
		boolean goal = goals.contains(stack.getItem());
		if (!goal && !materials.contains(stack.getItem())) return 0;
		if (isBingoItem(stack)) return 0;
		return goal ? 0xFFFFD766 : 0xFF66EADD;
	}

	private static Component amount(Item item, int count) {
		return new ItemStack(item).getHoverName().copy().append(" ×" + count);
	}

	private List<Component> steps(CraftingPlanner.Plan<Item> plan) {
		List<Component> lines = new ArrayList<>();
		var steps = plan.steps();
		for (int i = 0; i < steps.size();) {
			var step = steps.get(i++);
			int repeats = 1;
			while (i < steps.size() && step.equals(steps.get(i))) {
				repeats++;
				i++;
			}
			var line = Component.empty();
			if (step.ticks() > 0) {
				line.append(new ItemStack(Items.FURNACE).getHoverName()).append(" ");
			}
			boolean first = true;
			for (var input : step.inputs().entrySet()) {
				if (!first) line.append(" + ");
				line.append(amount(input.getKey(), input.getValue() * repeats));
				first = false;
			}
			line.append(" → ").append(amount(step.output(), step.amount() * repeats));
			if (step.ticks() > 0) {
				line.append(" · " + step.ticks() * repeats / 20 + "s");
				var fast = fastCooking.get(new Conversion(step.inputs().keySet().iterator().next(), step.output()));
				if (fast != null) {
					line.append(" / ").append(new ItemStack(fast.station()).getHoverName())
							.append(" " + fast.ticks() * repeats / 20 + "s");
				}
			}
			lines.add(line);
		}
		if (plan.heat() > 0) {
			lines.add(plan.fuelShortfall() == 0 ? label("fueled") :
					Component.translatable("bingoreloadedcompanion.plan.fuel", coalNeeded(plan)));
		}
		return lines;
	}

	private int coalNeeded(CraftingPlanner.Plan<Item> plan) {
		return Math.ceilDiv(plan.fuelShortfall(), fuels.getOrDefault(Items.COAL, 1600));
	}

	BingoCard card() { return card; }
	boolean ready() { return lastCounts != null; }
	boolean selected(int index) { return selected.contains(index); }
	boolean recommended(int index) { return recommended.contains(index); }
	List<Component> details(int index) {
		if (!ready() || !eligible(index)) return List.of();
		return details.computeIfAbsent(index, this::describe);
	}

	void renderDetails(GuiGraphics graphics, List<Component> lines, int x, int y) {
		hud.renderDetails(graphics, lines, x, y);
	}

	ItemStack taskIcon(int index) { return hud.taskIcon(index); }
	List<ShoppingRow> shopping() { return shopping; }

	static Component label(String key) {
		return Component.translatable("bingoreloadedcompanion.plan." + key);
	}

	Component scope() {
		return label(!selected.isEmpty() ? "selection" : recommended.isEmpty() ? "all" : "line");
	}

	boolean eligible(int index) {
		Task task = card.tasks().get(index);
		return !task.completion().completed() && ITEM_TASK.equals(task.taskType())
				&& task.itemType() != null && task.itemType() != Items.AIR;
	}

	int selectionCount() { return selected.size(); }

	void clearSelection() {
		if (!ready() || selected.isEmpty()) return;
		selected.clear();
		updateShopping();
	}

	void toggle(int index) {
		if (!ready() || !eligible(index)) return;
		if (!selected.add(index)) selected.remove(index);
		updateShopping();
	}

	private CraftingPlanner.Plan<Item> plan(List<Integer> indices) {
		var targets = indices.stream().filter(this::eligible).map(card.tasks()::get)
				.map(task -> new CraftingPlanner.Target<>(task.itemType(), task.requiredAmount())).toList();
		if (snapshot == null) snapshot = planner.new Snapshot(lastCounts, item -> fuels.getOrDefault(item, 0));
		return snapshot.plan(targets);
	}

	private long score(List<Integer> line) {
		int remaining = 0, unknown = 0;
		for (int index : line) {
			if (card.tasks().get(index).completion().completed()) continue;
			if (eligible(index)) remaining++;
			else unknown++;
		}
		var estimate = plan(line);
		return LinePlanner.effort(remaining, unknown, estimate) + 4L * coalNeeded(estimate);
	}

	private void updateShopping() {
		List<Integer> scope = !selected.isEmpty() ? List.copyOf(selected) : recommended;
		if (scope.isEmpty()) scope = IntStream.range(0, card.tasks().size()).boxed().toList();
		var active = plan(scope);
		if (features.contains(Feature.PLANNER) || features.contains(Feature.SHOPPING)) {
			shopping = sorted(active).stream().map(entry -> new ShoppingRow(entry.getKey(), entry.getValue())).toList();
		}
		path = showSteps() && features.contains(Feature.PLANNER) ? steps(active) : List.of();
		if (features.contains(Feature.INVENTORY) || features.contains(Feature.CONTAINER)) {
			materials.clear();
			materials.addAll(active.missing().keySet());
			for (var step : active.steps()) materials.addAll(step.inputs().keySet());
			if (active.heat() > 0) {
				materials.add(Items.COAL);
				materials.add(Items.CHARCOAL);
				if (active.fuelShortfall() > 0) materials.addAll(fuels.keySet());
			}
		}
		if (features.contains(Feature.SHOPPING)) hud.setShopping(scope(), shopping);
	}

	private List<Map.Entry<Item, Integer>> sorted(CraftingPlanner.Plan<Item> plan) {
		var missing = new HashMap<>(plan.missing());
		if (plan.fuelShortfall() > 0) missing.merge(Items.COAL, coalNeeded(plan), Integer::sum);
		return missing.entrySet().stream().sorted(Map.Entry.<Item, Integer>comparingByValue()
				.reversed().thenComparing(e -> e.getKey().getDescriptionId())).toList();
	}

	private void updatePlans(Map<Task, Craftability> highlights) {
		recommended = features.contains(Feature.LINE) && card.mode() == BingoGamemode.REGULAR && card.hasValidGrid()
				? LinePlanner.best(card.size(), this::score) : List.of();
		boolean slots = features.contains(Feature.INVENTORY) || features.contains(Feature.CONTAINER);
		if (slots || features.contains(Feature.SHOPPING) || features.contains(Feature.PLANNER)) updateShopping();
		boolean smeltBorders = features.contains(Feature.BORDERS) && features.contains(Feature.SMELTING);
		goals.clear();
		if (slots || smeltBorders) {
			for (int i = 0; i < card.tasks().size(); i++) {
				if (!eligible(i)) continue;
				var task = card.tasks().get(i);
				if (slots) goals.add(task.itemType());
				if (!smeltBorders || highlights.containsKey(task)) continue;
				var single = plan(List.of(i));
				if (single.heat() > 0 && single.missing().isEmpty() && single.fuelShortfall() == 0) {
					highlights.put(task, Craftability.SMELT);
				}
			}
		}
		readyTasks = highlights;
		hud.setHighlights(features.contains(Feature.BORDERS) ? highlights : Map.of());
		hud.setPlan(recommended, this::details);
	}

	// Only format details for a hovered cell. The HUD and planning screen share the result.
	private List<Component> describe(int index) {
		boolean missingEnabled = features.contains(Feature.MISSING);
		if (!missingEnabled && !showSteps() && !features.contains(Feature.SMELTING)) return List.of();
		var task = card.tasks().get(index);
		var lines = new ArrayList<Component>();
		lines.add(amount(task.itemType(), task.requiredAmount()));
		if (lastCounts.getOrDefault(task.itemType(), 0) >= task.requiredAmount()) {
			if (!missingEnabled && !showSteps()) return List.of();
			lines.add(label("owned").copy().withStyle(ChatFormatting.GREEN));
			return lines;
		}
		var single = plan(List.of(index));
		if (!missingEnabled && !showSteps() && single.heat() == 0) return List.of();
		var ready = readyTasks.get(task);
		// With borders and chat off, only run the exact matcher on hover when
		// the bounded estimate could have missed a valid crafting-only solution.
		if (ready == null && !features.contains(Feature.BORDERS) && !features.contains(Feature.CHAT)
				&& recipes.containsKey(task.itemType()) && (!single.missing().isEmpty() || single.heat() > 0)) {
			int needed = task.requiredAmount() - lastCounts.getOrDefault(task.itemType(), 0);
			if (directCrafts(lastCounts, List.copyOf(lastCounts.keySet()), task.itemType(), needed) != Integer.MAX_VALUE) {
				ready = Craftability.DIRECT;
			} else if (planner.crafts(lastCounts, task.itemType(), task.requiredAmount()) != Integer.MAX_VALUE) {
				ready = Craftability.RECURSIVE;
			}
		}
		if (ready == Craftability.DIRECT || ready == Craftability.RECURSIVE) {
			lines.add(label("ready").copy().withStyle(ChatFormatting.GREEN));
			if (single.heat() > 0 || !single.missing().isEmpty()) return lines;
		} else if (single.missing().isEmpty() && single.fuelShortfall() == 0 && single.heat() > 0) {
			lines.add(label("smelt").copy().withStyle(ChatFormatting.AQUA));
		} else if (missingEnabled) {
			var missing = sorted(single);
			lines.add(label(missing.isEmpty() ? "ready" : "missing").copy().withStyle(ChatFormatting.GOLD));
			for (var entry : missing) lines.add(amount(entry.getKey(), entry.getValue()));
		}
		if (!showSteps() && single.heat() > 0) {
			lines.add(Component.translatable("bingoreloadedcompanion.plan.heat", single.heat() / 20));
			if (single.fuelShortfall() > 0) lines.add(Component.translatable("bingoreloadedcompanion.plan.fuel", coalNeeded(single)));
		}
		if (showSteps()) {
			var route = steps(single);
			for (int j = 0; j < Math.min(route.size(), 5); j++) {
				lines.add(route.get(j).copy().withStyle(ChatFormatting.GRAY));
			}
			if (route.size() > 5) lines.add(label(features.contains(Feature.PLANNER) ? "more" : "truncated"));
		}
		return lines.size() > 1 ? lines : List.of();
	}

	private void invalidate() {
		lastCounts = null;
		snapshot = null;
		shopping = List.of();
		path = List.of();
		goals.clear();
		materials.clear();
		readyTasks = Map.of();
		details.clear();
		hud.clearPlan();
		hud.setHighlights(Map.of());
		ticks = 0;
	}

	CraftingHints(BingoCardHudElement hud) {
		this.hud = hud;
	}

	void setCard(@Nullable BingoCard card) {
		if (card != null && card.equals(this.card)) return;
		var old = this.card;
		this.card = card;
		if (card == null || old == null || old.size() != card.size() || old.mode() != card.mode()) {
			selected.clear();
		} else {
			selected.removeIf(i -> i >= card.tasks().size() || !old.tasks().get(i).equals(card.tasks().get(i)));
		}
		invalidate();
		if (card == null) {
			previous.clear();
		}
	}

	void disconnect() {
		setCard(null);
		clearRecipes();
	}

	private void clearRecipes() {
		if (loading != null) loading.cancel(false);
		loading = null;
		fastCooking.clear();
		fuels.clear();
		recipes.clear();
		planner.clear();
		ticks = 0;
	}

	private void loadFuels(Minecraft client) {
		var values = client.level.fuelValues();
		for (Item item : values.fuelItems()) {
			var stack = new ItemStack(item);
			// Do not assume the player will sacrifice tools, furniture or utility blocks.
			if (item != Items.COAL && item != Items.CHARCOAL && item != Items.COAL_BLOCK
					&& item != Items.LAVA_BUCKET && item != Items.BAMBOO && item != Items.STICK
					&& item != Items.DRIED_KELP_BLOCK && !stack.is(ItemTags.LOGS) && !stack.is(ItemTags.PLANKS)) continue;
			int duration = values.burnDuration(stack);
			if (duration > 0) fuels.put(item, duration);
		}
	}

	void tick(Minecraft client) {
		if (features.isEmpty() || card == null || client.level == null || client.player == null) return;
		if (loading == null) {
			boolean cooking = features.contains(Feature.SMELTING);
			if (cooking) loadFuels(client);
			loading = CompletableFuture.supplyAsync(() -> readVanillaRecipes(cooking), Util.ioPool())
					.exceptionally(error -> {
						LogUtils.getLogger().warn("Could not load local crafting recipes", error);
						return new ArrayDeque<>();
					});
		}
		if (!loading.isDone()) return;

		var pending = loading.join();
		if (!pending.isEmpty()) {
			// Resolve item tags on the client thread in small batches after joining.
			var ops = client.level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
			for (int i = 0; i < 48 && !pending.isEmpty(); i++) {
				Recipe.CODEC.parse(ops, pending.remove()).result().ifPresent(recipe -> index(recipe, client.level.registryAccess()));
			}
			if (!pending.isEmpty()) return;
		}
		if (client.player.isSpectator()) {
			if (lastCounts == null) return;
			invalidate();
			return;
		}
		if (ticks++ % 5 != 0) return;

		Map<Item, Integer> counts = new HashMap<>();
		for (var stack : client.player.getInventory().getNonEquipmentItems()) {
			if (!stack.isEmpty() && !isBingoItem(stack)) counts.merge(stack.getItem(), stack.getCount(), Integer::sum);
		}
		if (counts.equals(lastCounts)) return;
		lastCounts = counts;
		snapshot = null;
		details.clear();
		Map<Task, Craftability> highlights = new HashMap<>();
		if (!features.contains(Feature.CHAT) && !features.contains(Feature.BORDERS)) {
			updatePlans(highlights);
			return;
		}
		Set<Target> ready = new HashSet<>();
		List<Hint> hints = new ArrayList<>();
		var available = List.copyOf(counts.keySet());
		for (var task : card.tasks()) {
			if (task.completion().completed() || !ITEM_TASK.equals(task.taskType())) continue;
			Item item = task.itemType();
			if (item == null || item == Items.AIR || !recipes.containsKey(item)) continue;
			int missing = task.requiredAmount() - counts.getOrDefault(item, 0);
			if (missing <= 0) continue;
			int crafts = directCrafts(counts, available, item, missing);
			if (crafts != Integer.MAX_VALUE) {
				highlights.put(task, Craftability.DIRECT);
			} else {
				crafts = planner.crafts(counts, item, task.requiredAmount());
				if (crafts == Integer.MAX_VALUE) continue;
				highlights.put(task, Craftability.RECURSIVE);
			}
			Target target = new Target(item, task.requiredAmount());
			if (features.contains(Feature.CHAT) && ready.add(target) && !previous.contains(target)) {
				hints.add(new Hint(item, missing, crafts));
			}
		}
		updatePlans(highlights);
		previous.clear();
		previous.addAll(ready);
		if (hints.isEmpty()) return;
		hints.sort(Comparator.comparingInt(Hint::crafts));
		var names = Component.empty();
		for (var hint : hints) {
			if (!names.getSiblings().isEmpty()) names.append(", ");
			names.append(new ItemStack(hint.item()).getItemName()).append(" ×" + hint.missing());
		}
		client.gui.getChat().addMessage(Component.translatable("bingoreloadedcompanion.crafting_hint", names)
				.withStyle(ChatFormatting.GREEN));
	}

	private static boolean isBingoItem(ItemStack stack) {
		var custom = stack.get(DataComponents.CUSTOM_DATA);
		if (custom == null) return false;
		var tag = custom.copyTag();
		var pdc = tag.getCompoundOrEmpty("PublicBukkitValues");
		return tag.contains("bingoreloaded:menu_item") || tag.contains("bingoreloaded:compare_key")
				|| pdc.contains("bingoreloaded:menu_item") || pdc.contains("bingoreloaded:compare_key");
	}

	private int directCrafts(Map<Item, Integer> counts, List<Item> available, Item item, int missing) {
		int best = Integer.MAX_VALUE;
		for (var recipe : recipes.get(item)) {
			int batches = Math.ceilDiv(missing, recipe.output());
			if (batches < best && IngredientMatcher.fits(available, recipe.slots(), batches, List::contains, counts::get)) {
				best = batches;
			}
		}
		return best;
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
				// Ordinary mining already drops these items. Never suggest Silk Touch
				// ore as a prerequisite, but use it if it is actually in the inventory.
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
		recipes.computeIfAbsent(output.getItem(), key -> new ArrayList<>()).add(new Formula(output.getCount(), slots));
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
