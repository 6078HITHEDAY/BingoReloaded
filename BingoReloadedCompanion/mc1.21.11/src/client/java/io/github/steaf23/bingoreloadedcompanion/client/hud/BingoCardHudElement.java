package io.github.steaf23.bingoreloadedcompanion.client.hud;

import com.google.common.collect.ImmutableList;
import io.github.steaf23.bingoreloadedcompanion.card.BingoCard;
import io.github.steaf23.bingoreloadedcompanion.card.HotswapTaskHolder;
import io.github.steaf23.bingoreloadedcompanion.card.Task;
import io.github.steaf23.bingoreloadedcompanion.client.CardGrid;
import io.github.steaf23.bingoreloadedcompanion.client.Craftability;
import net.minecraft.util.Util;
import io.github.steaf23.bingoreloadedcompanion.client.ExtraMath;
import io.github.steaf23.bingoreloadedcompanion.client.TextColorGradient;
import io.github.steaf23.bingoreloadedcompanion.client.util.ScreenHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3x2fStack;

import java.util.List;
import java.util.Map;

public class BingoCardHudElement implements HudElement {

	private List<ItemStack> icons = List.of();
	private List<Integer> recommended = List.of();

	private ItemStack taskIcon(int index) {
		return icons.get(index);
	}

	public void setRecommended(List<Integer> recommended) {
		this.recommended = recommended;
	}

	public int cellAt(double mouseX, double mouseY) {
		var placement = hudConfig.getHudPlacement(TASKS_ELEMENT);
		if (card == null || isHidden() || !placement.visible() || placement.transparency() <= 0
				|| placement.scaleX() <= 0 || placement.scaleY() <= 0) return -1;
		var rect = hudConfig.getUsedRectOfElement(TASKS_ELEMENT);
		int scale = Minecraft.getInstance().getWindow().getGuiScale();
		return CardGrid.cell((mouseX - rect.x()) * scale / placement.scaleX(),
				(mouseY - rect.y()) * scale / placement.scaleY(), card.size());
	}

	private Map<Task, Craftability> highlights = Map.of();

	public void setHighlights(Map<Task, Craftability> highlights) {
		this.highlights = Map.copyOf(highlights);
	}

	private static final Identifier GAMEMODE_LOGOS = Identifier.parse("bingoreloadedcompanion:textures/gui/gamemode_logos.png");
	private static final Identifier TASK_BACKGROUND = Identifier.parse("bingoreloadedcompanion:textures/gui/sprites/task_background.png");
	private static final Identifier TASK_BACKGROUND_ADVANCEMENT = Identifier.parse("bingoreloadedcompanion:textures/gui/sprites/task_background_advancement.png");
	private static final Identifier TASK_BACKGROUND_STATISTIC = Identifier.parse("bingoreloadedcompanion:textures/gui/sprites/task_background_statistic.png");
	private static final Identifier TASK_BACKGROUND_HOTSWAP = Identifier.parse("bingoreloadedcompanion:textures/gui/sprites/task_background_hotswap.png");
	private static final Identifier TASK_ADVANCEMENT_ICON = Identifier.parse("bingoreloadedcompanion:textures/gui/sprites/task_advancement_icon.png");
	private static final Identifier TASK_STATISTIC_ICON = Identifier.parse("bingoreloadedcompanion:textures/gui/sprites/task_statistic_icon.png");
	private static final Identifier TASK_COMPLETED_OVERLAY = Identifier.parse("bingoreloadedcompanion:textures/gui/sprites/task_completed_overlay.png");

	private static final Integer RECOVERY_COLOR = TextColor.parseColor("#5cb1ff").getOrThrow().getValue();
	private static final TextColorGradient HOTSWAP_EXPIRATION_GRADIENT = new TextColorGradient()
			.addColor(TextColor.parseColor("#ffffff").getOrThrow(), 0.00f)
			.addColor(TextColor.parseColor("#3cff00").getOrThrow(), 0.05f)
			.addColor(TextColor.parseColor("#ffd200").getOrThrow(), 0.25f)
			.addColor(TextColor.parseColor("#e85e21").getOrThrow(), 0.5f)
			.addColor(TextColor.parseColor("#750e0e").getOrThrow(), 0.8f)
			.addColor(TextColor.fromLegacyFormat(ChatFormatting.DARK_GRAY), 1.0f);

	private final HudConfigManager hudConfig;
	private @Nullable BingoCard card;
	private @Nullable ImmutableList<HotswapTaskHolder> hotswapTaskHolders;
	private long lastHotswapUpdateTick = 0;

	boolean visible = true;
	boolean renderingInScreen = false;

	private static final Identifier TASKS_ELEMENT = Identifier.parse("bingoreloadedcompanion:hud/bingocard/tasks");
	private static final Identifier GAMEMODE_ELEMENT = Identifier.parse("bingoreloadedcompanion:hud/bingocard/gamemode");

	public BingoCardHudElement(HudConfigManager hudConfig) {
		this.hudConfig = hudConfig;
	}

	private final CompletionGlow glow = new CompletionGlow();

	public void setGlowEnabled(boolean enabled) {
		glow.setEnabled(enabled);
	}

	public void setCard(@Nullable BingoCard card) {
		if (card != null && !card.hasValidGrid()) card = null;
		if (card != null && card.equals(this.card)) return;
		glow.update(this.card, card, Util.getMillis());
		this.card = card;
		icons = card == null ? List.of() : card.tasks().stream()
				.map(task -> task.itemType() == null ? ItemStack.EMPTY : new ItemStack(task.itemType(), task.requiredAmount()))
				.toList();
		if (card == null) {
			hotswapTaskHolders = null;
		}
	}

	public void setVisible(boolean visible) {
		if (card == null) return;

		this.visible = visible;
	}

	public boolean isHidden() {
		return !visible;
	}

	public void setHotswapHolders(ImmutableList<HotswapTaskHolder> holders) {
		this.hotswapTaskHolders = holders;
		lastHotswapUpdateTick = HudTimer.getTicks();
	}

	public void renderFromScreen(GuiGraphics drawContext, float tickDelta) {
		if (!renderingInScreen) {
			return;
		}
		renderElement(drawContext, tickDelta);
	}

	@Override
	public void render(GuiGraphics drawContext, DeltaTracker renderTickCounter) {
		if (renderingInScreen) {
			return;
		}
		renderElement(drawContext, renderTickCounter.getGameTimeDeltaTicks());
	}

	public void setRenderingInScreen(boolean renderingInScreen) {
		this.renderingInScreen = renderingInScreen;
	}

	public boolean isRenderingInScreen() {
		return renderingInScreen;
	}

	public void renderElement(GuiGraphics drawContext, float tickDelta) {
		if (card == null || isHidden()) {
			return;
		}

		HudPlacement tasksPlacement = hudConfig.getHudPlacement(TASKS_ELEMENT);
		if (tasksPlacement.visible()) {
			renderTasks(drawContext, tickDelta);
		}

		HudPlacement bannerPlacement = hudConfig.getHudPlacement(GAMEMODE_ELEMENT);
		if (bannerPlacement.visible()) {
			renderBanner(drawContext, tickDelta);
		}
	}

	private void renderTasks(GuiGraphics context, float tickDelta) {

		HudConfigManager.Rect tasksRect = hudConfig.getUsedRectOfElement(TASKS_ELEMENT);
		HudPlacement placement = hudConfig.getHudPlacement(TASKS_ELEMENT);

		float scaleFactorX = 1.0f / Minecraft.getInstance().getWindow().getGuiScale() * placement.scaleX();
		float scaleFactorY = 1.0f / Minecraft.getInstance().getWindow().getGuiScale() * placement.scaleY();

		Matrix3x2fStack matrices = context.pose();
		matrices.pushMatrix();
		try {
			matrices.translate(tasksRect.x(), tasksRect.y());
			matrices.scale(scaleFactorX, scaleFactorY);
			matrices.translate(-tasksRect.x(), -tasksRect.y());

			long now = Util.getMillis();
			int taskIdx = 0;
			for (int y = 0; y < card.size(); y++) {
				for (int x = 0; x < card.size(); x++) {
					int xStart = tasksRect.x() + CardGrid.position(x, card.size());
					int yStart = tasksRect.y() + CardGrid.position(y, card.size());

					Task task = card.tasks().get(taskIdx);
					HotswapTaskHolder holder = null;
					if (hotswapTaskHolders != null && taskIdx < hotswapTaskHolders.size()) {
						holder = hotswapTaskHolders.get(taskIdx);
					}
					renderTask(context, task, taskIcon(taskIdx), xStart, yStart, holder, tickDelta, placement.transparency());
					if (recommended.contains(taskIdx)) {
						context.fill(xStart + 1, yStart + 1, xStart + 20, yStart + 20,
								ScreenHelper.addAlphaToColor(0xFFD457, (int) (64 * placement.transparency())));
						context.fill(xStart + 7, yStart + 1, xStart + 14, yStart + 3,
								ScreenHelper.addAlphaToColor(0xFFDF60, (int) (255 * placement.transparency())));
					}
					int alpha = (int) (glow.alpha(taskIdx, now) * placement.transparency());
					if (alpha > 0) {
						context.renderOutline(xStart, yStart, 21, 21, ScreenHelper.addAlphaToColor(0x83FFB0, alpha));
					}
					taskIdx++;
				}
			}
		} finally {
			matrices.popMatrix();
		}
	}

	private void renderBanner(GuiGraphics context, float tickDelta) {

		HudConfigManager.Rect gamemodeRect = hudConfig.getUsedRectOfElement(GAMEMODE_ELEMENT);
		HudPlacement placement = hudConfig.getHudPlacement(GAMEMODE_ELEMENT);

		float scaleFactorX = 1.0f / Minecraft.getInstance().getWindow().getGuiScale() * placement.scaleX();
		float scaleFactorY = 1.0f / Minecraft.getInstance().getWindow().getGuiScale() * placement.scaleY();

		Matrix3x2fStack matrices = context.pose();
		matrices.pushMatrix();
		try {
			matrices.translate(gamemodeRect.x(), gamemodeRect.y());
			matrices.scale(scaleFactorX, scaleFactorY);
			matrices.translate(-gamemodeRect.x(), -gamemodeRect.y());

			int textureIndex = card.mode().getIndex();
			int gamemodeBannerSizeX = 128;
			int gamemodeBannerSizeY = 32;
			int gamemodeStartX = gamemodeRect.x();
			int gamemodeStartY = gamemodeRect.y();
			context.blit(RenderPipelines.GUI_TEXTURED, GAMEMODE_LOGOS, gamemodeStartX, gamemodeStartY,
					0, textureIndex * gamemodeBannerSizeY, gamemodeBannerSizeX, gamemodeBannerSizeY,
					gamemodeBannerSizeX, gamemodeBannerSizeY, 128, 160, ScreenHelper.addAlphaToColor(0xFFFFFF, (int)(255 * placement.transparency())));
		} finally {
			matrices.popMatrix();
		}
	}

	private void renderTask(GuiGraphics drawContext, @NotNull Task task, ItemStack stack, int x, int y, @Nullable HotswapTaskHolder hotswapContext, float delta, double transparency) {

		boolean hotswapRecovering = hotswapContext != null && hotswapContext.recovering();
		boolean hotswapExpires = hotswapContext != null && hotswapContext.expires();

		int borderX = x;
		int borderY = y;
		int taskX = x + 2;
		int taskY = y + 2;

		String taskType = task.taskType().toString();
		// Task background
		Task.TaskCompletion completion = task.completion();
		if (hotswapRecovering) {
			float predictedTime = hotswapContext.currentTimeSeconds() - ((HudTimer.getTicks() - lastHotswapUpdateTick) / 20.0f) + delta;
			int color = ScreenHelper.addAlphaToColor(RECOVERY_COLOR, 255);
			renderHotswapBackground(drawContext, (int) hotswapContext.totalTimeSeconds(), predictedTime, borderX, borderY, color, false);
			return;
		} else if (hotswapExpires) {
			float predictedTime = hotswapContext.currentTimeSeconds() - ((HudTimer.getTicks() - lastHotswapUpdateTick) / 20.0f) + delta;
			int color = ScreenHelper.addAlphaToColor(HOTSWAP_EXPIRATION_GRADIENT.sample(1 - predictedTime / hotswapContext.totalTimeSeconds()).getValue(), 200);
			renderHotswapBackground(drawContext, (int) hotswapContext.totalTimeSeconds(), predictedTime, borderX, borderY, color, true);
		} else {
			Identifier backgroundTexture = switch (taskType) {
				case "bingoreloaded:advancement" -> TASK_BACKGROUND_ADVANCEMENT;
				case "bingoreloaded:statistic" -> TASK_BACKGROUND_STATISTIC;
				default -> TASK_BACKGROUND;
			};

			drawContext.blit(RenderPipelines.GUI_TEXTURED, backgroundTexture, borderX, borderY, 0, 0, 21, 21, 21, 21, ScreenHelper.addAlphaToColor(0xFFFFFF, (int)(255 * transparency)));
		}

		// Outline the frame, keeping the item, quantity and hotswap timer visible.
		if (!completion.completed()) {
			var highlight = highlights.get(task);
			if (highlight != null) {
				int color = ScreenHelper.addAlphaToColor(highlight.color(), (int) (255 * transparency));
				drawContext.renderOutline(borderX - 1, borderY - 1, 23, 23, color);
				drawContext.renderOutline(borderX, borderY, 21, 21, color);
			}
		}

		// Completion overlay
		if (completion.completed()) {
			drawContext.blit(RenderPipelines.GUI_TEXTURED, TASK_COMPLETED_OVERLAY, borderX, borderY, 0, 0, 21, 21, 21, 21, ScreenHelper.addAlphaToColor(completion.teamColor(), 255));
		}

		// Actual item representation of the task
		drawContext.renderItem(stack, taskX, taskY);

		// Draw statistic/ advancement overlay sprite last
		switch (taskType) {
			case "bingoreloaded:advancement" -> {
				drawContext.blit(RenderPipelines.GUI_TEXTURED, TASK_ADVANCEMENT_ICON, borderX, borderY, 0, 0, 21, 24, 21, 24);
			}
			case "bingoreloaded:statistic" -> {
				drawContext.blit(RenderPipelines.GUI_TEXTURED, TASK_STATISTIC_ICON, borderX, borderY, 0, 0, 21, 24, 21, 24);
			}
		}

		// Lastly draw the required amount of the task.
		Font textRenderer = Minecraft.getInstance().font;
		drawContext.renderItemDecorations(textRenderer, stack, taskX, taskY);
	}

	private void renderHotswapBackground(GuiGraphics context, float startTime, float currentTime, int x, int y, int color, boolean reverse) {
		int frameWidth = 21;
		int frameHeight = 21;
		int totalFrames = 62;

		int currentFrame = (int)ExtraMath.map(currentTime, 0, startTime, 0, totalFrames);
		currentFrame = reverse ? totalFrames - currentFrame : currentFrame;
		context.blit(RenderPipelines.GUI_TEXTURED, TASK_BACKGROUND_HOTSWAP, x, y, currentFrame * frameWidth, frameHeight, frameWidth, frameHeight, frameWidth * totalFrames, frameHeight, color);
	}
}
