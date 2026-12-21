package org.luckyraven.gangland.listener.player;

import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent.Status;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.file.configuration.Settings;
import org.luckyraven.gangland.util.GanglandChatUtil;
import org.luckyraven.keystone.model.ModelService;
import org.luckyraven.keystone.sound.ResourcePackTracker;
import org.mockito.MockedStatic;

import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("LoadResourcePackListener - the model service learns when a player's pack loaded")
class LoadResourcePackListenerTest {

	private MockedStatic<Settings> settings;
	private MockedStatic<GanglandChatUtil> chat;
	private ModelService           models;
	private Player                 player;
	private LoadResourcePackListener listener;

	@BeforeEach
	void setUp() {
		settings = mockStatic(Settings.class, CALLS_REAL_METHODS);
		settings.when(Settings::isResourcePackEnabled).thenReturn(true);
		settings.when(Settings::isResourcePackKick).thenReturn(false);
		// The chat helper reads the Messages provider, a static another test may or may not have set.
		chat = mockStatic(GanglandChatUtil.class, invocation -> "message");

		models   = mock(ModelService.class);
		player   = mock(Player.class);
		when(player.spigot()).thenReturn(mock(Player.Spigot.class));
		listener = new LoadResourcePackListener(mock(ResourcePackTracker.class), models);
	}

	@AfterEach
	void tearDown() {
		chat.close();
		settings.close();
	}

	private void status(Status status) {
		PlayerResourcePackStatusEvent event = mock(PlayerResourcePackStatusEvent.class);
		when(event.getPlayer()).thenReturn(player);
		when(event.getStatus()).thenReturn(status);
		listener.onResourcePackStatus(event);
	}

	@Test
	@DisplayName("SUCCESSFULLY_LOADED tells the model service the pack is loaded")
	void loaded_marksThePackLoaded() {
		status(Status.SUCCESSFULLY_LOADED);

		verify(models).setPackLoaded(player, true);
	}

	@Test
	@DisplayName("DECLINED and FAILED_DOWNLOAD put the player back on the built look, also after an earlier load")
	void declinedAndFailed_switchToTheBuiltLook() {
		status(Status.SUCCESSFULLY_LOADED);
		status(Status.DECLINED);
		status(Status.FAILED_DOWNLOAD);

		verify(models, times(1)).setPackLoaded(player, true);
		verify(models, times(2)).setPackLoaded(player, false);
	}

	@Test
	@DisplayName("SC-1: FAILED_RELOAD, INVALID_URL and DISCARDED (added after 1.16.5) put the player back on the built look")
	void newerFailureStatuses_switchToTheBuiltLook() {
		status(Status.SUCCESSFULLY_LOADED);
		for (String name : new String[]{"FAILED_RELOAD", "INVALID_URL", "DISCARDED"}) {
			// The 1.16.5 enum has no such constant: a mock answers its name, as the newer server's constant would.
			Status newer = mock(Status.class);
			when(newer.name()).thenReturn(name);
			status(newer);
		}

		verify(models, times(1)).setPackLoaded(player, true);
		verify(models, times(3)).setPackLoaded(player, false);
	}
}
