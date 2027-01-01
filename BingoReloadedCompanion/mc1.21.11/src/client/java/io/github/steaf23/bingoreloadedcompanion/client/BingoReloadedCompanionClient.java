package io.github.steaf23.bingoreloadedcompanion.client;

import com.google.gson.JsonParseException;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.logging.LogUtils;
import io.github.steaf23.bingoreloadedcompanion.BingoReloadedCompanion;
import io.github.steaf23.bingoreloadedcompanion.card.BingoCard;
import io.github.steaf23.bingoreloadedcompanion.client.config.Feature;
import io.github.steaf23.bingoreloadedcompanion.client.hud.BingoCardHudElement;
import io.github.steaf23.bingoreloadedcompanion.client.hud.ConfigurableHudRegistry;
import io.github.steaf23.bingoreloadedcompanion.client.hud.HudConfigManager;
import io.github.steaf23.bingoreloadedcompanion.client.hud.HudInfo;
import io.github.steaf23.bingoreloadedcompanion.client.hud.HudPlacement;
import io.github.steaf23.bingoreloadedcompanion.client.hud.HudTimer;
import io.github.steaf23.bingoreloadedcompanion.network.ClientHelloPayload;
import io.github.steaf23.bingoreloadedcompanion.network.EditTaskListPayload;
import io.github.steaf23.bingoreloadedcompanion.network.ServerHotswapPayload;
import io.github.steaf23.bingoreloadedcompanion.network.ServerUpdateCardPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Set;

public class BingoReloadedCompanionClient implements ClientModInitializer {

	public static final Identifier BINGO_CARD_TASKS = ConfigurableHudRegistry.registerSubElement("bingocard", "tasks",
			new HudInfo(false, CardGrid.HUD_SIZE, CardGrid.HUD_SIZE),
			new HudPlacement(0.014, 0.1, true, 3.0f, 3.0f, 0.6));

	public static final Identifier BINGO_CARD_GAMEMODE = ConfigurableHudRegistry.registerSubElement("bingocard", "gamemode",
			new HudInfo(false, 128, 32),
			new HudPlacement(0, 0, true, 3.0f, 3.0f, 1.0));

	public static final Identifier SHOPPING = ConfigurableHudRegistry.registerSubElement("bingocard", "shopping",
			new HudInfo(false, 130, 88), new HudPlacement(0.77, 0.14, true, 2.0f, 2.0f, 0.95));

	private static CraftingHints hints;

	private static final Path FEATURES_PATH = FabricLoader.getInstance().getConfigDir()
			.resolve("bingoreloadedcompanion-features.json");
	private static Set<Feature> features = Set.of();

	public static Set<Feature> features() {
		return features;
	}

	public static void saveFeatures(Set<Feature> enabled) throws IOException {
		if (features.equals(enabled)) return;
		Feature.save(FEATURES_PATH, enabled);
		features = Set.copyOf(enabled);
		hints.configure(features);
	}

	public static int slotColor(Slot slot) {
		Feature feature = slot.container instanceof Inventory ? Feature.INVENTORY : Feature.CONTAINER;
		return features.contains(feature) ? hints.slotColor(slot.getItem()) : 0;
	}

	private static final HudConfigManager HUD_CONFIG = new HudConfigManager();

	public BingoReloadedCompanionClient() {
	}

	@Override
	public void onInitializeClient() {

		PayloadTypeRegistry.playC2S().register(ClientHelloPayload.ID, ClientHelloPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(EditTaskListPayload.ID, EditTaskListPayload.CODEC);

		PayloadTypeRegistry.playS2C().register(ServerUpdateCardPayload.ID, ServerUpdateCardPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(ServerHotswapPayload.ID, ServerHotswapPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(EditTaskListPayload.ID, EditTaskListPayload.CODEC);

		HUD_CONFIG.load();

		ClientTickEvents.END_CLIENT_TICK.register(new HudTimer());

		BingoCardHudElement cardElement = new BingoCardHudElement(HUD_CONFIG);
		hints = new CraftingHints(cardElement);
		try {
			features = Feature.load(FEATURES_PATH);
		} catch (IOException | JsonParseException error) {
			LogUtils.getLogger().warn("Could not load Bingo features, leaving helpers disabled", error);
		}
		hints.configure(features);
		ClientTickEvents.END_CLIENT_TICK.register(hints::tick);

		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(BingoReloadedCompanion.ADDON_ID, "card_display"), cardElement);

		ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
			if (screen instanceof AbstractContainerScreen<?> containerScreen) {
				cardElement.setRenderingInScreen(true);
				ScreenMouseEvents.allowMouseClick(screen).register((current, click) -> {
					if (click.button() != 0 || click.modifiers() != 0 || !features.contains(Feature.EXPAND)
							|| !features.contains(Feature.PLANNER) || client.player == null || client.player.isSpectator()
							|| !containerScreen.getMenu().getCarried().isEmpty() || hints.card() == null
							|| cardElement.cellAt(click.x(), click.y()) < 0) return true;
					current.onClose();
					client.setScreen(new PlanningScreen(hints));
					return false;
				});
				ScreenEvents.afterRender(screen).register((renderedScreen, drawContext, mouseX, mouseY, tickDelta) -> {

					cardElement.renderFromScreen(drawContext, tickDelta);
					cardElement.tooltip(drawContext, mouseX, mouseY);
				});
				ScreenEvents.remove(screen).register((renderedScreen) -> {
					cardElement.setRenderingInScreen(false);
				});
			}
		});

		ClientPlayConnectionEvents.JOIN.register(((handler, sender, client) -> {
			if (client.player == null) {
				return;
			}

			ClientHelloPayload payload = new ClientHelloPayload();
			if (ClientPlayNetworking.canSend(payload.type())) {
				ClientPlayNetworking.send(payload);
			}

		}));

		ClientPlayConnectionEvents.DISCONNECT.register(((handler, client) -> {
			if (client == null) {
				return;
			}

			cardElement.setCard(null);
			hints.disconnect();
		}));

		ClientPlayNetworking.registerGlobalReceiver(ServerUpdateCardPayload.ID,
				(payload, context) -> {
					BingoCard card = payload.getCard();
					if (card != null && !card.hasValidGrid()) card = null;
					cardElement.setCard(card);
					hints.setCard(card);
				});
		ClientPlayNetworking.registerGlobalReceiver(ServerHotswapPayload.ID,
				(payload, context) -> {
					cardElement.setHotswapHolders(payload.holders);
				});

		KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("bingoreloadedcompanion", "main"));
		KeyMapping openPlan = KeyBindingHelper.registerKeyBinding(new KeyMapping(
				"key.bingoreloadedcompanion.plan", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, category));
		KeyMapping toggleCardVisibility = KeyBindingHelper.registerKeyBinding(new KeyMapping(
				"key.bingoreloadedcompanion.toggle_card_visibility",
				InputConstants.Type.KEYSYM,
				GLFW.GLFW_KEY_R,
				category));

//		ClientPlayNetworking.registerGlobalReceiver(EditTaskListPayload.ID,
//				(payload, context) -> {
//					context.client().setScreen(new BingoCardTaskListScreen(Text.empty(), payload.tasks()));
//				});
//
//
//		KeyBinding binding2 = KeyBindingHelper.registerKeyBinding(new KeyBinding(
//				"key.bingoreloadedcompanion.test2",
//				InputUtil.Type.KEYSYM,
//				GLFW.GLFW_KEY_Y,
//				"category.bingoreloadedcompanion.test"));

//		List<Task> testTasks = new ArrayList<>();
//		for (int i = 0; i < 25; i++) {
//			testTasks.add(new Task(Task.TaskCompletion.INCOMPLETE, Identifier.of("bingoreloaded:item"), Items.PAPER, 1));
//		}
//		BingoCard testCard5x = new BingoCard(BingoGamemode.HOTSWAP, 5, testTasks);
//		BingoCard testCard3x = new BingoCard(BingoGamemode.REGULAR, 3, testTasks.subList(0, 9));
//
//		ClientTickEvents.END_CLIENT_TICK.register(c -> {
//			if (binding.wasPressed()) {
//				cardElement.setCard(testCard5x);
////				c.setScreen(new BingoCardTaskListScreen(Text.empty(), List.of(new ItemTask(Identifier.of("minecraft:polished_granite"), 5), new ItemTask(Identifier.of("minecraft:budding_amethyst"), 1))));
//			} else if (binding2.wasPressed()) {
//				cardElement.setCard(testCard3x);
//			}
//		});

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (openPlan.consumeClick() && features.contains(Feature.PLANNER) && hints.card() != null && client.screen == null
					&& client.player != null && !client.player.isSpectator()) {
				client.setScreen(new PlanningScreen(hints));
			}
			if (toggleCardVisibility.consumeClick()) {
				cardElement.setVisible(cardElement.isHidden());
			}
		});
	}

	public static HudConfigManager getHudConfig() {
		return HUD_CONFIG;
	}
}
