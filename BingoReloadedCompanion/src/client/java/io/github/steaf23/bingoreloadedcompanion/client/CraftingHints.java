package io.github.steaf23.bingoreloadedcompanion.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.JsonOps;
import io.github.steaf23.bingoreloaded.protocol.data.BingoCard;
import io.github.steaf23.bingoreloaded.protocol.data.task.Task;
import io.github.steaf23.bingoreloaded.protocol.data.task.TaskType;
import io.github.steaf23.bingoreloadedcompanion.client.hud.BingoCardHudElement;
import io.github.steaf23.bingoreloadedcompanion.client.hud.BingoCardHudElement.Craftability;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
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
import java.util.concurrent.CompletableFuture;

final class CraftingHints {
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

	CraftingHints(BingoCardHudElement hud) {
		this.hud = hud;
	}

	void setCard(@Nullable BingoCard card) {
		this.card = card;
		lastCounts = null;
		ticks = 0;
		if (card == null) {
			previous.clear();
			hud.setHighlights(Map.of());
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
				Recipe.DIRECT_CODEC.parse(ops, pending.remove()).result().ifPresent(this::index);
			}
			if (!pending.isEmpty()) return;
		}
		if (client.player.isSpectator()) {
			if (lastCounts != null) hud.setHighlights(Map.of());
			lastCounts = null;
			return;
		}
		if (ticks++ % 5 != 0) return;

		Map<Item, Integer> counts = new HashMap<>();
		for (var stack : client.player.getInventory().getNonEquipmentItems()) {
			if (!stack.isEmpty() && !isBingoItem(stack)) counts.merge(stack.getItem(), stack.count(), Integer::sum);
		}
		if (counts.equals(lastCounts)) return;
		lastCounts = counts;
		Map<Task, Craftability> highlights = new HashMap<>();
		Set<Target> ready = new HashSet<>();
		List<Hint> hints = new ArrayList<>();
		for (var task : card.tasks()) {
			if (task.isCompleted() || task.task().type() != TaskType.ITEM) continue;
			var key = task.task().iconItem();
			Item item = BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath(key.namespace(), key.value()));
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
		previous.clear();
		previous.addAll(ready);
		if (hints.isEmpty()) return;
		hints.sort(Comparator.comparingInt(Hint::crafts));
		var names = Component.empty();
		for (var hint : hints) {
			if (!names.getSiblings().isEmpty()) names.append(", ");
			names.append(new ItemStack(hint.item()).getItemName()).append(" ×" + hint.missing());
		}
		client.player.sendSystemMessage(Component.translatable("bingoreloadedcompanion.crafting_hint", names)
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

	private void index(Recipe<?> recipe) {
		ItemStack output;
		if (recipe instanceof ShapedRecipe shaped) output = shaped.assemble(CraftingInput.EMPTY);
		else if (recipe instanceof ShapelessRecipe shapeless) output = shapeless.assemble(CraftingInput.EMPTY);
		else return;
		var slots = recipe.placementInfo().ingredients().stream()
				.map(ingredient -> ingredient.items().map(holder -> holder.value()).toList()).toList();
		if (output.isEmpty() || slots.isEmpty()) return;
		planner.add(output.getItem(), output.count(), slots);
		recipes.computeIfAbsent(output.getItem(), key -> new ArrayList<>()).add(new Formula(output.count(), slots));
	}

	private static ArrayDeque<JsonObject> readVanillaRecipes() {
		var result = new ArrayDeque<JsonObject>();
		try (var pack = ServerPacksSource.createVanillaPackSource().fullResources()) {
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
