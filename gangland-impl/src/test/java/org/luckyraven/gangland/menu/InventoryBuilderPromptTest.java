package org.luckyraven.gangland.menu;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Server;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemFactory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.luckyraven.gangland.core.testsupport.BukkitRegistryFixture;
import org.luckyraven.gangland.menu.condition.ConditionEvaluator;
import org.luckyraven.gangland.menu.condition.ConditionalSlotData.AnvilAction;
import org.luckyraven.gangland.menu.multi.ItemSourceEntry;
import org.luckyraven.gangland.menu.part.ButtonTags;
import org.luckyraven.gangland.menu.part.Slot;
import org.luckyraven.keystone.cooldown.CooldownService;
import org.luckyraven.keystone.inventory.InventoryService;
import org.luckyraven.keystone.inventory.chest.ChestMenu;
import org.luckyraven.keystone.inventory.prompt.PromptResponse;
import org.luckyraven.keystone.inventory.prompt.RecordingTextPrompts;
import org.luckyraven.keystone.inventory.prompt.TextPrompt;
import org.luckyraven.keystone.inventory.registry.MenuOpener;
import org.luckyraven.keystone.item.ItemBuilder;
import org.luckyraven.keystone.item.nbt.ItemNbtAccessor;
import org.luckyraven.keystone.item.nbt.NbtBridge;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.luckyraven.keystone.util.Placeholder;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The {@code Type: anvil} menu click, asked through Keystone's text prompts. */
@DisplayName("InventoryBuilder - a menu's anvil click asks through the text prompts")
class InventoryBuilderPromptTest {

	private static final AnvilAction BAIL = new AnvilAction("Bail a friend", "Name",
	                                                        "/glw bail %gangland_anvil_output%");

	private final RecordingTextPrompts prompts       = new RecordingTextPrompts();
	private final JavaPlugin           plugin        = mock(JavaPlugin.class);
	private final Player               player        = mock(Player.class);
	private final PluginManager        pluginManager = mock(PluginManager.class);

	@BeforeAll
	static void bootstrapBukkitRegistry() {
		BukkitRegistryFixture.install();
		Server server = Bukkit.getServer();
		if (server != null) {
			when(server.getVersion()).thenReturn("git-Paper-1 (MC: 1.21.1)");
		}
		// XMaterial reads the server version once, so it must load before BukkitStatics hides this server
		com.cryptomorin.xseries.XMaterial.STONE.get();
	}

	@BeforeEach
	void setUp() {
		NbtBridge.install(mock(ItemNbtAccessor.class));
		Server server = Bukkit.getServer();
		when(server.getPluginManager()).thenReturn(pluginManager);
		when(player.getServer()).thenReturn(server);
		when(player.getUniqueId()).thenReturn(UUID.randomUUID());
		InventoryBuilder.setAnvilLauncher(InventoryBuilder.promptLauncher(prompts));
	}

	@AfterEach
	void tearDown() {
		InventoryBuilder.setAnvilLauncher(null);
		NbtBridge.reset();
	}

	@Test
	@DisplayName("the prompt opens with the action's title and text, placeholders converted")
	void launcherOpensAPromptWithTitleAndText() {
		Placeholder placeholder = (who, text) -> text.replace("%who%", "friend").replace("%hint%", "Name");

		InventoryBuilder.openAnvil(plugin, placeholder, player, new AnvilAction("Bail a %who%", "%hint%", null));

		TextPrompt prompt = prompts.current(player);
		assertNotNull(prompt, "a prompt is open");
		assertEquals("Bail a friend", prompt.title());
		assertEquals("Name", prompt.initialText());
	}

	@Test
	@DisplayName("the answer runs the command with the typed text and closes the prompt")
	void submitRunsTheCommandWithTheTypedText() {
		InventoryBuilder.openAnvil(plugin, null, player, BAIL);

		PromptResponse response = prompts.submit(player, "Steve");

		verify(player).performCommand("glw bail Steve");
		assertFalse(response.keepsOpen(), "the prompt closes");
	}

	/** The gate of a listener on typed commands: it sees the line and may refuse or rewrite it. */
	private void onCommand(java.util.function.Consumer<PlayerCommandPreprocessEvent> gate) {
		doAnswer(call -> {
			gate.accept(call.getArgument(0));
			return null;
		}).when(pluginManager).callEvent(any(PlayerCommandPreprocessEvent.class));
	}

	@Test
	@DisplayName("GL-R-01: a listener that refuses the typed command (handcuffs, jail, fight) refuses the answer too")
	void refusedCommandDoesNotRun() {
		onCommand(event -> event.setCancelled(event.getMessage().equals("/glw bail Steve")));
		InventoryBuilder.openAnvil(plugin, null, player, BAIL);

		PromptResponse response = prompts.submit(player, "Steve");

		verify(player, never()).performCommand(anyString());
		assertFalse(response.keepsOpen(), "the prompt closes");
	}

	@Test
	@DisplayName("GL-R-01: the command runs as a listener rewrote it")
	void rewrittenCommandRuns() {
		onCommand(event -> event.setMessage("/gangland bail Steve"));
		InventoryBuilder.openAnvil(plugin, null, player, BAIL);

		prompts.submit(player, "Steve");

		verify(player).performCommand("gangland bail Steve");
	}

	@Test
	@DisplayName("GL-R-07: the command's own placeholders are converted, a typed one stays text")
	void typedPlaceholderIsNotConverted() {
		// like GanglandPlaceholder, which takes its prefix off a token it does not know
		Placeholder placeholder = (who, text) -> text.replace("%who%", "friend").replace("%gangland_", "%");
		InventoryBuilder.openAnvil(plugin, placeholder, player,
		                           new AnvilAction("Mail", "", "/glw mail %who% %gangland_anvil_output%"));

		prompts.submit(player, "%who%");

		verify(player).performCommand("glw mail friend %who%");
	}

	@Test
	@DisplayName("without a launcher the click opens nothing and does not throw")
	void nullLauncherOpensNothing() {
		InventoryBuilder.setAnvilLauncher(null);

		assertDoesNotThrow(() -> InventoryBuilder.openAnvil(plugin, null, player, BAIL));

		assertTrue(prompts.opened().isEmpty(), "no prompt");
		verify(player, never()).performCommand(anyString());
	}

	@ParameterizedTest
	@ValueSource(strings = {"phone_bounty_list", "phone_wanted_list"})
	@DisplayName("a board row asks for the amount only; the command carries the row's player, not the clicking one")
	void boardRowCommandCarriesTheRowPlayer(String page) {
		clickBoardRow(shippedRowAnvil(page));

		TextPrompt prompt = prompts.current(player);
		assertNotNull(prompt, "clicking the row opens a prompt");
		assertEquals("Bounty on Alex", prompt.title());
		assertEquals("Amount", prompt.initialText());

		prompts.submit(player, "500");

		verify(player).performCommand("glw bounty set Alex 500");
	}

	/** The row anvil of the menu file as it ships. */
	private static AnvilAction shippedRowAnvil(String page) {
		Path file = Path.of("src/main/resources/inventory", page + ".yml");
		ConfigurationSection anvil = YamlConfiguration.loadConfiguration(file.toFile())
		                                              .getConfigurationSection(
				                                              "Information.Item_Template.OnClick.Inventory");
		assertNotNull(anvil, page + " rows open an anvil");
		return new AnvilAction(anvil.getString("Title"), anvil.getString("Text"), anvil.getString("Success.Command"));
	}

	/** Clicks the row of Alex as the player Clicker; a PAPER row, a PLAYER_HEAD cannot render without authlib. */
	private void clickBoardRow(AnvilAction rowAnvil) {
		InventoryData data = new InventoryData("board", "Board", "multi-inventory", 54);
		data.setItemSource("bounties");
		data.setItemTemplate(new Slot(0, false, false,
		                              new ItemBuilder(Material.PAPER).setDisplayName("%player%").setLore("Row")));
		data.setItemTemplateAnvil(rowAnvil);

		Placeholder clicker = (who, text) -> text == null ? null : text.replace("%player%", "Clicker");

		try (BukkitStatics bukkit = BukkitStatics.install()) {
			bukkit.statics().when(Bukkit::getItemFactory).thenReturn(mock(ItemFactory.class));
			bukkit.statics().when(() -> Bukkit.createInventory(any(InventoryHolder.class), anyInt(), anyString()))
			      .thenAnswer(invocation -> {
				      Inventory inventory = mock(Inventory.class);
				      when(inventory.getSize()).thenReturn(invocation.getArgument(1)); // a click outside is ignored
				      return inventory;
			      });

			ChestMenu menu = new InventoryBuilder(data, null).createPagedMenu(
					new InventoryService(mock(CooldownService.class)), plugin, clicker, player,
					mock(ConditionEvaluator.class), InventoryBuilder.DEFAULT_FILL_ITEM,
					InventoryBuilder.DEFAULT_FILL_NAME, new ButtonTags("", "", ""),
					(who, source) -> List.of(new ItemSourceEntry(Map.of("player", "Alex"))), mock(MenuOpener.class), 0);
			when(player.getOpenInventory()).thenReturn(mock(InventoryView.class));
			menu.open(player); // the click handlers are bound by the render

			InventoryClickEvent event = mock(InventoryClickEvent.class);
			when(event.getRawSlot()).thenReturn(10); // the first cell inside the border
			when(event.getClick()).thenReturn(ClickType.LEFT);
			when(event.getCurrentItem()).thenReturn(new ItemStack(Material.PAPER));
			menu.dispatchClick(event, player);
		}
	}

}
