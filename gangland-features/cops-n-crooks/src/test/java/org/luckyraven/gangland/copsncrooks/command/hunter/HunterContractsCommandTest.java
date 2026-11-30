package org.luckyraven.gangland.copsncrooks.command.hunter;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.hunter.HunterMessages;
import org.luckyraven.gangland.copsncrooks.hunter.license.ContractsView;
import org.luckyraven.gangland.copsncrooks.hunter.license.LicenseService;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.datastructure.Tree;
import org.luckyraven.keystone.testkit.BukkitStatics;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** 0.22.0 P-LIC-2 (lane licence): {@code /glw hunter contracts} opens the contract list for a licensed hunter only. */
@DisplayName("/glw hunter contracts (P-LIC-2)")
class HunterContractsCommandTest {

	private final UUID steveId = UUID.fromString("00000000-0000-0000-0000-0000000000a1");

	private LicenseService         licenses;
	private ContractsView          view;
	private HunterMessages         messages;
	private HunterContractsCommand command;
	private Player                 steve;

	private BukkitStatics bukkit;

	@AfterEach
	void tearDown() {
		bukkit.close();
	}

	@BeforeEach
	void setUp() {
		bukkit   = BukkitStatics.install();
		licenses = mock(LicenseService.class);
		view     = mock(ContractsView.class);
		messages = mock(HunterMessages.class);
		steve    = mock(Player.class);
		when(steve.getUniqueId()).thenReturn(steveId);
		when(licenses.enabled()).thenReturn(true);
		when(messages.format(any(HunterMessages.Key.class), anyMap())).thenAnswer(
				invocation -> invocation.getArgument(0, HunterMessages.Key.class).name());

		command = new HunterContractsCommand(mock(JavaPlugin.class), new Tree<>(), mock(Argument.class), licenses, view,
		                                     messages);
	}

	@Test
	@DisplayName("the node permission is gangland.command.hunter.contracts (a player verb, declared in plugin.yml)")
	void nodePermission() {
		Argument parent = mock(Argument.class);
		when(parent.getPermission()).thenReturn("gangland.command.hunter");

		HunterContractsCommand built = new HunterContractsCommand(mock(JavaPlugin.class), new Tree<>(), parent, licenses,
		                                                          view, messages);

		assertEquals("gangland.command.hunter.contracts", built.getPermission());
	}

	@Test
	@DisplayName("a licensed hunter gets the list")
	void licensedOpensTheList() {
		when(licenses.isLicensed(steveId)).thenReturn(true);

		command.run(steve);

		verify(view).open(steve);
	}

	@Test
	@DisplayName("an unlicensed player is told to buy one and no list opens")
	void unlicensedRefused() {
		when(licenses.isLicensed(steveId)).thenReturn(false);

		command.run(steve);

		verify(steve).sendMessage("LICENSE_REQUIRED");
		verify(view, never()).open(any(Player.class));
	}

	@Test
	@DisplayName("with the licence disabled the player is told so, even if he holds one")
	void disabledRefused() {
		when(licenses.enabled()).thenReturn(false);
		when(licenses.isLicensed(steveId)).thenReturn(true);

		command.run(steve);

		verify(steve).sendMessage("LICENSE_DISABLED");
		verify(view, never()).open(any(Player.class));
	}

	@Test
	@DisplayName("the console cannot take contracts: told players only")
	void consoleRefused() {
		CommandSender console = mock(CommandSender.class);

		command.run(console);

		verify(console).sendMessage("LICENSE_PLAYERS_ONLY");
		verifyNoInteractions(view);
	}
}
