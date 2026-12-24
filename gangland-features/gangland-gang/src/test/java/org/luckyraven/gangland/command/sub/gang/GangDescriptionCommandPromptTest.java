package org.luckyraven.gangland.command.sub.gang;

import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.core.user.User;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.keystone.message.MessageProvider;
import org.luckyraven.gangland.file.configuration.Messages;
import org.luckyraven.gangland.file.configuration.Settings;
import org.luckyraven.gangland.gang.Gang;
import org.luckyraven.gangland.gang.GangManager;
import org.luckyraven.gangland.gang.member.MemberManager;
import org.luckyraven.gangland.gang.permission.GangPermissions;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.datastructure.Tree;
import org.luckyraven.keystone.inventory.prompt.PromptResponse;
import org.luckyraven.keystone.inventory.prompt.RecordingTextPrompts;
import org.luckyraven.keystone.inventory.prompt.TextPrompt;
import org.mockito.MockedStatic;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@DisplayName("/glw gang description asks through the text prompt")
class GangDescriptionCommandPromptTest {

	private MockedStatic<Bukkit>          bukkit;
	private MockedStatic<Settings>        settings;
	private MockedStatic<GangPermissions> permissions;
	private UserManager<Player>           userManager;
	private Player                        player;
	private User<Player>                  user;
	private Gang                          gang;
	private RecordingTextPrompts          prompts;

	@BeforeEach
	@SuppressWarnings("unchecked")
	void setUp() {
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
		settings = mockStatic(Settings.class, CALLS_REAL_METHODS);
		settings.when(Settings::getMoneySymbol).thenReturn("$");
		settings.when(Settings::getLanguagePicked).thenReturn("en");
		bukkit      = mockStatic(Bukkit.class);
		PluginManager pluginManager = mock(PluginManager.class);
		Server server = mock(Server.class);
		when(server.getPluginManager()).thenReturn(pluginManager);
		bukkit.when(Bukkit::getServer).thenReturn(server);
		bukkit.when(Bukkit::getPluginManager).thenReturn(pluginManager);
		permissions = mockStatic(GangPermissions.class);
		permissions.when(() -> GangPermissions.allows(any(), any(), any())).thenReturn(true);

		player = mock(Player.class);
		when(player.getUniqueId()).thenReturn(UUID.randomUUID());
		user = mock(User.class);
		when(user.hasGang()).thenReturn(true);
		when(user.getGangId()).thenReturn(1);
		userManager = mock(UserManager.class);
		when(userManager.getUser(player)).thenReturn(user);
		gang = mock(Gang.class);
		when(gang.getDescription()).thenReturn("old words");
		GangManager gangManager = mock(GangManager.class);
		when(gangManager.getGang(1)).thenReturn(gang);
		prompts = new RecordingTextPrompts();

		new GangDescriptionCommand(mock(JavaPlugin.class), mock(Tree.class), mock(Argument.class), userManager,
		                           mock(MemberManager.class), gangManager, prompts)
				.action().accept(null, player, new String[0]);
	}

	@AfterEach
	void tearDown() {
		permissions.close();
		bukkit.close();
		settings.close();
	}

	@Test
	@DisplayName("the prompt is titled and pre-filled with the current description")
	void opens() {
		TextPrompt prompt = prompts.current(player);

		assertEquals("Gang description", prompt.title());
		assertEquals("old words", prompt.initialText());
	}

	@Test
	@DisplayName("a new text changes the description and closes")
	void accepts() {
		PromptResponse response = prompts.submit(player, "new words");

		verify(gang).setDescription("new words");
		assertFalse(response.keepsOpen());
	}

	@Test
	@DisplayName("an empty or unchanged text says no change and keeps the prompt open")
	void refusesNoChange() {
		assertTrue(prompts.submit(player, "").keepsOpen());
		assertTrue(prompts.submit(player, "old words").keepsOpen());

		verify(gang, never()).setDescription(any());
		verify(player, times(2)).sendMessage(Messages.GANG_DESCRIPTION_NO_CHANGE.toString());
	}

	@Test
	@DisplayName("a player whose user is gone changes nothing")
	void userGone() {
		when(userManager.getUser(player)).thenReturn(null);

		assertTrue(prompts.submit(player, "new words").keepsOpen());
		verify(gang, never()).setDescription(any());
	}

	@Test
	@DisplayName("GL-R-04: a player who lost the permission while the question was open changes nothing")
	void permissionLost() {
		permissions.when(() -> GangPermissions.allows(any(), any(), any())).thenReturn(false);
		permissions.when(() -> GangPermissions.refusal(GangPermissions.DESCRIPTION)).thenReturn("refused");

		assertFalse(prompts.submit(player, "new words").keepsOpen());

		verify(gang, never()).setDescription(any());
		verify(user).sendMessage("refused");
	}

	@Test
	@DisplayName("GL-R-04: a player who left his gang while the question was open is told so and changes nothing")
	void gangLeft() {
		when(user.hasGang()).thenReturn(false);
		when(user.getGangId()).thenReturn(-1);

		assertFalse(prompts.submit(player, "new words").keepsOpen());

		verify(gang, never()).setDescription(any());
		verify(player).sendMessage(Messages.MUST_CREATE_GANG.toString());
	}

	@Test
	@DisplayName("cancelling changes nothing")
	void cancels() {
		prompts.cancel(player);

		verify(gang, never()).setDescription(any());
		assertNull(prompts.current(player));
	}

}
