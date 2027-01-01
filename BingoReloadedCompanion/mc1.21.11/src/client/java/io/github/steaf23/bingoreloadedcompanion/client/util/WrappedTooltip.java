package io.github.steaf23.bingoreloadedcompanion.client.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

public final class WrappedTooltip {
	private List<Component> lastLines = List.of();
	private List<FormattedCharSequence> wrapped = List.of();
	private Language tooltipLanguage;
	private int tooltipWidth, tooltipLimit;

	public void render(GuiGraphics graphics, List<Component> lines, int x, int y) {
		var client = Minecraft.getInstance();
		int width = Math.min(320, client.getWindow().getGuiScaledWidth() - 40);
		int limit = Math.max(2, (client.getWindow().getGuiScaledHeight() - 32) / 10);
		if (lastLines != lines || tooltipWidth != width || tooltipLimit != limit || tooltipLanguage != Language.getInstance()) {
			var next = lines.stream().flatMap(line -> client.font.split(line, width).stream()).limit(limit + 1)
					.collect(java.util.stream.Collectors.toCollection(ArrayList::new));
			if (next.size() > limit) {
				next.removeLast();
				next.set(limit - 1, Component.translatable("bingoreloadedcompanion.plan.truncated").getVisualOrderText());
			}
			lastLines = lines;
			tooltipWidth = width;
			tooltipLimit = limit;
			tooltipLanguage = Language.getInstance();
			wrapped = next;
		}
		graphics.setTooltipForNextFrame(client.font, wrapped, x, y);
	}

	public void clear() {
		lastLines = List.of();
		wrapped = List.of();
		tooltipLanguage = null;
		tooltipWidth = 0;
		tooltipLimit = 0;
	}
}
