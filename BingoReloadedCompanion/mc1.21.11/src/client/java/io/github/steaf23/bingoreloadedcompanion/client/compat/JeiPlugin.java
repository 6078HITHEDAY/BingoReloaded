package io.github.steaf23.bingoreloadedcompanion.client.compat;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.resources.Identifier;

public final class JeiPlugin implements IModPlugin {
	@Override
	public Identifier getPluginUid() {
		return Identifier.fromNamespaceAndPath("bingoreloadedcompanion", "planner");
	}

	@Override
	public void onRuntimeAvailable(IJeiRuntime runtime) {
		RecipeViewers.jei = (stack, uses) -> {
			var role = uses ? RecipeIngredientRole.INPUT : RecipeIngredientRole.OUTPUT;
			var focus = runtime.getJeiHelpers().getFocusFactory().createFocus(role, VanillaTypes.ITEM_STACK, stack);
			runtime.getRecipesGui().show(focus);
		};
	}

	@Override
	public void onRuntimeUnavailable() {
		RecipeViewers.jei = null;
	}
}
