package org.luckyraven.gangland.shop.admin.view;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemFactory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.luckyraven.gangland.shop.config.ShopUiSettings;
import org.luckyraven.keystone.cooldown.CooldownService;
import org.luckyraven.keystone.inventory.InventoryService;
import org.luckyraven.keystone.inventory.chest.ChestMenu;
import org.luckyraven.keystone.inventory.flow.MenuFlow;
import org.luckyraven.keystone.inventory.prompt.PromptResponse;
import org.luckyraven.keystone.inventory.prompt.RecordingTextPrompts;
import org.luckyraven.keystone.inventory.prompt.TextPrompt;
import org.luckyraven.keystone.inventory.prompt.TextPrompts;
import org.luckyraven.keystone.item.ItemRefresherRegistry;
import org.luckyraven.keystone.shop.BarterCategory;
import org.luckyraven.keystone.shop.EntryKind;
import org.luckyraven.keystone.shop.SellCategory;
import org.luckyraven.keystone.shop.ShopDefinition;
import org.luckyraven.keystone.shop.message.ShopDisplayResolver;
import org.luckyraven.keystone.shop.message.ShopMessageContract;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.luckyraven.keystone.util.ChatUtil;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The four text prompts of the shop admin flow ({@link PriceEditorView}, {@link ShopAdminView}), clicked in a real
 * {@link MenuFlow}. No scheduled task runs here, so the panel comes back only when {@code onClose} itself opens it.
 */
@DisplayName("Shop admin flow - prices, multipliers and categories are asked through the text prompts")
class ShopAdminFlowPromptTest {

	private static final int SLOT_PRICE        = 31;
	private static final int SLOT_MODE         = 40;
	private static final int SLOT_ADD_CATEGORY = 46;

	private static final int MAX_MULTIPLIER = 64;

	private final RecordingTextPrompts prompts = new RecordingTextPrompts();
	private final Player               admin   = mock(Player.class);

	private BukkitStatics                  bukkit;
	private ShopAdminFlowSession           session;
	private MenuFlow<ShopAdminFlowSession> flow;
	private ChestMenu                      asked;

	@BeforeEach
	void setUp() {
		bukkit = BukkitStatics.install();
		bukkit.statics().when(Bukkit::getItemFactory).thenReturn(mock(ItemFactory.class));
		// XMaterial$Data's static initialiser parses the NMS version out of the server's version string; a null one
		// would fail it for the rest of the fork.
		when(bukkit.server().getVersion()).thenReturn("git-Paper-1 (MC: 1.21.1)");
		bukkit.statics().when(Bukkit::getVersion).thenReturn("git-Paper-1 (MC: 1.21.1)");
		bukkit.statics().when(Bukkit::getBukkitVersion).thenReturn("1.21.1-R0.1-SNAPSHOT");
		bukkit.statics().when(() -> Bukkit.createInventory(any(InventoryHolder.class), anyInt(), anyString()))
		      .thenAnswer(invocation -> {
			      Inventory inventory = mock(Inventory.class);
			      when(inventory.getSize()).thenReturn(invocation.getArgument(1));
			      return inventory;
		      });
		doReturn(mock(BukkitTask.class)).when(bukkit.scheduler()).runTask(any(Plugin.class), any(Runnable.class));

		InventoryView nothingOpen = mock(InventoryView.class);
		when(nothingOpen.getTopInventory()).thenReturn(mock(Inventory.class));
		when(admin.getOpenInventory()).thenReturn(nothingOpen);
		when(admin.getUniqueId()).thenReturn(UUID.randomUUID());

		ShopMessageContract messages = mock(ShopMessageContract.class);
		when(messages.shopAdminCategoryCreated(anyString())).thenAnswer(call -> "created-" + call.getArgument(0));
		ShopUiSettings settings = mock(ShopUiSettings.class);
		when(settings.getMaxModeMultiplier()).thenReturn(MAX_MULTIPLIER);
		when(settings.getInventoryFillItem()).thenReturn("BLACK_STAINED_GLASS_PANE");
		when(settings.getInventoryFillName()).thenReturn(" ");

		// "ores" and "gems" were removed in this session, "fish" and "logs" were added in it
		ShopDefinition original = new ShopDefinition("tools", "Tools", 54, List.of(), List.of(),
		                                             List.of(SellCategory.empty("ores")),
		                                             List.of(BarterCategory.empty("gems")));
		session = new ShopAdminFlowSession(original, mock(ItemRefresherRegistry.class), List.of(),
		                                   new ArrayList<>(List.of(SellCategory.empty("fish"))),
		                                   new ArrayList<>(List.of(BarterCategory.empty("logs"))));

		JavaPlugin plugin = mock(JavaPlugin.class);
		flow = MenuFlow.builder(new InventoryService(mock(CooldownService.class)), plugin, admin, session)
		               .panel(ShopAdminFlowSession.PANEL_ADMIN,
		                      new ShopAdminView(plugin, mock(ItemRefresherRegistry.class), messages, settings,
		                                        mock(ShopDisplayResolver.class), oncePerTick()))
		               .panel(ShopAdminFlowSession.PANEL_PRICE_EDITOR,
		                      new PriceEditorView(plugin, settings, oncePerTick()))
		               .build();
	}

	@AfterEach
	void tearDown() {
		bukkit.close();
	}

	// ── Price ────────────────────────────────────────────────────────────

	@Test
	@DisplayName("price: the prompt shows the staged price, and the answer becomes it")
	void price_accepted() {
		TextPrompt prompt = askPrice(SLOT_PRICE);

		assertEquals("Set Price", prompt.title());
		assertEquals("12.50", prompt.initialText());
		assertEquals(Material.PAPER, prompt.icon().getType());

		PromptResponse response = prompts.submit(admin, " 99.95 ");

		assertFalse(response.keepsOpen());
		assertEquals(new BigDecimal("99.95"), session.priceEditStaged);
		assertPanelIsBack(ShopAdminFlowSession.PANEL_PRICE_EDITOR);
	}

	@ParameterizedTest
	// GL-R-06: an exponent the price panel could not write out; kept small enough to render if it is accepted
	@CsvSource({"abc, &cInvalid number: abc", "'', '&cInvalid number: '", "-1, &cPrice cannot be negative.",
	            "1e1000, &cInvalid number: 1e1000", "1e-1000, &cInvalid number: 1e-1000"})
	@DisplayName("price: a wrong answer is refused in chat, and the prompt stays open")
	void price_refused(String typed, String message) {
		askPrice(SLOT_PRICE);

		assertRefused(typed, message);
		assertEquals(new BigDecimal("12.50"), session.priceEditStaged);
	}

	// ── Multiplier ───────────────────────────────────────────────────────

	@Test
	@DisplayName("multiplier: the prompt shows the current one, and the answer becomes it")
	void multiplier_accepted() {
		TextPrompt prompt = askPrice(SLOT_MODE);

		assertEquals("Set Multiplier", prompt.title());
		assertEquals("3", prompt.initialText());
		assertEquals(Material.PAPER, prompt.icon().getType());

		PromptResponse response = prompts.submit(admin, " 25 ");

		assertFalse(response.keepsOpen());
		assertEquals(25, session.priceEditMode);
		assertPanelIsBack(ShopAdminFlowSession.PANEL_PRICE_EDITOR);
	}

	@Test
	@DisplayName("multiplier: an answer over the maximum is capped, and the admin is told")
	void multiplier_capped() {
		askPrice(SLOT_MODE);

		PromptResponse response = prompts.submit(admin, "100");

		assertFalse(response.keepsOpen());
		assertEquals(MAX_MULTIPLIER, session.priceEditMode);
		verify(admin).sendMessage(
				ChatUtil.color("&eMultiplier capped at &f64 &e(settings Shop.Max_Mode_Multiplier)."));
		assertPanelIsBack(ShopAdminFlowSession.PANEL_PRICE_EDITOR);
	}

	@ParameterizedTest
	@CsvSource({"abc, &cInvalid integer: abc", "0, &cMultiplier must be at least 1."})
	@DisplayName("multiplier: a wrong answer is refused in chat, and the prompt stays open")
	void multiplier_refused(String typed, String message) {
		askPrice(SLOT_MODE);

		assertRefused(typed, message);
		assertEquals(3, session.priceEditMode);
	}

	// ── New category ─────────────────────────────────────────────────────

	@Test
	@DisplayName("sell category: the typed name becomes the id of a new, empty category")
	void sellCategory_accepted() {
		TextPrompt prompt = askCategory(EntryKind.SELL);

		assertEquals("New category id", prompt.title());
		assertEquals("category_id", prompt.initialText());
		assertEquals(Material.PAPER, prompt.icon().getType());

		PromptResponse response = prompts.submit(admin, " Raw Meat ");

		assertFalse(response.keepsOpen());
		assertEquals(List.of("fish", "raw_meat"), session.sellCategories.stream().map(SellCategory::getId).toList());
		verify(admin).sendMessage("created-raw_meat");
		assertPanelIsBack(ShopAdminFlowSession.PANEL_ADMIN);
	}

	@ParameterizedTest
	@CsvSource({"' ', &cCategory id cannot be empty.", "ores, &cCategory 'ores' already exists.",
	            "FISH, &cCategory 'fish' already exists."})
	@DisplayName("sell category: an empty or a taken id is refused in chat, and the prompt stays open")
	void sellCategory_refused(String typed, String message) {
		askCategory(EntryKind.SELL);

		assertRefused(typed, message);
		assertEquals(1, session.sellCategories.size());
	}

	@Test
	@DisplayName("barter category: the typed name becomes the id of a new, empty category")
	void barterCategory_accepted() {
		TextPrompt prompt = askCategory(EntryKind.BARTER);

		assertEquals("New barter category id", prompt.title());
		assertEquals("category_id", prompt.initialText());
		assertEquals(Material.PAPER, prompt.icon().getType());

		PromptResponse response = prompts.submit(admin, " Raw Meat ");

		assertFalse(response.keepsOpen());
		assertEquals(List.of("logs", "raw_meat"),
		             session.barterCategories.stream().map(BarterCategory::getId).toList());
		verify(admin).sendMessage("created-raw_meat");
		assertPanelIsBack(ShopAdminFlowSession.PANEL_ADMIN);
	}

	@ParameterizedTest
	@CsvSource({"' ', &cCategory id cannot be empty.", "gems, &cBarter category 'gems' already exists.",
	            "LOGS, &cBarter category 'logs' already exists."})
	@DisplayName("barter category: an empty or a taken id is refused in chat, and the prompt stays open")
	void barterCategory_refused(String typed, String message) {
		askCategory(EntryKind.BARTER);

		assertRefused(typed, message);
		assertEquals(1, session.barterCategories.size());
	}

	// ── Every prompt ─────────────────────────────────────────────────────

	@ParameterizedTest
	@ValueSource(ints = {SLOT_PRICE, SLOT_MODE})
	@DisplayName("price editor: a cancelled prompt changes nothing and brings the panel back")
	void priceEditor_cancelled(int slot) {
		askPrice(slot);

		prompts.cancel(admin);

		assertEquals(new BigDecimal("12.50"), session.priceEditStaged);
		assertEquals(3, session.priceEditMode);
		assertPanelIsBack(ShopAdminFlowSession.PANEL_PRICE_EDITOR);
	}

	@ParameterizedTest
	@CsvSource({"SELL", "BARTER"})
	@DisplayName("new category: a cancelled prompt adds nothing and brings the panel back")
	void category_cancelled(EntryKind kind) {
		askCategory(kind);

		prompts.cancel(admin);

		assertEquals(1, session.sellCategories.size());
		assertEquals(1, session.barterCategories.size());
		assertPanelIsBack(ShopAdminFlowSession.PANEL_ADMIN);
	}

	/** The menu stays clickable for the tick until the window shows, so {@code flow.suspend()} runs twice here. */
	@ParameterizedTest
	@ValueSource(ints = {SLOT_PRICE, SLOT_MODE})
	@DisplayName("price editor: a button clicked twice in one tick asks once, and the panel comes back once")
	void priceEditor_clickedTwice(int slot) {
		askPrice(slot);
		click(slot);

		assertAskedOnceAndBack(ShopAdminFlowSession.PANEL_PRICE_EDITOR);
	}

	@ParameterizedTest
	@CsvSource({"SELL", "BARTER"})
	@DisplayName("new category: a button clicked twice in one tick asks once, and the panel comes back once")
	void category_clickedTwice(EntryKind kind) {
		askCategory(kind);
		click(SLOT_ADD_CATEGORY);

		assertAskedOnceAndBack(ShopAdminFlowSession.PANEL_ADMIN);
	}

	// ── helpers ──────────────────────────────────────────────────────────

	/** Like the service, and unlike the recorder: a second prompt before the first one shows is refused. */
	private TextPrompts oncePerTick() {
		return new TextPrompts() {
			@Override
			public TextPrompt prompt(Player player) {
				return prompts.current(player) == null
				       ? prompts.prompt(player)
				       : new TextPrompt(player, refused -> { });
			}

			@Override
			public boolean isPrompting(Player player) {
				return prompts.isPrompting(player);
			}

			@Override
			public void cancel(Player player) {
				prompts.cancel(player);
			}
		};
	}

	private TextPrompt askPrice(int slot) {
		ItemStack item = mock(ItemStack.class);
		when(item.clone()).thenReturn(item);
		session.priceEditItem     = item;
		session.priceEditOriginal = new BigDecimal("12.50");
		session.priceEditStaged   = new BigDecimal("12.50");
		session.priceEditMode     = 3;
		session.priceEditCommit   = value -> { };
		return ask(ShopAdminFlowSession.PANEL_PRICE_EDITOR, slot);
	}

	private TextPrompt askCategory(EntryKind kind) {
		session.currentKind = kind;
		return ask(ShopAdminFlowSession.PANEL_ADMIN, SLOT_ADD_CATEGORY);
	}

	private TextPrompt ask(String panel, int slot) {
		flow.openAt(panel);
		asked = flow.currentMenu();
		click(slot);

		TextPrompt prompt = prompts.current(admin);
		assertNotNull(prompt, "the click opens a prompt");
		assertTrue(flow.suppressClose(), "the menu that the prompt closes does not end the flow");
		return prompt;
	}

	private void click(int slot) {
		InventoryClickEvent event = mock(InventoryClickEvent.class);
		when(event.getRawSlot()).thenReturn(slot);
		when(event.getClick()).thenReturn(ClickType.LEFT);
		flow.currentMenu().dispatchClick(event, admin);
	}

	private void assertRefused(String typed, String message) {
		PromptResponse response = prompts.submit(admin, typed);

		assertTrue(response.keepsOpen());
		assertNull(response.message(), "the view sends its own message");
		verify(admin).sendMessage(ChatUtil.color(message));
		assertTrue(flow.suppressClose(), "the flow still waits for the prompt");
		assertSame(asked, flow.currentMenu(), "no panel opens over the prompt");
	}

	private void assertAskedOnceAndBack(String panel) {
		assertEquals(1, prompts.opened().size());

		prompts.cancel(admin);

		assertPanelIsBack(panel);
	}

	/** The prompt's window closed the menu, so the panel must be a new one; and the flow ends at its next close. */
	private void assertPanelIsBack(String panel) {
		assertNull(prompts.current(admin), "the prompt has ended");
		assertEquals(panel, flow.currentPanelId());
		assertNotSame(asked, flow.currentMenu());
		verify(admin, times(2)).openInventory(any(Inventory.class));
		assertFalse(flow.suppressClose(), "the flow no longer waits for a prompt");
	}

}
