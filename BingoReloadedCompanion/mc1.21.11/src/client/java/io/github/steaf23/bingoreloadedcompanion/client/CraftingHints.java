package io.github.steaf23.bingoreloadedcompanion.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;
import io.github.steaf23.bingoreloadedcompanion.card.BingoCard;
import io.github.steaf23.bingoreloadedcompanion.card.Task;
import io.github.steaf23.bingoreloadedcompanion.client.hud.BingoCardHudElement;
import io.github.steaf23.bingoreloadedcompanion.client.hud.BingoCardHudElement.Craftability;
import io.github.steaf23.bingoreloadedcompanion.card.BingoGamemode;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.util.Util;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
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
import java.util.stream.IntStream;
import java.util.concurrent.CompletableFuture;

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

	private final Set<Integer> selected = new TreeSet<>();
	private List<Integer> recommended = List.of();
	private Map<Integer, List<Component>> details = Map.of();
	private List<Map.Entry<Item, Integer>> shopping = List.of();

	BingoCard card() { return card; }
	boolean ready() { return lastCounts != null; }
	boolean selected(int index) { return selected.contains(index); }
	boolean recommended(int index) { return recommended.contains(index); }
	List<Component> details(int index) { return details.getOrDefault(index, List.of()); }
	List<Map.Entry<Item, Integer>> shopping() { return shopping; }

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

	void toggle(int index) {
		if (!ready() || !eligible(index)) return;
		if (!selected.add(index)) selected.remove(index);
		updateShopping();
	}

	private CraftingPlanner.Plan<Item> plan(List<Integer> indices) {
		var targets = indices.stream().filter(this::eligible).map(card.tasks()::get)
				.map(task -> new CraftingPlanner.Target<>(task.itemType(), task.requiredAmount())).toList();
		return planner.estimate(lastCounts, targets);
	}

	private long score(List<Integer> line) {
		int remaining = 0, unknown = 0;
		for (int index : line) {
			if (card.tasks().get(index).completion().completed()) continue;
			if (eligible(index)) remaining++;
			else unknown++;
		}
		return LinePlanner.effort(remaining, unknown, plan(line));
	}

	private void updateShopping() {
		List<Integer> scope = !selected.isEmpty() ? List.copyOf(selected) : recommended;
		if (scope.isEmpty()) scope = IntStream.range(0, card.tasks().size()).boxed().toList();
		shopping = sorted(plan(scope));
	}

	private static List<Map.Entry<Item, Integer>> sorted(CraftingPlanner.Plan<Item> plan) {
		return plan.missing().entrySet().stream().sorted(Map.Entry.<Item, Integer>comparingByValue()
				.reversed().thenComparing(e -> e.getKey().getDescriptionId())).toList();
	}

	private void updatePlans(Map<Task, Craftability> highlights) {
		recommended = card.mode() == BingoGamemode.REGULAR && card.size() * card.size() == card.tasks().size()
				? LinePlanner.best(card.size(), this::score) : List.of();
		updateShopping();
		details = new HashMap<>();
		for (int i = 0; i < card.tasks().size(); i++) {
			if (!eligible(i)) continue;
			var task = card.tasks().get(i);
			var lines = new ArrayList<Component>();
			var stack = new ItemStack(task.itemType());
			lines.add(stack.getHoverName().copy().append(" ×" + task.requiredAmount()));
			if (lastCounts.getOrDefault(task.itemType(), 0) >= task.requiredAmount()) {
				lines.add(label("owned").copy().withStyle(ChatFormatting.GREEN));
			} else if (highlights.containsKey(task)) {
				lines.add(label("ready").copy().withStyle(ChatFormatting.GREEN));
			} else {
				var missing = sorted(plan(List.of(i)));
				lines.add(label(missing.isEmpty() ? "ready" : "missing").copy().withStyle(ChatFormatting.GOLD));
				for (var entry : missing) {
					lines.add(new ItemStack(entry.getKey()).getHoverName().copy().append(" ×" + entry.getValue()));
				}
			}
			details.put(i, lines);
		}
		hud.setPlan(recommended, details);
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
		hud.setPlan(List.of(), Map.of());
		hud.setHighlights(Map.of());
		lastCounts = null;
		ticks = 0;
		if (card == null) {
			previous.clear();
		}
	}

	void disconnect() {
		setCard(null);
		loading = null;
		recipes.clear();
		planner.clear();
		ticks = 0;
	}

	void tick(Minecraft client) {
		if (card == null || client.level == null || client.player == null) return;
		if (loading == null) {
			loading = CompletableFuture.supplyAsync(CraftingHints::readVanillaRecipes, Util.ioPool())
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
			hud.setHighlights(Map.of());
			hud.setPlan(List.of(), Map.of());
			lastCounts = null;
			return;
		}
		if (ticks++ % 5 != 0) return;

		Map<Item, Integer> counts = new HashMap<>();
		for (var stack : client.player.getInventory().getNonEquipmentItems()) {
			if (!stack.isEmpty() && !isBingoItem(stack)) counts.merge(stack.getItem(), stack.getCount(), Integer::sum);
		}
		if (counts.equals(lastCounts)) return;
		lastCounts = counts;
		Map<Task, Craftability> highlights = new HashMap<>();
		Set<Target> ready = new HashSet<>();
		List<Hint> hints = new ArrayList<>();
		for (var task : card.tasks()) {
			if (task.completion().completed() || !ITEM_TASK.equals(task.taskType())) continue;
			Item item = task.itemType();
			if (item == null || item == Items.AIR || !recipes.containsKey(item)) continue;
			int missing = task.requiredAmount() - counts.getOrDefault(item, 0);
			if (missing <= 0) continue;
			int crafts = directCrafts(counts, item, missing);
			if (crafts != Integer.MAX_VALUE) {
				highlights.put(task, Craftability.DIRECT);
			} else {
				crafts = planner.crafts(counts, item, task.requiredAmount());
				if (crafts == Integer.MAX_VALUE) continue;
				highlights.put(task, Craftability.RECURSIVE);
			}
			Target target = new Target(item, task.requiredAmount());
			if (ready.add(target) && !previous.contains(target)) {
				hints.add(new Hint(item, missing, crafts));
			}
		}
		hud.setHighlights(highlights);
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

	private int directCrafts(Map<Item, Integer> counts, Item item, int missing) {
		int best = Integer.MAX_VALUE;
		var available = List.copyOf(counts.keySet());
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
		else return;
		var slots = recipe.placementInfo().ingredients().stream()
				.map(ingredient -> ingredient.items().map(holder -> holder.value()).toList()).toList();
		if (output.isEmpty() || slots.isEmpty()) return;
		planner.add(output.getItem(), output.getCount(), slots);
		recipes.computeIfAbsent(output.getItem(), key -> new ArrayList<>()).add(new Formula(output.getCount(), slots));
	}

	private static ArrayDeque<JsonObject> readVanillaRecipes() {
		var result = new ArrayDeque<JsonObject>();
		try (var pack = ServerPacksSource.createVanillaPackSource()) {
			pack.listResources(PackType.SERVER_DATA, "minecraft", "recipe", (id, source) -> {
				if (!id.getPath().endsWith(".json")) return;
				try (var reader = new InputStreamReader(source.get(), StandardCharsets.UTF_8)) {
					var json = JsonParser.parseReader(reader).getAsJsonObject();
					String type = json.get("type").getAsString();
					if (type.equals("minecraft:crafting_shaped") || type.equals("minecraft:crafting_shapeless")) {
						result.add(json);
					}
				} catch (Exception error) {
					LogUtils.getLogger().warn("Skipping crafting recipe {}", id, error);
				}
			});
		}
		return result;
	}
}
