package org.luckyraven.gangland.command.sub.shop;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.luckyraven.gangland.core.testsupport.BukkitRegistryFixture;
import org.luckyraven.gangland.file.configuration.Messages;
import org.luckyraven.gangland.support.FakeMessageProvider;
import org.luckyraven.gangland.support.SettingsFixture;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.datastructure.Tree;
import org.luckyraven.keystone.inventory.prompt.PromptResponse;
import org.luckyraven.keystone.inventory.prompt.RecordingTextPrompts;
import org.luckyraven.keystone.inventory.prompt.TextPrompt;
import org.luckyraven.keystone.shop.ShopDefinition;
import org.luckyraven.keystone.shop.ShopRegistry;
import org.mockito.ArgumentCaptor;

import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("/glw shop title - the new title is asked through a text prompt")
class ShopTitleCommandPromptTest {

	@TempDir
	static Path tempDir;

	private final RecordingTextPrompts prompts  = new RecordingTextPrompts();
	private final ShopRegistry         registry = mock(ShopRegistry.class);
	private final Player               admin    = mock(Player.class);

	@BeforeAll
	static void bootstrap() {
		BukkitRegistryFixture.install();
		PluginManager pluginManager = mock(PluginManager.class);
		when(pluginManager.getPermissions()).thenReturn(java.util.Set.of());
		when(Bukkit.getServer().getPluginManager()).thenReturn(pluginManager);

		SettingsFixture.initializeMinimal(tempDir);
	}

	@BeforeEach
	void askForTheTitle() {
		Messages.init(new FakeMessageProvider()
				              .withString("Errors.Prefix", "")
				              .withString("Errors.Shop.Title_Empty", "TITLE-EMPTY")
				              .withString("Commands.Shop.Title_Set", "TITLE-SET %shop% %title%"));
		when(admin.getUniqueId()).thenReturn(UUID.randomUUID());
		when(registry.get("tools")).thenReturn(ShopDefinition.empty("tools", "Old title", 54));

		JavaPlugin     plugin = mock(JavaPlugin.class);
		Tree<Argument> tree   = new Tree<>();
		Argument       parent = new Argument(plugin, "shop", tree);
		tree.add(parent.getNode());

		Argument command = new ShopTitleCommand(plugin, tree, parent, registry, prompts);
		Argument key     = command.getNode().getChildren().get(0).getData();
		key.getAction().accept(key, admin, new String[]{"shop", "title", "tools"});
	}

	@Test
	@DisplayName("the prompt shows the current title")
	void promptShowsTheCurrentTitle() {
		TextPrompt prompt = prompts.current(admin);

		assertNotNull(prompt, "the command opens a prompt");
		assertEquals("Shop Title", prompt.title());
		assertEquals("Old title", prompt.initialText());
		assertEquals(Material.NAME_TAG, prompt.icon().getType());
	}

	@Test
	@DisplayName("the answer is saved as the title, exactly as typed")
	void answerIsSavedAsTheTitle() {
		PromptResponse response = prompts.submit(admin, " New title ");

		assertFalse(response.keepsOpen());
		ArgumentCaptor<ShopDefinition> saved = ArgumentCaptor.forClass(ShopDefinition.class);
		verify(registry).save(saved.capture());
		assertEquals("tools", saved.getValue().getKey());
		assertEquals(" New title ", saved.getValue().getTitle());
		verify(admin).sendMessage(
				Messages.SHOP_TITLE_SET.toString().replace("%shop%", "tools").replace("%title%", " New title "));
	}

	@Test
	@DisplayName("GL-R-05: only the title changes on a shop that was edited while the question was open")
	void answerKeepsAnEditMadeMeanwhile() {
		when(registry.get("tools")).thenReturn(ShopDefinition.empty("tools", "Old title", 27));

		prompts.submit(admin, "New title");

		ArgumentCaptor<ShopDefinition> saved = ArgumentCaptor.forClass(ShopDefinition.class);
		verify(registry).save(saved.capture());
		assertEquals("New title", saved.getValue().getTitle());
		assertEquals(27, saved.getValue().getSize());
	}

	@Test
	@DisplayName("GL-R-05: a shop removed while the question was open is not written back")
	void removedShopIsNotSaved() {
		when(registry.get("tools")).thenReturn(null);

		PromptResponse response = prompts.submit(admin, "New title");

		assertFalse(response.keepsOpen());
		verify(registry, never()).save(any());
		verify(admin).sendMessage(Messages.SHOP_NOT_DEFINED.toString().replace("%shop%", "tools"));
	}

	@Test
	@DisplayName("a blank answer is refused in chat, and the prompt stays open")
	void blankAnswerIsRefused() {
		PromptResponse response = prompts.submit(admin, "  ");

		assertTrue(response.keepsOpen());
		assertNotNull(prompts.current(admin));
		verify(admin).sendMessage(Messages.SHOP_TITLE_EMPTY.toString());
		verify(registry, never()).save(any());
	}

	@Test
	@DisplayName("a cancelled prompt saves nothing")
	void cancelledPromptSavesNothing() {
		prompts.cancel(admin);

		verify(registry, never()).save(any());
	}

}
