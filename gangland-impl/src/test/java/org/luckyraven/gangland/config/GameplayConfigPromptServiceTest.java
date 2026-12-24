package org.luckyraven.gangland.config;

import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.luckyraven.gangland.file.configuration.Messages;
import org.luckyraven.gangland.support.FakeMessageProvider;
import org.luckyraven.gangland.support.SettingsFixture;
import org.luckyraven.keystone.bean.autowire.DependencyContainer;
import org.luckyraven.keystone.inventory.prompt.PromptResponse;
import org.luckyraven.keystone.inventory.prompt.TextPromptListener;
import org.luckyraven.keystone.inventory.prompt.TextPromptMode;
import org.luckyraven.keystone.inventory.prompt.TextPromptService;
import org.luckyraven.keystone.inventory.prompt.TextPrompts;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.mockito.ArgumentCaptor;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The host's own service, answered in chat, where a line can be longer than any anvil allows. */
@DisplayName("GameplayConfig - text prompt service")
class GameplayConfigPromptServiceTest {

	@TempDir
	static Path tempDir;

	private final JavaPlugin   plugin  = mock(JavaPlugin.class);
	private final Player       player  = mock(Player.class);
	private final List<String> answers = new ArrayList<>();

	private BukkitStatics     bukkit;
	private TextPromptService prompts;

	@BeforeEach
	void setUp() {
		SettingsFixture.initializeMinimal(tempDir);
		Messages.init(new FakeMessageProvider().withString("Information.Prompt.Too_Long", "TOO-LONG %max%")
		                                       .withString("Information.Prompt.Cancel_Word", "cancel"));

		bukkit = BukkitStatics.install();
		doAnswer(call -> {
			call.<Runnable>getArgument(1).run();
			return mock(BukkitTask.class);
		}).when(bukkit.scheduler()).runTask(any(Plugin.class), any(Runnable.class));
		doReturn(mock(BukkitTask.class)).when(bukkit.scheduler())
		                                .runTaskLater(any(Plugin.class), any(Runnable.class), anyLong());
		when(plugin.isEnabled()).thenReturn(true);
		when(player.isOnline()).thenReturn(true);
		when(player.getUniqueId()).thenReturn(UUID.randomUUID());

		prompts = GameplayConfig.promptService(plugin, () -> TextPromptMode.CHAT);
	}

	@AfterEach
	void tearDown() {
		bukkit.close();
	}

	private void ask() {
		prompts.prompt(player).title("Account Name").onSubmit((who, text) -> {
			answers.add(text);
			return PromptResponse.close();
		}).open();
	}

	private void type(String line) {
		ArgumentCaptor<Listener> listener = ArgumentCaptor.forClass(Listener.class);
		verify(bukkit.pluginManager()).registerEvents(listener.capture(), eq(plugin));
		((TextPromptListener) listener.getValue()).onChat(new AsyncPlayerChatEvent(false, player, line,
		                                                                           new HashSet<>()));
	}

	@Test
	@DisplayName("GL-R-03: an answer longer than a database text column is refused, and the question stays open")
	void tooLongForTheDatabase() {
		ask();

		type("x".repeat(256));

		assertTrue(answers.isEmpty(), "no prompt sees it");
		verify(player).sendMessage(contains("TOO-LONG 255"));
		assertTrue(prompts.isPrompting(player), "asked again");

		type("x".repeat(255));

		assertEquals(List.of("x".repeat(255)), answers);
		assertFalse(prompts.isPrompting(player));
	}

	@Test
	@DisplayName("the container hands this service to a bean that asks for TextPrompts")
	void isInjectedAsTextPrompts() {
		DependencyContainer container = new DependencyContainer();
		container.registerInstance("textPromptService", TextPromptService.class, prompts);

		assertSame(prompts, container.getInstance(TextPrompts.class));
	}

	@Test
	@DisplayName("everything a prompt asks for reaches the service")
	void promptIsAskedAsBuilt() {
		List<Player> closed = new ArrayList<>();
		prompts.prompt(player).title("Set Price").initialText("12.50").maxLength(4).timeoutSeconds(10)
		       .onSubmit((who, text) -> {
			       answers.add(text);
			       return PromptResponse.close();
		       })
		       .onClose(closed::add)
		       .open();

		verify(player).sendMessage("Set Price");
		verify(bukkit.scheduler()).runTaskLater(eq(plugin), any(Runnable.class), eq(200L));

		type("12345");
		verify(player).sendMessage(contains("TOO-LONG 4"));

		type("9.95");
		assertEquals(List.of("9.95"), answers);
		assertEquals(List.of(player), closed);
	}

}
