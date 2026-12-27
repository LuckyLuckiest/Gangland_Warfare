package org.luckyraven.gangland.command.sub.debug;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.luckyraven.gangland.Gangland;
import org.luckyraven.gangland.command.Command;
import org.luckyraven.gangland.command.CommandManager;
import org.luckyraven.gangland.command.data.InformationManager;
import org.luckyraven.gangland.core.testsupport.BukkitRegistryFixture;
import org.luckyraven.gangland.core.user.User;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.data.placeholder.worker.GanglandPlaceholder;
import org.luckyraven.gangland.data.teleportation.WaypointManager;
import org.luckyraven.gangland.file.configuration.Messages;
import org.luckyraven.gangland.menu.villager.VillagerInventoryRegistry;
import org.luckyraven.gangland.support.FakeMessageProvider;
import org.luckyraven.gangland.support.SettingsFixture;
import org.luckyraven.keystone.bean.autowire.DependencyContainer;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.datastructure.Tree;
import org.luckyraven.keystone.inventory.InventoryService;
import org.luckyraven.keystone.inventory.prompt.PromptResponse;
import org.luckyraven.keystone.inventory.prompt.RecordingTextPrompts;
import org.luckyraven.keystone.inventory.prompt.TextPrompt;
import org.luckyraven.keystone.permission.PermissionManager;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("/glw debug anvil - asks through a text prompt")
class DebugAnvilPromptTest {

	@TempDir
	static Path tempDir;

	private static final String[] ARGS = {"debug", "anvil"};

	private final RecordingTextPrompts prompts = new RecordingTextPrompts();
	private final Player               player  = mock(Player.class);

	private Argument anvil;

	@BeforeAll
	static void bootstrap() {
		BukkitRegistryFixture.install();
		PluginManager pluginManager = mock(PluginManager.class);
		when(pluginManager.getPermissions()).thenReturn(java.util.Set.of());
		when(Bukkit.getServer().getPluginManager()).thenReturn(pluginManager);

		SettingsFixture.initializeMinimal(tempDir);
		Messages.init(new FakeMessageProvider().withString("Errors.Prefix", ""));
	}

	@SuppressWarnings("unchecked")
	@BeforeEach
	void setUp() {
		Command.setInformationManager(mock(InformationManager.class));

		UserManager<Player> users = mock(UserManager.class);
		User<Player>        user  = mock(User.class);
		when(users.getUser(player)).thenReturn(user);
		when(player.getUniqueId()).thenReturn(UUID.randomUUID());

		DebugCommand command = new DebugCommand(mock(Gangland.class), users, mock(WaypointManager.class),
		                                        mock(PermissionManager.class), mock(GanglandPlaceholder.class),
		                                        mock(CommandManager.class), mock(VillagerInventoryRegistry.class),
		                                        mock(DependencyContainer.class), mock(InventoryService.class), prompts);
		command.initializeArguments();

		anvil = command.getArgument().getNode().getChildren().stream()
				.map(Tree.Node::getData)
				.filter(argument -> Arrays.asList(argument.getArguments()).contains("anvil"))
				.findFirst()
				.orElseThrow();
	}

	@AfterEach
	void tearDown() {
		Command.setInformationManager(null);
	}

	@Test
	@DisplayName("a player is asked, and the answer is echoed")
	void answerIsEchoed() {
		anvil.executeArgument(player, ARGS);

		TextPrompt prompt = prompts.current(player);
		assertNotNull(prompt, "the command opens a prompt");
		assertEquals("Enter your answer.", prompt.title());
		assertEquals("", prompt.initialText());

		PromptResponse response = prompts.submit(player, "hello");

		assertFalse(response.keepsOpen());
		verify(player).sendMessage("hello");
	}

	@Test
	@DisplayName("a cancelled prompt echoes nothing")
	void cancelledPromptEchoesNothing() {
		anvil.executeArgument(player, ARGS);

		prompts.cancel(player);

		assertNull(prompts.current(player));
		verify(player, never()).sendMessage(anyString());
	}

	@Test
	@DisplayName("the console is not asked")
	void consoleIsNotAsked() {
		CommandSender console = mock(CommandSender.class);

		anvil.executeArgument(console, ARGS);

		assertTrue(prompts.opened().isEmpty());
		verify(console).sendMessage("How will you view the anvil inventory?");
	}

}
