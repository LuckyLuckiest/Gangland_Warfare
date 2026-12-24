package org.luckyraven.gangland.npcshops.testsupport;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemFactory;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.luckyraven.keystone.cooldown.CooldownService;
import org.luckyraven.keystone.inventory.InventoryService;
import org.luckyraven.keystone.inventory.chest.ChestMenu;
import org.luckyraven.keystone.inventory.flow.FlowState;
import org.luckyraven.keystone.inventory.flow.MenuFlow;
import org.luckyraven.keystone.inventory.flow.Panel;
import org.luckyraven.keystone.inventory.prompt.PromptResponse;
import org.luckyraven.keystone.inventory.prompt.RecordingTextPrompts;
import org.luckyraven.keystone.inventory.prompt.TextPrompt;
import org.luckyraven.keystone.inventory.prompt.TextPrompts;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.luckyraven.keystone.util.ChatUtil;

import java.util.Map;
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
 * A real {@link MenuFlow} over a recorded text prompt. No scheduled task runs here, so a panel comes back only when
 * {@code onClose} itself opens it. Close it after every test.
 */
public final class PromptRig<S extends FlowState> implements AutoCloseable {

	public final RecordingTextPrompts prompts = new RecordingTextPrompts();
	public final Player               viewer  = mock(Player.class);
	public final JavaPlugin           plugin  = mock(JavaPlugin.class);

	private final BukkitStatics bukkit = BukkitStatics.install();

	private MenuFlow<S> flow;
	private ChestMenu   asked;

	public PromptRig() {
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
		when(viewer.getOpenInventory()).thenReturn(nothingOpen);
		when(viewer.getUniqueId()).thenReturn(UUID.randomUUID());
	}

	/** Like the service, and unlike the recorder: a second prompt before the first one shows is refused. */
	public TextPrompts oncePerTick() {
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

	/** Build the flow over these panels and open one of them. */
	public MenuFlow<S> open(S session, Map<String, Panel<S>> panels, String panel) {
		var builder = MenuFlow.builder(new InventoryService(mock(CooldownService.class)), plugin, viewer, session);
		panels.forEach(builder::panel);
		flow = builder.build();
		flow.openAt(panel);
		asked = flow.currentMenu();
		return flow;
	}

	public void click(int slot) {
		InventoryClickEvent event = mock(InventoryClickEvent.class);
		when(event.getRawSlot()).thenReturn(slot);
		when(event.getClick()).thenReturn(ClickType.LEFT);
		flow.currentMenu().dispatchClick(event, viewer);
	}

	/** The prompt that is open now, with the flow waiting for it. */
	public TextPrompt asked() {
		TextPrompt prompt = prompts.current(viewer);
		assertNotNull(prompt, "a prompt is open");
		assertTrue(flow.suppressClose(), "the menu that the prompt closes does not end the flow");
		return prompt;
	}

	/** The answer is refused: the view says why in chat and the prompt stays open. */
	public void assertRefused(String typed, String message) {
		PromptResponse response = prompts.submit(viewer, typed);

		assertTrue(response.keepsOpen());
		assertNull(response.message(), "the view sends its own message");
		verify(viewer).sendMessage(ChatUtil.color(message));
		assertTrue(flow.suppressClose(), "the flow still waits for the prompt");
		assertSame(asked, flow.currentMenu(), "no panel opens over the prompt");
	}

	/** The prompt's window closed the menu, so the panel must be a new one; and the flow ends at its next close. */
	public void assertPanelIsBack(String panel) {
		assertNull(prompts.current(viewer), "the prompt has ended");
		assertEquals(panel, flow.currentPanelId());
		assertNotSame(asked, flow.currentMenu());
		verify(viewer, times(2)).openInventory(any(Inventory.class));
		assertFalse(flow.suppressClose(), "the flow no longer waits for a prompt");
	}

	/** One prompt was asked for, and ending it brings the panel back once. */
	public void assertAskedOnceAndBack(String panel) {
		assertEquals(1, prompts.opened().size());

		prompts.cancel(viewer);

		assertPanelIsBack(panel);
	}

	@Override
	public void close() {
		bukkit.close();
	}

}
