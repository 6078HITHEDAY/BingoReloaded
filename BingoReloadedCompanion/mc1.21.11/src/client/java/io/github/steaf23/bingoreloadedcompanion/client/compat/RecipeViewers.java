package io.github.steaf23.bingoreloadedcompanion.client.compat;

import com.mojang.logging.LogUtils;
import me.shedaniel.rei.api.client.view.ViewSearchBuilder;
import me.shedaniel.rei.api.common.entry.EntryStack;
import me.shedaniel.rei.api.common.entry.type.VanillaEntryTypes;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

public final class RecipeViewers {
	interface Viewer {
		void open(ItemStack stack, boolean uses);
	}

	static Viewer jei;
	private static final boolean HAS_REI = FabricLoader.getInstance().isModLoaded("roughlyenoughitems");

	private RecipeViewers() {}

	public static boolean available() {
		return jei != null || HAS_REI;
	}

	public static boolean open(ItemStack stack, boolean uses) {
		var client = Minecraft.getInstance();
		var parent = client.screen;
		try {
			if (jei != null) jei.open(stack, uses);
			else if (HAS_REI) Rei.open(stack, uses);
		} catch (RuntimeException | LinkageError error) {
			LogUtils.getLogger().warn("Could not open Bingo recipe viewer", error);
		}
		return client.screen != parent;
	}

	// Keep REI types out of classes loaded when the optional mod is absent.
	private static final class Rei {
		static void open(ItemStack stack, boolean uses) {
			var search = ViewSearchBuilder.builder();
			var entry = EntryStack.of(VanillaEntryTypes.ITEM, stack);
			if (uses) search.addUsagesFor(entry);
			else search.addRecipesFor(entry);
			search.open();
		}
	}
}
