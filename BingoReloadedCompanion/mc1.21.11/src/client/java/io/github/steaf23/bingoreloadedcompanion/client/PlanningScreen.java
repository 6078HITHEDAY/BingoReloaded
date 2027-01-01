package io.github.steaf23.bingoreloadedcompanion.client;

import io.github.steaf23.bingoreloadedcompanion.client.compat.RecipeViewers;
import io.github.steaf23.bingoreloadedcompanion.client.util.WrappedTooltip;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

import static io.github.steaf23.bingoreloadedcompanion.client.PlanFormatter.label;

final class PlanningScreen extends Screen {
	private static final int GOLD = 0xFFFFD766;
	private static final int CYAN = 0xFF66EADD;
	private final CompanionSession session;
	private final WrappedTooltip tooltip = new WrappedTooltip();
	private int scroll;
	private boolean showSteps;
	private List<Component> displayedPath;
	private final List<FormattedCharSequence> lines = new ArrayList<>();
	private int pathWidth;

	private PlanningLayout layout() {
		return new PlanningLayout(width, height, session.card().size());
	}

	PlanningScreen(CompanionSession session) {
		super(label("title"));
		this.session = session;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void tick() {
		if (session.card() == null) onClose();
	}

	private ShoppingHit shoppingWindow(int offset) {
		return layout().shoppingWindow(offset, session.shopping().size());
	}

	private long noticeUntil;

	private boolean lookup(double x, double y, boolean uses) {
		if (!RecipeViewers.available() || !session.ready() || session.card().size() <= 0) return false;
		int index = layout().cellAt(x, y);
		ItemStack stack;
		if (index >= 0) {
			if (index >= session.card().tasks().size() || !session.eligible(index)) return false;
			stack = new ItemStack(session.card().tasks().get(index).itemType());
		} else {
			var list = session.shopping();
			int row = shoppingWindow(scroll).index(x, y);
			if (showSteps || row < 0) return false;
			stack = list.get(row).icon().copy();
		}
		noticeUntil = RecipeViewers.open(stack, uses) ? 0 : net.minecraft.util.Util.getMillis() + 1800;
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent key) {
		if (key.modifiers() == 0 && (key.key() == GLFW.GLFW_KEY_R || key.key() == GLFW.GLFW_KEY_U)) {
			var mouse = minecraft.mouseHandler;
			var window = minecraft.getWindow();
			if (lookup(mouse.getScaledXPos(window), mouse.getScaledYPos(window), key.key() == GLFW.GLFW_KEY_U)) return true;
		}
		return super.keyPressed(key);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
		if (click.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT && lookup(click.x(), click.y(), false)) return true;
		if (session.ready() && session.card().size() > 0 && click.button() == 0) {
			var layout = layout();
			if (layout.overReset(click.x(), click.y(), session.selectionCount())) {
				session.clearSelection();
				scroll = 0;
				return true;
			}
			if (layout.overSwitch(click.x(), click.y(), session.showSteps())) {
				showSteps = !showSteps;
				scroll = 0;
				return true;
			}
			int index = layout.cellAt(click.x(), click.y());
			if (index >= 0 && session.eligible(index)) {
				session.toggle(index);
				scroll = 0;
				return true;
			}
		}
		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
		if (!session.ready() || session.card().size() <= 0) return false;
		int delta = -(int) Math.signum(vertical);
		if (showSteps) scroll = PlanningLayout.clampScroll(scroll + delta, lines.size(), layout().stepRows());
		else scroll = shoppingWindow(scroll).scrollBy(delta);
		return true;
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
		super.render(g, mouseX, mouseY, delta);
		if (!session.ready() || session.card().size() <= 0) {
			g.drawCenteredString(font, label("waiting"), width / 2, height / 2, GOLD);
			return;
		}
		var layout = layout();
		int size = session.card().size();
		int step = layout.pitch();
		int x0 = layout.left(), y0 = layout.top(), right = layout.rightX();
		int end = layout.endX();
		int bottom = layout.bottom();
		g.fill(x0 - 7, y0 - 22, end + 6, bottom + 24, 0xEE101722);
		int total = session.card().tasks().size();
		int done = (int) session.card().tasks().stream().filter(t -> t.completion().completed()).count();
		g.drawString(font, "Bingo  " + done + "/" + total, x0, y0 - 16, GOLD);
		int track = size * step - 1;
		g.fill(x0, y0 - 5, x0 + track, y0 - 3, 0xFF364356);
		g.fill(x0, y0 - 5, x0 + track * done / total, y0 - 3, 0xFF88FF88);
		g.drawString(font, font.plainSubstrByWidth(session.scopeTitle().getString(), end - right - (session.showSteps() ? 46 : 0)), right, y0 - 15, CYAN);
		if (session.showSteps()) {
			g.fill(end - 44, y0 - 19, end, y0 - 3, layout.overSwitch(mouseX, mouseY, true) ? 0xFF406471 : 0xFF263C51);
			g.drawCenteredString(font, label(showSteps ? "list" : "steps"), end - 22, y0 - 15, -1);
		}
		boolean notice = net.minecraft.util.Util.getMillis() < noticeUntil;
		var help = label(notice ? "no_result" : RecipeViewers.available() ? "viewer_help" : "help");
		int helpStart = x0;
		if (session.selectionCount() > 0) {
			g.fill(x0, bottom + 3, x0 + 64, bottom + 20, layout.overReset(mouseX, mouseY, session.selectionCount()) ? 0xFF406471 : 0xFF263C51);
			g.drawCenteredString(font, label("reset").copy().append(" " + session.selectionCount()), x0 + 32, bottom + 8, CYAN);
			helpStart += 68;
		}
		if (font.width(help) > end - helpStart && !notice) {
			help = label(RecipeViewers.available() ? "short_viewer" : "short_help");
		}
		g.drawCenteredString(font, help, (helpStart + end) / 2, bottom + 8, notice ? GOLD : 0xFFCCD6E2);
		int hovered = layout.cellAt(mouseX, mouseY);
		for (int i = 0; i < session.card().tasks().size(); i++) {
			var task = session.card().tasks().get(i);
			int x = x0 + i % size * step, y = y0 + i / size * step;
			g.fill(x, y, x + step - 1, y + step - 1, session.recommended(i) ? 0xFF614F28 : 0xFF273448);
			if (session.recommended(i)) g.fill(x + 4, y, x + step - 5, y + 2, GOLD);
			int inset = (step - 16) / 2;
			var stack = session.taskIcon(i);
			g.renderItem(stack, x + inset, y + inset);
			g.renderItemDecorations(font, stack, x + inset, y + inset);
			if (!session.eligible(i)) g.fill(x, y, x + step - 1, y + step - 1, 0x99000000);
			if (task.completion().completed()) {
				g.fill(x, y, x + step - 1, y + step - 1, 0x403BBA78);
				g.drawString(font, "✓", x + 1, y + 1, 0xFF88FF88);
			}
			if (session.selected(i) || hovered == i) {
				g.renderOutline(x, y, step - 1, step - 1, session.selected(i) ? CYAN : -1);
			}
		}

		if (showSteps) renderSteps(g, right, y0, end, bottom);
		else renderList(g, mouseX, mouseY);
		if (hovered >= 0) {
			var details = session.details(hovered);
			if (!details.isEmpty()) tooltip.render(g, details, mouseX, mouseY);
			else {
				var task = session.card().tasks().get(hovered);
				var icon = session.taskIcon(hovered);
				var name = icon.isEmpty() ? Component.literal(task.taskType().getPath()) : icon.getHoverName().copy();
				if (task.completion().completed()) {
					name.append(" ✓ " + task.completion().completedByPlayer());
				}
				g.setTooltipForNextFrame(name, mouseX, mouseY);
			}
		}
	}

	private void renderSteps(GuiGraphics g, int right, int y0, int end, int bottom) {
		if (displayedPath != session.steps() || pathWidth != end - right) {
			displayedPath = session.steps();
			pathWidth = end - right;
			lines.clear();
			int index = 1;
			for (var step : displayedPath) {
				lines.addAll(font.split(Component.literal(index++ + ". ").append(step), pathWidth - 5));
			}
		}
		if (lines.isEmpty()) g.drawString(font, label("no_steps"), right, y0 + 4, CYAN);
		int rows = layout().stepRows();
		scroll = PlanningLayout.clampScroll(scroll, lines.size(), rows);
		scrollbar(g, y0, end, rows, 12, lines.size());
		for (int i = 0; i < rows && scroll + i < lines.size(); i++) {
			g.drawString(font, lines.get(scroll + i), right, y0 + i * 12, -1);
		}
	}

	private void scrollbar(GuiGraphics g, int y0, int end, int rows, int spacing, int count) {
		if (count <= rows) return;
		int track = rows * spacing;
		int start = y0 + track * scroll / count;
		g.fill(end, y0, end + 2, y0 + track, 0xFF364356);
		g.fill(end, start, end + 2, start + Math.max(1, track * rows / count), CYAN);
	}

	private void renderList(GuiGraphics g, int mouseX, int mouseY) {
		var list = session.shopping();
		var window = shoppingWindow(scroll);
		int right = window.left(), end = window.right(), y0 = window.top(), rows = window.rows();
		scroll = window.scroll();
		int hovered = window.index(mouseX, mouseY);
		scrollbar(g, y0, end, rows, ShoppingHit.HEIGHT, list.size());
		if (list.isEmpty()) g.drawString(font, label("empty"), right, y0 + 4, 0xFFA8E6BA);
		for (int row = 0; row < rows && row + scroll < list.size(); row++) {
			var entry = list.get(row + scroll);
			var stack = entry.icon();
			int y = y0 + row * ShoppingHit.HEIGHT;
			String count = entry.count();
			int countX = end - font.width(count) - 5;
			g.renderItem(stack, right, y);
			g.drawString(font, font.plainSubstrByWidth(entry.name().getString(), countX - right - 23),
					right + 19, y + 4, -1);
			g.drawString(font, count, countX, y + 4, GOLD);
			if (hovered == row + scroll) {
				g.setTooltipForNextFrame(entry.name(), mouseX, mouseY);
			}
		}
	}
}
