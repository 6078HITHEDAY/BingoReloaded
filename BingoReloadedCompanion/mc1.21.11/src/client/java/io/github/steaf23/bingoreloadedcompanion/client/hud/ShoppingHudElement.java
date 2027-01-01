package io.github.steaf23.bingoreloadedcompanion.client.hud;

import io.github.steaf23.bingoreloadedcompanion.client.BingoReloadedCompanionClient;
import io.github.steaf23.bingoreloadedcompanion.client.ShoppingRow;
import io.github.steaf23.bingoreloadedcompanion.client.util.ScreenHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

public final class ShoppingHudElement implements HudElement {
	private final HudConfigManager hudConfig;
	private final BooleanSupplier suppressed;
	private final Supplier<Component> titleSupplier;
	private final Supplier<List<ShoppingRow>> rowsSupplier;

	public ShoppingHudElement(HudConfigManager hudConfig, BooleanSupplier suppressed,
			Supplier<Component> titleSupplier, Supplier<List<ShoppingRow>> rowsSupplier) {
		this.hudConfig = hudConfig;
		this.suppressed = suppressed;
		this.titleSupplier = titleSupplier;
		this.rowsSupplier = rowsSupplier;
	}

	public ShoppingHudElement(HudConfigManager hudConfig) {
		this(hudConfig, () -> false,
				() -> Component.translatable("bingoreloadedcompanion.plan.line"),
				() -> List.of(new ShoppingRow(Items.IRON_INGOT, 3), new ShoppingRow(Items.OAK_LOG, 2)));
	}

	@Override
	public void render(GuiGraphics drawContext, DeltaTracker renderTickCounter) {
		renderShopping(drawContext);
	}

	public void renderShopping(GuiGraphics g) {
		if (suppressed.getAsBoolean()) return;
		var shopping = rowsSupplier.get();
		if (shopping.isEmpty()) return;
		var id = BingoReloadedCompanionClient.SHOPPING;
		var placement = hudConfig.getHudPlacement(id);
		if (!placement.visible() || placement.transparency() <= 0) return;
		var rect = hudConfig.getUsedRectOfElement(id);
		var window = Minecraft.getInstance().getWindow();
		var font = Minecraft.getInstance().font;
		int rows = Math.min(4, shopping.size());
		int alpha = (int) (255 * placement.transparency());
		int white = ScreenHelper.addAlphaToColor(0xFFFFFF, alpha);
		int gold = ScreenHelper.addAlphaToColor(0xFFD766, alpha);
		var pose = g.pose();
		pose.pushMatrix();
		try {
			pose.translate(Math.max(0, Math.min(rect.x(), window.getGuiScaledWidth() - rect.width())),
					Math.max(0, Math.min(rect.y(), window.getGuiScaledHeight() - rect.height())));
			pose.scale(placement.scaleX() / window.getGuiScale(), placement.scaleY() / window.getGuiScale());
			g.fill(0, 0, 130, 16 + rows * 18, ScreenHelper.addAlphaToColor(0x101722, alpha * 3 / 4));
			g.drawString(font, titleSupplier.get(), 5, 4, gold);
			if (shopping.size() > rows) {
				String extra = "+" + (shopping.size() - rows);
				g.drawString(font, extra, 125 - font.width(extra), 4, white);
			}
			for (int i = 0; i < rows; i++) {
				var entry = shopping.get(i);
				var stack = entry.icon();
				String count = entry.count();
				int y = 15 + i * 18;
				int countX = 125 - font.width(count);
				g.renderItem(stack, 4, y);
				g.drawString(font, font.plainSubstrByWidth(entry.name().getString(), countX - 26), 23, y + 4, white);
				g.drawString(font, count, countX, y + 4, gold);
			}
		} finally {
			pose.popMatrix();
		}
	}
}
