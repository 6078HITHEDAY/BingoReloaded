package io.github.steaf23.bingoreloadedcompanion.client.config;

import com.mojang.logging.LogUtils;
import io.github.steaf23.bingoreloadedcompanion.client.BingoReloadedCompanionClient;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.util.EnumMap;
import java.util.EnumSet;

final class FeatureScreen extends Screen {
	private final Screen parent;
	private final EnumSet<Feature> draft = EnumSet.noneOf(Feature.class);
	private final EnumMap<Feature, Button> toggles = new EnumMap<>(Feature.class);
	private boolean saveFailed;

	FeatureScreen(Screen parent) {
		super(text("title"));
		this.parent = parent;
		draft.addAll(BingoReloadedCompanionClient.features());
	}

	private static Component text(String key) {
		return Component.translatable("bingoreloadedcompanion.features." + key);
	}

	private Component caption(Feature feature) {
		boolean on = draft.contains(feature);
		return text(feature.key()).copy().append("  ").append(text(on ? "on" : "off").copy()
				.withStyle(on ? ChatFormatting.GREEN : ChatFormatting.GRAY));
	}

	@Override
	protected void init() {
		int column = Math.min(166, (width - 24) / 2);
		int left = width / 2 - column - 3;
		int top = height / 2 - 72;
		for (Feature feature : Feature.values()) {
			int index = feature.ordinal();
			var toggle = Button.builder(caption(feature), button -> {
				if (!draft.add(feature)) draft.remove(feature);
				button.setMessage(caption(feature));
			}).bounds(left + index % 2 * (column + 6), top + index / 2 * 23, column, 20)
					.tooltip(Tooltip.create(text(feature.key() + ".tip"))).build();
			toggles.put(feature, addRenderableWidget(toggle));
		}
		addRenderableWidget(Button.builder(text("disable"), button -> {
			draft.clear();
			toggles.forEach((feature, toggle) -> toggle.setMessage(caption(feature)));
		}).bounds(left, top + 144, column, 20).build());
		addRenderableWidget(Button.builder(text("layout"), button ->
				minecraft.setScreen(new BingoConfigScreen(this, BingoReloadedCompanionClient.getHudConfig())))
				.bounds(width / 2 + 3, top + 144, column, 20).build());
		addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, button -> onClose())
				.bounds(left, top + 168, column, 20).build());
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> {
			try {
				BingoReloadedCompanionClient.saveFeatures(draft);
				onClose();
			} catch (IOException error) {
				saveFailed = true;
				LogUtils.getLogger().error("Unable to save Bingo features", error);
			}
		}).bounds(width / 2 + 3, top + 168, column, 20).build());
	}

	@Override
	public void onClose() {
		minecraft.setScreen(parent);
	}

	@Override
	public void render(GuiGraphics graphics, int x, int y, float delta) {
		super.render(graphics, x, y, delta);
		graphics.drawCenteredString(font, title, width / 2, height / 2 - 108, 0xFFFFD766);
		graphics.drawCenteredString(font, text(saveFailed ? "error" : "hint"), width / 2, height / 2 - 93,
				saveFailed ? 0xFFFF7777 : 0xFFBBC7D8);
	}
}
