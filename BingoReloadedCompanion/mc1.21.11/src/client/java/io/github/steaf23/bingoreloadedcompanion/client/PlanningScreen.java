package io.github.steaf23.bingoreloadedcompanion.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.item.ItemStack;

import static io.github.steaf23.bingoreloadedcompanion.client.CraftingHints.label;

final class PlanningScreen extends Screen {
	private static final int GOLD = 0xFFFFD766;
	private static final int CYAN = 0xFF66EADD;
	private final CraftingHints hints;
	private int scroll;

	PlanningScreen(CraftingHints hints) {
		super(label("title"));
		this.hints = hints;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void tick() {
		if (hints.card() == null) onClose();
	}

	private int pitch() {
		return Math.min(25, (height - 64) / hints.card().size());
	}

	private int top() {
		return (height - Math.max(110, pitch() * hints.card().size())) / 2;
	}

	private int left() {
		return width / 2 - 10 - pitch() * hints.card().size();
	}

	private int cell(double x, double y) {
		double col = (x - left()) / pitch();
		double row = (y - top()) / pitch();
		int size = hints.card().size();
		if (col < 0 || row < 0 || col >= size || row >= size) return -1;
		return (int) row * size + (int) col;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
		if (hints.ready() && hints.card().size() > 0 && click.button() == 0) {
			int index = cell(click.x(), click.y());
			if (index >= 0 && hints.eligible(index)) {
				hints.toggle(index);
				scroll = 0;
				return true;
			}
		}
		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
		scroll -= (int) Math.signum(vertical);
		return true;
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
		super.render(g, mouseX, mouseY, delta);
		if (!hints.ready() || hints.card().size() <= 0) {
			g.drawCenteredString(font, label("waiting"), width / 2, height / 2, GOLD);
			return;
		}
		int size = hints.card().size();
		int step = pitch();
		int x0 = left(), y0 = top(), right = width / 2 + 8;
		int end = Math.min(width - 8, right + 175);
		int bottom = height - y0;
		g.fill(x0 - 7, y0 - 22, end + 6, bottom + 24, 0xEE101722);
		g.drawString(font, title, x0, y0 - 15, GOLD);
		g.drawString(font, hints.scope(), right, y0 - 15, CYAN);
		g.drawString(font, label("help"), x0, bottom + 8, 0xFFCCD6E2);
		int hovered = cell(mouseX, mouseY);
		for (int i = 0; i < hints.card().tasks().size(); i++) {
			var task = hints.card().tasks().get(i);
			int x = x0 + i % size * step, y = y0 + i / size * step;
			g.fill(x, y, x + step - 1, y + step - 1, hints.recommended(i) ? 0xFF614F28 : 0xFF273448);
			if (hints.recommended(i)) g.fill(x + 4, y, x + step - 5, y + 2, GOLD);
			int inset = (step - 16) / 2;
			var stack = new ItemStack(task.itemType(), task.requiredAmount());
			g.renderItem(stack, x + inset, y + inset);
			g.renderItemDecorations(font, stack, x + inset, y + inset);
			if (!hints.eligible(i)) g.fill(x, y, x + step - 1, y + step - 1, 0x99000000);
			if (task.completion().completed()) g.drawString(font, "✓", x + 1, y + 1, 0xFF88FF88);
			if (hints.selected(i) || hovered == i) {
				g.renderOutline(x, y, step - 1, step - 1, hints.selected(i) ? CYAN : -1);
			}
		}

		var list = hints.shopping();
		int rows = (bottom - y0) / 18;
		scroll = Math.clamp(scroll, 0, Math.max(0, list.size() - rows));
		if (list.isEmpty()) g.drawString(font, label("empty"), right, y0 + 4, 0xFFA8E6BA);
		if (list.size() > rows) {
			int track = rows * 18;
			int start = y0 + track * scroll / list.size();
			g.fill(end, y0, end + 2, y0 + track, 0xFF364356);
			g.fill(end, start, end + 2, start + track * rows / list.size(), CYAN);
		}
		for (int row = 0; row < rows && row + scroll < list.size(); row++) {
			var entry = list.get(row + scroll);
			var stack = new ItemStack(entry.getKey());
			int y = y0 + row * 18;
			String count = "×" + entry.getValue();
			int countX = end - font.width(count) - 5;
			g.renderItem(stack, right, y);
			g.drawString(font, font.plainSubstrByWidth(stack.getHoverName().getString(), countX - right - 23),
					right + 19, y + 4, -1);
			g.drawString(font, count, countX, y + 4, GOLD);
			if (mouseX >= right && mouseX < end && mouseY >= y && mouseY < y + 18) {
				g.setTooltipForNextFrame(stack.getHoverName(), mouseX, mouseY);
			}
		}
		if (hovered >= 0 && !hints.details(hovered).isEmpty()) {
			g.setComponentTooltipForNextFrame(font, hints.details(hovered), mouseX, mouseY);
		}
	}
}
