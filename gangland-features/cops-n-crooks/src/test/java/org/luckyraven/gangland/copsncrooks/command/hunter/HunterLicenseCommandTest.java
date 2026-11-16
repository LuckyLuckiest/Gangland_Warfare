package org.luckyraven.gangland.copsncrooks.command.hunter;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.hunter.HunterMessages;
import org.luckyraven.gangland.copsncrooks.hunter.license.LicenseService;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.datastructure.Tree;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** 0.22.0 P-LIC-1 (lane licence): {@code /glw hunter license} buys a licence, or shows when yours expires. */
@DisplayName("/glw hunter license (P-LIC-1)")
class HunterLicenseCommandTest {

	private static final long EXPIRY = 1_900_000_000_000L;

	private LicenseService       licenses;
	private HunterMessages       messages;
	private HunterLicenseCommand command;
	private Player               steve;

	private BukkitStatics bukkit;

	@AfterEach
	void tearDown() {
		bukkit.close();
	}

	@BeforeEach
	void setUp() {
		bukkit   = BukkitStatics.install();
		licenses = mock(LicenseService.class);
		messages = mock(HunterMessages.class);
		steve    = mock(Player.class);
		when(messages.format(any(HunterMessages.Key.class), anyMap())).thenAnswer(
				invocation -> invocation.getArgument(0, HunterMessages.Key.class).name());

		command = new HunterLicenseCommand(mock(JavaPlugin.class), new Tree<>(), mock(Argument.class), licenses,
		                                   messages);
	}

	private static String dateOf(long epochMs) {
		return LocalDate.ofInstant(Instant.ofEpochMilli(epochMs), ZoneId.systemDefault()).toString();
	}

	@Test
	@DisplayName("the node permission is gangland.command.hunter.license (a player verb, declared in plugin.yml)")
	void nodePermission() {
		Argument parent = mock(Argument.class);
		when(parent.getPermission()).thenReturn("gangland.command.hunter");

		HunterLicenseCommand built = new HunterLicenseCommand(mock(JavaPlugin.class), new Tree<>(), parent, licenses,
		                                                      messages);

		assertEquals("gangland.command.hunter.license", built.getPermission());
	}

	@Test
	@DisplayName("buying: the player is told he is licensed until the date")
	void bought() {
		when(licenses.buy(steve)).thenReturn(new LicenseService.Receipt(LicenseService.Result.BOUGHT, EXPIRY));

		command.run(steve);

		ArgumentCaptor<Map<String, String>> values = ArgumentCaptor.forClass(Map.class);
		verify(messages).format(eq(HunterMessages.Key.LICENSE_BOUGHT), values.capture());
		assertEquals(dateOf(EXPIRY), values.getValue().get("date"));
		verify(steve).sendMessage("LICENSE_BOUGHT");
	}

	@Test
	@DisplayName("running it again while licensed shows the expiry (License_Active), not the buy line")
	void alreadyLicensedShowsTheExpiry() {
		when(licenses.buy(steve)).thenReturn(new LicenseService.Receipt(LicenseService.Result.ALREADY_LICENSED, EXPIRY));

		command.run(steve);

		ArgumentCaptor<Map<String, String>> values = ArgumentCaptor.forClass(Map.class);
		verify(messages).format(eq(HunterMessages.Key.LICENSE_ACTIVE), values.capture());
		assertEquals(dateOf(EXPIRY), values.getValue().get("date"));
		verify(steve).sendMessage("LICENSE_ACTIVE");
		verify(steve, never()).sendMessage("LICENSE_BOUGHT");
	}

	@Test
	@DisplayName("a short wallet or an economy error says so; a disabled licence says so")
	void refusals() {
		when(licenses.buy(steve)).thenReturn(new LicenseService.Receipt(LicenseService.Result.INSUFFICIENT_FUNDS, 0));
		command.run(steve);
		verify(steve).sendMessage("LICENSE_NO_FUNDS");

		Player alex = mock(Player.class);
		when(licenses.buy(alex)).thenReturn(new LicenseService.Receipt(LicenseService.Result.ECONOMY_ERROR, 0));
		command.run(alex);
		verify(alex).sendMessage("LICENSE_NO_FUNDS");

		Player bob = mock(Player.class);
		when(licenses.buy(bob)).thenReturn(new LicenseService.Receipt(LicenseService.Result.DISABLED, 0));
		command.run(bob);
		verify(bob).sendMessage("LICENSE_DISABLED");
	}

	@Test
	@DisplayName("the console cannot hold a licence: told players only, nothing is bought")
	void consoleRefused() {
		CommandSender console = mock(CommandSender.class);

		command.run(console);

		verify(console).sendMessage("LICENSE_PLAYERS_ONLY");
		verifyNoInteractions(licenses);
	}
}
