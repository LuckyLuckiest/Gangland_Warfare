package org.luckyraven.gangland.lootchest;

import org.bukkit.Material;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.keystone.inventory.prompt.PromptResponse;
import org.luckyraven.keystone.inventory.prompt.RecordingTextPrompts;
import org.luckyraven.keystone.inventory.prompt.TextPrompt;
import org.luckyraven.keystone.item.ItemBuilder;
import org.luckyraven.keystone.item.nbt.NbtBridge;
import org.luckyraven.keystone.testkit.RecordingNbtAccessor;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@DisplayName("the loot chest wand asks for its name and respawn time through the text prompt")
class LootChestWandPromptTest {

	private static final int SLOT = 3;

	private final RecordingTextPrompts prompts   = new RecordingTextPrompts();
	private final BukkitScheduler      scheduler = mock(BukkitScheduler.class);
	private final Player               player    = mock(Player.class);

	private LootChestWand wand;
	private ItemStack     item;

	@BeforeEach
	void setUp() {
		NbtBridge.install(new RecordingNbtAccessor());

		item = mock(ItemStack.class);
		when(item.getType()).thenReturn(Material.STICK);
		when(item.getAmount()).thenReturn(1);
		new ItemBuilder(item).addTag(LootChestWandTag.WAND_KEY.toString(), true);

		PlayerInventory inventory = mock(PlayerInventory.class);
		when(inventory.getItem(SLOT)).thenReturn(item);
		when(player.getInventory()).thenReturn(inventory);
		when(player.getUniqueId()).thenReturn(UUID.randomUUID());

		JavaPlugin plugin = mock(JavaPlugin.class);
		Server     server = mock(Server.class);
		when(plugin.getServer()).thenReturn(server);
		when(server.getScheduler()).thenReturn(scheduler);

		LootChestManager manager = mock(LootChestManager.class);
		when(manager.getTextPrompts()).thenReturn(prompts);
		wand = new LootChestWand(plugin, manager, "glw");
	}

	@AfterEach
	void tearDown() {
		NbtBridge.reset();
	}

	private void ask(String title, String current, LootChestWandTag tag) {
		wand.openAnvilInput(player, title, current, tag.toString(), "GRAY_STAINED_GLASS_PANE", " ", SLOT);
	}

	@Test
	@DisplayName("a typed name is stored on the wand, the menu reopens a tick later and the prompt closes")
	void acceptsName() {
		ask("Display Name", "Loot", LootChestWandTag.DISPLAY_NAME);
		TextPrompt prompt = prompts.current(player);
		assertEquals("Display Name", prompt.title());
		assertEquals("Loot", prompt.initialText());

		PromptResponse response = prompts.submit(player, "Vault");

		assertFalse(response.keepsOpen());
		assertEquals("Vault", new ItemBuilder(item).getStringTagData(LootChestWandTag.DISPLAY_NAME.toString()));
		verify(scheduler).runTaskLater(any(JavaPlugin.class), any(Runnable.class), eq(1L));
	}

	@Test
	@DisplayName("a typed number is stored as the respawn time")
	void acceptsRespawnTime() {
		ask("Respawn Time (seconds)", "300", LootChestWandTag.RESPAWN_TIME);

		assertFalse(prompts.submit(player, "45").keepsOpen());

		assertEquals(45, new ItemBuilder(item).getIntegerTagData(LootChestWandTag.RESPAWN_TIME.toString()));
		verify(scheduler).runTaskLater(any(JavaPlugin.class), any(Runnable.class), eq(1L));
	}

	@Test
	@DisplayName("a bad number is reported, stores nothing and still reopens the menu")
	void refusesBadNumber() {
		ask("Respawn Time (seconds)", "300", LootChestWandTag.RESPAWN_TIME);

		assertFalse(prompts.submit(player, "soon").keepsOpen());

		assertFalse(new ItemBuilder(item).hasNBTTag(LootChestWandTag.RESPAWN_TIME.toString()));
		verify(player).sendMessage(contains("Invalid number"));
		verify(scheduler).runTaskLater(any(JavaPlugin.class), any(Runnable.class), eq(1L));
	}

	@Test
	@DisplayName("cancelling stores nothing and reopens nothing")
	void cancels() {
		ask("Display Name", "Loot", LootChestWandTag.DISPLAY_NAME);

		prompts.cancel(player);

		assertFalse(new ItemBuilder(item).hasNBTTag(LootChestWandTag.DISPLAY_NAME.toString()));
		verifyNoInteractions(scheduler);
	}

}
