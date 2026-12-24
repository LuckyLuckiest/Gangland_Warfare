package org.luckyraven.gangland.npcshops.command.banker;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.file.configuration.Messages;
import org.luckyraven.gangland.file.configuration.Settings;
import org.luckyraven.gangland.npcshops.banker.BankerData;
import org.luckyraven.gangland.npcshops.banker.BankerManager;
import org.luckyraven.gangland.npcshops.banker.BankerNpc;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.datastructure.Tree;
import org.luckyraven.keystone.message.MessageProvider;
import org.luckyraven.keystone.inventory.prompt.PromptResponse;
import org.luckyraven.keystone.inventory.prompt.RecordingTextPrompts;
import org.luckyraven.keystone.inventory.prompt.TextPrompt;
import org.luckyraven.keystone.testkit.BukkitStatics;

import java.lang.reflect.Field;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("/glw banker edit name - the new name is asked through the text prompt")
class BankerEditNameCommandPromptTest {

	private final UUID                 id      = UUID.randomUUID();
	private final RecordingTextPrompts prompts = new RecordingTextPrompts();
	private final Player               admin   = mock(Player.class);
	private final BankerManager        manager = mock(BankerManager.class);

	private BukkitStatics bukkit;

	@BeforeAll
	static void primeMessages() throws ReflectiveOperationException {
		Field field = Settings.class.getDeclaredField("moneySymbol");
		field.setAccessible(true);
		field.set(null, "$");
		Messages.init(new MessageProvider() {
			@Override
			public String getString(String path) {
				return path;
			}

			@Override
			public List<String> getStringList(String path) {
				return List.of();
			}
		});
	}

	@SuppressWarnings("unchecked")
	@BeforeEach
	void runCommand() {
		bukkit = BukkitStatics.install();
		when(admin.getUniqueId()).thenReturn(UUID.randomUUID());

		BankerData data = mock(BankerData.class);
		when(data.getId()).thenReturn(id);
		when(data.getDisplayName()).thenReturn("Old");
		BankerNpc npc = mock(BankerNpc.class);
		when(npc.getData()).thenReturn(data);
		when(manager.findTargetedBanker(any(), anyDouble())).thenReturn(npc);

		new BankerEditNameCommand(mock(JavaPlugin.class), mock(Tree.class), mock(Argument.class), manager, prompts)
				.action().accept(null, admin, new String[0]);
	}

	@AfterEach
	void removeBukkit() {
		bukkit.close();
	}

	@Test
	@DisplayName("the prompt shows the current name, and the answer is stored as typed")
	void accepted() {
		when(manager.rename(id, " New ")).thenReturn(true);
		TextPrompt prompt = prompts.current(admin);

		assertEquals("Banker Name", prompt.title());
		assertEquals("Old", prompt.initialText());
		assertEquals(Material.NAME_TAG, prompt.icon().getType());

		PromptResponse response = prompts.submit(admin, " New ");

		assertFalse(response.keepsOpen());
		verify(manager).rename(id, " New ");
		verify(admin).sendMessage(Messages.BANKER_RENAMED.toString().replace("%name%", " New "));
	}

	@Test
	@DisplayName("a blank name is refused in chat, and the prompt stays open")
	void refused() {
		clearInvocations(admin);

		PromptResponse response = prompts.submit(admin, "  ");

		assertTrue(response.keepsOpen());
		assertNull(response.message());
		verify(admin).sendMessage(Messages.BANKER_NAME_EMPTY.toString());
		verify(manager, never()).rename(any(), any());
	}

	@Test
	@DisplayName("a cancelled prompt renames nothing")
	void cancelled() {
		prompts.cancel(admin);

		verify(manager, never()).rename(any(), any());
		assertNull(prompts.current(admin));
	}

}
