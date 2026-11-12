package org.luckyraven.gangland.copsncrooks.command.bail;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.command.Command;
import org.luckyraven.gangland.command.data.InformationManager;
import org.luckyraven.gangland.copsncrooks.command.CommandMessages;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.bail.BailResult;
import org.luckyraven.gangland.copsncrooks.detainment.bail.BailService;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 0.22.0 bail (P-BAIL-1, P-BAIL-3): {@code /glw bail <player>} pays a jailed friend's bail, answers both sides for every
 * {@link BailResult}, and tab-completes only the online JAILED players.
 */
@DisplayName("/glw bail <player>")
class BailCommandTest {

	private BukkitStatics     bukkit;
	private BailService       bailService;
	private DetainmentService detainment;
	private CommandMessages   messages;
	private BailCommand       command;

	@BeforeEach
	void setUp() {
		bukkit = BukkitStatics.install(); // SubArgument registers a Bukkit permission on construction

		InformationManager information = mock(InformationManager.class);
		when(information.getCommands()).thenReturn(Map.of());
		Command.setInformationManager(information);

		bailService = mock(BailService.class);
		detainment  = mock(DetainmentService.class);
		messages    = mock(CommandMessages.class);
		when(messages.format(any(CommandMessages.Key.class), anyMap())).thenAnswer(
				invocation -> invocation.getArgument(0, CommandMessages.Key.class).name());
		when(messages.usage(anyString())).thenAnswer(invocation -> "USAGE " + invocation.getArgument(0, String.class));

		command = new BailCommand(mock(JavaPlugin.class), bailService, detainment, messages);
	}

	@AfterEach
	void tearDown() {
		Command.setInformationManager(null);
		bukkit.close();
	}

	private Player online(String name) {
		Player player = mock(Player.class);
		when(player.getName()).thenReturn(name);
		when(player.isOnline()).thenReturn(true);
		bukkit.statics().when(() -> Bukkit.getPlayerExact(name)).thenReturn(player);
		return player;
	}

	@Test
	@DisplayName("a paid bail tells the payer who and how much, and tells the friend who freed him")
	void success_answersBothSides() {
		Player payer  = online("Alex");
		Player target = online("Steve");
		when(bailService.tryPayBailFor(payer, target)).thenReturn(BailResult.SUCCESS);
		when(bailService.computeCost(target)).thenReturn(3_500.0);

		command.pay(payer, "Steve");

		ArgumentCaptor<Map<String, String>> values = ArgumentCaptor.forClass(Map.class);
		verify(messages).format(eq(CommandMessages.Key.BAIL_PAID), values.capture());
		assertEquals("Steve", values.getValue().get("target"));
		assertEquals("3,500", values.getValue().get("cost"));
		verify(payer).sendMessage("BAIL_PAID");

		verify(messages).format(eq(CommandMessages.Key.BAIL_RECEIVED), anyMap());
		verify(target).sendMessage("BAIL_RECEIVED");
	}

	@Test
	@DisplayName("every refusal answers the payer with its own line and never tells the friend")
	void refusals_answerThePayerOnly() {
		Map<BailResult, CommandMessages.Key> expected = Map.of(
				BailResult.SELF, CommandMessages.Key.BAIL_SELF,
				BailResult.TARGET_NOT_JAILED, CommandMessages.Key.BAIL_TARGET_NOT_JAILED,
				BailResult.TARGET_OFFLINE, CommandMessages.Key.PLAYER_NOT_FOUND,
				BailResult.PAYER_RESTRAINED, CommandMessages.Key.BAIL_PAYER_RESTRAINED,
				BailResult.COOLDOWN, CommandMessages.Key.BAIL_COOLDOWN,
				BailResult.TARGET_CAP, CommandMessages.Key.BAIL_TARGET_CAP,
				BailResult.INSUFFICIENT_FUNDS, CommandMessages.Key.BAIL_INSUFFICIENT_FUNDS,
				BailResult.ECONOMY_ERROR, CommandMessages.Key.BAIL_ECONOMY_ERROR,
				BailResult.DISABLED, CommandMessages.Key.BAIL_DISABLED);

		for (Map.Entry<BailResult, CommandMessages.Key> entry : expected.entrySet()) {
			Player payer  = online("Payer" + entry.getKey());
			Player target = online("Friend" + entry.getKey());
			when(bailService.tryPayBailFor(payer, target)).thenReturn(entry.getKey());

			command.pay(payer, "Friend" + entry.getKey());

			verify(payer).sendMessage(entry.getValue().name());
			verify(target, never()).sendMessage(anyString());
		}
	}

	@Test
	@DisplayName("a name that is not online is answered with Player_Not_Found and no bail is attempted")
	void unknownPlayer() {
		Player payer = online("Alex");
		bukkit.statics().when(() -> Bukkit.getPlayerExact("Ghost")).thenReturn(null);

		command.pay(payer, "Ghost");

		verify(payer).sendMessage("PLAYER_NOT_FOUND");
		verify(bailService, never()).tryPayBailFor(any(), any());
	}

	@Test
	@DisplayName("the console has no wallet: it is told to be a player and nothing is attempted")
	void consoleRefused() {
		CommandSender console = mock(CommandSender.class);
		online("Steve");

		command.pay(console, "Steve");

		verify(console).sendMessage("NOT_PLAYER");
		verifyNoInteractions(bailService);
	}

	@Test
	@DisplayName("tab completion lists online JAILED players only")
	void tabCompletesJailedOnly() {
		Player jailed  = online("Steve");
		Player free    = online("Alex");
		Player cuffed  = online("Bob");
		when(detainment.isJailed(jailed)).thenReturn(true);
		when(detainment.isJailed(free)).thenReturn(false);
		when(detainment.isJailed(cuffed)).thenReturn(false);
		bukkit.statics().when(Bukkit::getOnlinePlayers).thenAnswer(invocation -> List.of(jailed, free, cuffed));

		assertEquals(List.of("Steve"), command.completions());
	}
}
