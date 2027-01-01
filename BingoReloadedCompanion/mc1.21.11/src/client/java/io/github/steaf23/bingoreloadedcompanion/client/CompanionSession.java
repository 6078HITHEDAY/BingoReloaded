package io.github.steaf23.bingoreloadedcompanion.client;

import io.github.steaf23.bingoreloadedcompanion.card.BingoCard;
import io.github.steaf23.bingoreloadedcompanion.card.BingoGamemode;
import io.github.steaf23.bingoreloadedcompanion.card.Task;
import io.github.steaf23.bingoreloadedcompanion.client.config.Feature;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.IntStream;

public final class CompanionSession {
	private static final Identifier ITEM_TASK = Identifier.parse("bingoreloaded:item");
	private record Target(Item item, int count) {}

	private final VanillaRecipeIndex recipes = new VanillaRecipeIndex();
	private Set<Feature> allFeatures = Set.of();
	private Set<Feature> helperFeatures = Set.of();
	private @Nullable BingoCard card;
	private List<ItemStack> taskIcons = List.of();
	private @Nullable Map<Item, Integer> lastCounts;
	private CraftingPlanner<Item>.Snapshot snapshot;
	private final Set<Integer> selected = new TreeSet<>();
	private List<Integer> recommended = List.of();
	private Map<Task, Craftability> highlights = Map.of();
	private List<ShoppingRow> shopping = List.of();
	private List<Component> steps = List.of();
	private final Map<Integer, List<Component>> detailsCache = new HashMap<>();
	private final Set<Item> goals = new HashSet<>();
	private final Set<Item> materials = new HashSet<>();
	private final Set<Target> previousAlerts = new HashSet<>();
	private int ticks;
	private long revision;

	public Set<Feature> features() {
		return allFeatures;
	}

	public long revision() {
		return revision;
	}

	public void configure(Set<Feature> enabled) {
		allFeatures = Set.copyOf(enabled);
		var helpers = Feature.activeHelpers(enabled);
		if (helpers.equals(helperFeatures) && !helpers.isEmpty()) return;
		if (helperFeatures.contains(Feature.SMELTING) != helpers.contains(Feature.SMELTING) || helpers.isEmpty()) {
			recipes.clear();
		}
		helperFeatures = helpers;
		if (!helpers.contains(Feature.CHAT)) previousAlerts.clear();
		if (!helpers.contains(Feature.PLANNER)) selected.clear();
		invalidate();
	}

	public void setCard(@Nullable BingoCard next) {
		BingoCard incoming = next != null && !next.hasValidGrid() ? null : next;
		if (incoming != null && incoming.equals(card)) return;
		var old = card;
		card = incoming;
		if (incoming == null || old == null || old.size() != incoming.size() || old.mode() != incoming.mode()) {
			selected.clear();
		} else {
			selected.removeIf(i -> i >= incoming.tasks().size() || !old.tasks().get(i).equals(incoming.tasks().get(i)));
		}
		taskIcons = incoming == null ? List.of() : incoming.tasks().stream()
				.map(task -> task.itemType() == null ? ItemStack.EMPTY : new ItemStack(task.itemType(), task.requiredAmount()))
				.toList();
		invalidate();
		if (incoming == null) previousAlerts.clear();
	}

	public void disconnect() {
		setCard(null);
		recipes.clear();
	}

	public void tick(Minecraft client) {
		if (helperFeatures.isEmpty() || card == null || client.level == null || client.player == null) return;
		if (!recipes.ensureLoaded(client, helperFeatures.contains(Feature.SMELTING))) return;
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
		detailsCache.clear();
		Map<Task, Craftability> nextHighlights = new HashMap<>();
		if (!Feature.needsImmediateCraftCheck(helperFeatures)) {
			updatePlans(nextHighlights);
			return;
		}
		Set<Target> ready = new HashSet<>();
		List<PlanFormatter.ReadyHint> alerts = new ArrayList<>();
		var planner = recipes.planner();
		for (var task : card.tasks()) {
			if (task.completion().completed() || !ITEM_TASK.equals(task.taskType())) continue;
			Item item = task.itemType();
			if (item == null || item == Items.AIR || !planner.hasCraftingRecipe(item)) continue;
			int missing = task.requiredAmount() - counts.getOrDefault(item, 0);
			if (missing <= 0) continue;
			int crafts = planner.directCrafts(counts, item, missing);
			if (crafts != Integer.MAX_VALUE) {
				nextHighlights.put(task, Craftability.DIRECT);
			} else {
				crafts = planner.crafts(counts, item, task.requiredAmount());
				if (crafts == Integer.MAX_VALUE) continue;
				nextHighlights.put(task, Craftability.RECURSIVE);
			}
			Target target = new Target(item, task.requiredAmount());
			if (helperFeatures.contains(Feature.CHAT) && ready.add(target) && !previousAlerts.contains(target)) {
				alerts.add(new PlanFormatter.ReadyHint(item, missing, crafts));
			}
		}
		updatePlans(nextHighlights);
		previousAlerts.clear();
		previousAlerts.addAll(ready);
		if (alerts.isEmpty()) return;
		client.gui.getChat().addMessage(PlanFormatter.chatAlert(alerts));
	}

	public @Nullable BingoCard card() {
		return card;
	}

	public boolean ready() {
		return lastCounts != null;
	}

	public ItemStack taskIcon(int index) {
		return taskIcons.get(index);
	}

	public boolean eligible(int index) {
		Task task = card.tasks().get(index);
		return !task.completion().completed() && ITEM_TASK.equals(task.taskType())
				&& task.itemType() != null && task.itemType() != Items.AIR;
	}

	public boolean selected(int index) {
		return selected.contains(index);
	}

	public int selectionCount() {
		return selected.size();
	}

	public void toggle(int index) {
		if (!ready() || !eligible(index)) return;
		if (!selected.add(index)) selected.remove(index);
		updateShopping();
	}

	public void clearSelection() {
		if (!ready() || selected.isEmpty()) return;
		selected.clear();
		updateShopping();
	}

	public List<Integer> recommended() {
		return recommended;
	}

	public boolean recommended(int index) {
		return recommended.contains(index);
	}

	public Map<Task, Craftability> highlights() {
		return helperFeatures.contains(Feature.BORDERS) ? highlights : Map.of();
	}

	public List<ShoppingRow> shopping() {
		return shopping;
	}

	public Component scopeTitle() {
		return PlanFormatter.label(!selected.isEmpty() ? "selection" : recommended.isEmpty() ? "all" : "line");
	}

	public List<Component> steps() {
		return steps;
	}

	public boolean showSteps() {
		return helperFeatures.contains(Feature.STEPS);
	}

	public List<Component> details(int index) {
		if (!ready() || !Feature.showsTaskDetails(helperFeatures) || !eligible(index)) return List.of();
		return detailsCache.computeIfAbsent(index, this::describe);
	}

	public int slotColor(Slot slot) {
		Feature feature = slot.container instanceof Inventory ? Feature.INVENTORY : Feature.CONTAINER;
		if (!allFeatures.contains(feature) || !ready() || slot.getItem().isEmpty()) return 0;
		ItemStack stack = slot.getItem();
		boolean goal = goals.contains(stack.getItem());
		if (!goal && !materials.contains(stack.getItem())) return 0;
		if (isBingoItem(stack)) return 0;
		return goal ? 0xFFFFD766 : 0xFF66EADD;
	}

	private List<Component> describe(int index) {
		var task = card.tasks().get(index);
		int owned = lastCounts.getOrDefault(task.itemType(), 0);
		var single = plan(List.of(index));
		var ready = highlights.get(task);
		if (ready == null && !Feature.needsImmediateCraftCheck(helperFeatures)
				&& recipes.planner().hasCraftingRecipe(task.itemType())
				&& (!single.missing().isEmpty() || single.heat() > 0)) {
			int needed = task.requiredAmount() - owned;
			if (recipes.planner().directCrafts(lastCounts, task.itemType(), needed) != Integer.MAX_VALUE) {
				ready = Craftability.DIRECT;
			} else if (recipes.planner().crafts(lastCounts, task.itemType(), task.requiredAmount()) != Integer.MAX_VALUE) {
				ready = Craftability.RECURSIVE;
			}
		}
		return PlanFormatter.describeCell(task, owned, single, ready, helperFeatures, recipes);
	}

	private CraftingPlanner.Plan<Item> plan(List<Integer> indices) {
		var targets = indices.stream().filter(this::eligible).map(card.tasks()::get)
				.map(task -> new CraftingPlanner.Target<>(task.itemType(), task.requiredAmount())).toList();
		if (snapshot == null) snapshot = recipes.planner().new Snapshot(lastCounts, recipes::fuelBurnTime);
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
		return LinePlanner.effort(remaining, unknown, estimate)
				+ 4L * PlanFormatter.coalNeeded(estimate, recipes.coalBurnTime());
	}

	private void updateShopping() {
		List<Integer> scope = !selected.isEmpty() ? List.copyOf(selected) : recommended;
		if (scope.isEmpty()) scope = IntStream.range(0, card.tasks().size()).boxed().toList();
		var active = plan(scope);
		if (helperFeatures.contains(Feature.PLANNER) || helperFeatures.contains(Feature.SHOPPING)) {
			shopping = PlanFormatter.shoppingRows(active, recipes.coalBurnTime());
		}
		steps = showSteps() && helperFeatures.contains(Feature.PLANNER) ? PlanFormatter.formatSteps(active, recipes) : List.of();
		if (Feature.highlightsSlots(helperFeatures)) {
			materials.clear();
			materials.addAll(active.missing().keySet());
			for (var step : active.steps()) materials.addAll(step.inputs().keySet());
			if (active.heat() > 0) {
				materials.add(Items.COAL);
				materials.add(Items.CHARCOAL);
				if (active.fuelShortfall() > 0) materials.addAll(recipes.fuelItems());
			}
		}
		revision++;
	}

	private void updatePlans(Map<Task, Craftability> nextHighlights) {
		recommended = helperFeatures.contains(Feature.LINE) && card.mode() == BingoGamemode.REGULAR && card.hasValidGrid()
				? LinePlanner.best(card.size(), this::score) : List.of();
		if (Feature.tracksShopping(helperFeatures)) updateShopping();
		boolean smeltBorders = helperFeatures.contains(Feature.BORDERS) && helperFeatures.contains(Feature.SMELTING);
		goals.clear();
		if (Feature.highlightsSlots(helperFeatures) || smeltBorders) {
			for (int i = 0; i < card.tasks().size(); i++) {
				if (!eligible(i)) continue;
				var task = card.tasks().get(i);
				if (Feature.highlightsSlots(helperFeatures)) goals.add(task.itemType());
				if (!smeltBorders || nextHighlights.containsKey(task)) continue;
				var single = plan(List.of(i));
				if (single.heat() > 0 && single.missing().isEmpty() && single.fuelShortfall() == 0) {
					nextHighlights.put(task, Craftability.SMELT);
				}
			}
		}
		highlights = nextHighlights;
		revision++;
	}

	private void invalidate() {
		lastCounts = null;
		snapshot = null;
		shopping = List.of();
		steps = List.of();
		goals.clear();
		materials.clear();
		highlights = Map.of();
		detailsCache.clear();
		recommended = List.of();
		ticks = 0;
		revision++;
	}

	private static boolean isBingoItem(ItemStack stack) {
		var custom = stack.get(DataComponents.CUSTOM_DATA);
		if (custom == null) return false;
		var tag = custom.copyTag();
		var pdc = tag.getCompoundOrEmpty("PublicBukkitValues");
		return tag.contains("bingoreloaded:menu_item") || tag.contains("bingoreloaded:compare_key")
				|| pdc.contains("bingoreloaded:menu_item") || pdc.contains("bingoreloaded:compare_key");
	}
}
