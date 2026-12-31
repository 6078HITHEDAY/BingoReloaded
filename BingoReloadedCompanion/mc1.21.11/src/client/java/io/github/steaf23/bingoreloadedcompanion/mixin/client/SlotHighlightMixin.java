package io.github.steaf23.bingoreloadedcompanion.mixin.client;

import io.github.steaf23.bingoreloadedcompanion.client.BingoReloadedCompanionClient;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerScreen.class)
abstract class SlotHighlightMixin {
	// The container has already applied its offset, including recipe book shifts.
	@Inject(method = "renderSlot", at = @At("TAIL"))
	private void bingoHighlight(GuiGraphics graphics, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
		if (!slot.isActive() || !slot.hasItem()) return;
		int color = BingoReloadedCompanionClient.slotColor(slot);
		if (color != 0) graphics.renderOutline(slot.x, slot.y, 16, 16, color);
	}
}
