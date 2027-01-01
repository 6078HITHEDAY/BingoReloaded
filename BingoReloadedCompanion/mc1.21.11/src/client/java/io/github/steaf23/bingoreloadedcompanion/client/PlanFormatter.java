package io.github.steaf23.bingoreloadedcompanion.client;

import io.github.steaf23.bingoreloadedcompanion.card.Task;
import io.github.steaf23.bingoreloadedcompanion.client.config.Feature;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class PlanFormatter {
	record ReadyHint(Item item, int missing, int crafts) {}

	private PlanFormatter() {}

	static Component label(String key) {
		return Component.translatable("bingoreloadedcompanion.plan." + key);
	}

	static int coalNeeded(CraftingPlanner.Plan<Item> plan, int coalBurnTime) {
		return Math.ceilDiv(plan.fuelShortfall(), coalBurnTime);
	}

	static List<ShoppingRow> shoppingRows(CraftingPlanner.Plan<Item> plan, int coalBurnTime) {
		var missing = new HashMap<>(plan.missing());
		if (plan.fuelShortfall() > 0) missing.merge(Items.COAL, coalNeeded(plan, coalBurnTime), Integer::sum);
		return missing.entrySet().stream()
				.sorted(Map.Entry.<Item, Integer>comparingByValue().reversed()
						.thenComparing(e -> e.getKey().getDescriptionId()))
				.map(entry -> new ShoppingRow(entry.getKey(), entry.getValue()))
				.toList();
	}

	static List<Component> formatSteps(CraftingPlanner.Plan<Item> plan, VanillaRecipeIndex index) {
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
				var fast = index.fastCook(step.inputs().keySet().iterator().next(), step.output());
				if (fast != null) {
					line.append(" / ").append(new ItemStack(fast.station()).getHoverName())
							.append(" " + fast.ticks() * repeats / 20 + "s");
				}
			}
			lines.add(line);
		}
		if (plan.heat() > 0) {
			lines.add(plan.fuelShortfall() == 0 ? label("fueled") :
					Component.translatable("bingoreloadedcompanion.plan.fuel", coalNeeded(plan, index.coalBurnTime())));
		}
		return lines;
	}

	static List<Component> describeCell(Task task, int ownedCount, CraftingPlanner.Plan<Item> singlePlan,
			@Nullable Craftability craftability, Set<Feature> features, VanillaRecipeIndex index) {
		boolean missingEnabled = features.contains(Feature.MISSING);
		boolean showSteps = features.contains(Feature.STEPS);
		var lines = new ArrayList<Component>();
		lines.add(amount(task.itemType(), task.requiredAmount()));
		if (ownedCount >= task.requiredAmount()) {
			if (!missingEnabled && !showSteps) return List.of();
			lines.add(label("owned").copy().withStyle(ChatFormatting.GREEN));
			return lines;
		}
		if (!missingEnabled && !showSteps && singlePlan.heat() == 0) return List.of();
		if (craftability == Craftability.DIRECT || craftability == Craftability.RECURSIVE) {
			lines.add(label("ready").copy().withStyle(ChatFormatting.GREEN));
			if (singlePlan.heat() > 0 || !singlePlan.missing().isEmpty()) return lines;
		} else if (singlePlan.missing().isEmpty() && singlePlan.fuelShortfall() == 0 && singlePlan.heat() > 0) {
			lines.add(label("smelt").copy().withStyle(ChatFormatting.AQUA));
		} else if (missingEnabled) {
			var missing = new HashMap<>(singlePlan.missing());
			if (singlePlan.fuelShortfall() > 0) {
				missing.merge(Items.COAL, coalNeeded(singlePlan, index.coalBurnTime()), Integer::sum);
			}
			var ordered = missing.entrySet().stream()
					.sorted(Map.Entry.<Item, Integer>comparingByValue().reversed()
							.thenComparing(e -> e.getKey().getDescriptionId()))
					.toList();
			lines.add(label(ordered.isEmpty() ? "ready" : "missing").copy().withStyle(ChatFormatting.GOLD));
			for (var entry : ordered) lines.add(amount(entry.getKey(), entry.getValue()));
		}
		if (!showSteps && singlePlan.heat() > 0) {
			lines.add(Component.translatable("bingoreloadedcompanion.plan.heat", singlePlan.heat() / 20));
			if (singlePlan.fuelShortfall() > 0) {
				lines.add(Component.translatable("bingoreloadedcompanion.plan.fuel",
						coalNeeded(singlePlan, index.coalBurnTime())));
			}
		}
		if (showSteps) {
			var route = formatSteps(singlePlan, index);
			for (int j = 0; j < Math.min(route.size(), 5); j++) {
				lines.add(route.get(j).copy().withStyle(ChatFormatting.GRAY));
			}
			if (route.size() > 5) lines.add(label(features.contains(Feature.PLANNER) ? "more" : "truncated"));
		}
		return lines.size() > 1 ? lines : List.of();
	}

	static Component chatAlert(List<ReadyHint> hints) {
		var ordered = hints.stream().sorted(Comparator.comparingInt(ReadyHint::crafts)).toList();
		var names = Component.empty();
		for (var hint : ordered) {
			if (!names.getSiblings().isEmpty()) names.append(", ");
			names.append(new ItemStack(hint.item()).getItemName()).append(" ×" + hint.missing());
		}
		return Component.translatable("bingoreloadedcompanion.crafting_hint", names).withStyle(ChatFormatting.GREEN);
	}

	private static Component amount(Item item, int count) {
		return new ItemStack(item).getHoverName().copy().append(" ×" + count);
	}
}
