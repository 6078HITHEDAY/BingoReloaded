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
import io.github.steaf23.bingoreloadedcompanion.client.hud.ShoppingHudElement;
import io.github.steaf23.bingoreloadedcompanion.client.util.WrappedTooltip;
import io.github.steaf23.bingoreloadedcompanion.network.ClientHelloPayload;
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

	private static CompanionSession session;
	private static BingoCardHudElement cardElement;
	private static ShoppingHudElement shoppingElement;
	private static final WrappedTooltip SCREEN_TOOLTIP = new WrappedTooltip();
	private static long syncedRevision = -1;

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
		session.configure(features);
		syncHud();
	}

	public static int slotColor(Slot slot) {
		if (cardElement != null && cardElement.isHidden()) return 0;
		return session.slotColor(slot);
	}

	private static final HudConfigManager HUD_CONFIG = new HudConfigManager();

	public BingoReloadedCompanionClient() {
	}

	@Override
	public void onInitializeClient() {

		PayloadTypeRegistry.playC2S().register(ClientHelloPayload.ID, ClientHelloPayload.CODEC);

		PayloadTypeRegistry.playS2C().register(ServerUpdateCardPayload.ID, ServerUpdateCardPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(ServerHotswapPayload.ID, ServerHotswapPayload.CODEC);

		HUD_CONFIG.load();

		ClientTickEvents.END_CLIENT_TICK.register(new HudTimer());

		cardElement = new BingoCardHudElement(HUD_CONFIG);
		session = new CompanionSession();
		shoppingElement = new ShoppingHudElement(HUD_CONFIG,
				() -> session.card() == null || cardElement.isHidden() || cardElement.isRenderingInScreen()
						|| !features.contains(Feature.SHOPPING),
				session::scopeTitle, session::shopping);
		try {
			features = Feature.load(FEATURES_PATH);
		} catch (IOException | JsonParseException error) {
			LogUtils.getLogger().warn("Could not load Bingo features, leaving helpers disabled", error);
		}
		session.configure(features);
		syncHud();
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			session.tick(client);
			if (syncedRevision != session.revision()) syncHud();
		});

		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(BingoReloadedCompanion.ADDON_ID, "card_display"), cardElement);
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(BingoReloadedCompanion.ADDON_ID, "shopping_display"), shoppingElement);

		ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
			if (screen instanceof AbstractContainerScreen<?> containerScreen) {
				cardElement.setRenderingInScreen(true);
				ScreenMouseEvents.allowMouseClick(screen).register((current, click) -> {
					if (click.button() != 0 || click.modifiers() != 0 || !Feature.canExpandFromHud(features)
							|| client.player == null || client.player.isSpectator()
							|| !containerScreen.getMenu().getCarried().isEmpty() || session.card() == null
							|| cardElement.cellAt(click.x(), click.y()) < 0) return true;
					current.onClose();
					client.setScreen(new PlanningScreen(session));
					return false;
				});
				ScreenEvents.afterRender(screen).register((renderedScreen, drawContext, mouseX, mouseY, tickDelta) -> {

					cardElement.renderFromScreen(drawContext, tickDelta);
					int cell = cardElement.cellAt(mouseX, mouseY);
					if (cell >= 0) {
						var details = session.details(cell);
						if (!details.isEmpty()) SCREEN_TOOLTIP.render(drawContext, details, mouseX, mouseY);
					}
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
			session.disconnect();
			syncHud();
		}));

		ClientPlayNetworking.registerGlobalReceiver(ServerUpdateCardPayload.ID,
				(payload, context) -> {
					BingoCard card = payload.getCard();
					if (card != null && !card.hasValidGrid()) card = null;
					cardElement.setCard(card);
					session.setCard(card);
					syncHud();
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

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (openPlan.consumeClick() && Feature.canOpenPlanner(features) && session.card() != null && client.screen == null
					&& client.player != null && !client.player.isSpectator()) {
				client.setScreen(new PlanningScreen(session));
			}
			if (toggleCardVisibility.consumeClick()) {
				cardElement.setVisible(cardElement.isHidden());
			}
		});
	}

	private static void syncHud() {
		if (cardElement == null || session == null) return;
		cardElement.setGlowEnabled(features.contains(Feature.GLOW));
		cardElement.setHighlights(session.highlights());
		cardElement.setRecommended(session.recommended());
		syncedRevision = session.revision();
	}

	public static HudConfigManager getHudConfig() {
		return HUD_CONFIG;
	}
}
