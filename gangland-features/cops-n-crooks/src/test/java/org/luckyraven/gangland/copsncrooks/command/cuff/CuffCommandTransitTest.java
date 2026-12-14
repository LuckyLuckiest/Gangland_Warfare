package org.luckyraven.gangland.copsncrooks.command.cuff;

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
import org.luckyraven.gangland.copsncrooks.detainment.transit.TransitService;
import org.luckyraven.gangland.copsncrooks.detainment.transport.TransportService;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.mockito.InOrder;

import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 0.23.2 admin cuff (P-N05-1, CJ-17): {@code /glw cuff <player>} handcuffs and then starts the arrest transit (escort
 * or timer) exactly as a cop cuff does; the shipped refusals stay.
 */
@DisplayName("/glw cuff <player> - transit")
class CuffCommandTransitTest {

	private BukkitStatics     bukkit;
	private DetainmentService detainment;
	private TransitService    transit;
	private TransportService  transport;
	private CommandMessages   messages;
	private CuffCommand       command;
	private CommandSender     sender;

	@BeforeEach
	void setUp() {
		bukkit = BukkitStatics.install();

		InformationManager information = mock(InformationManager.class);
		when(information.getCommands()).thenReturn(Map.of());
		Command.setInformationManager(information);

		detainment = mock(DetainmentService.class);
		transit    = mock(TransitService.class);
		transport  = mock(TransportService.class);
		messages   = mock(CommandMessages.class);
		when(messages.format(any(CommandMessages.Key.class), anyMap())).thenAnswer(
				invocation -> invocation.getArgument(0, CommandMessages.Key.class).name());
		when(messages.usage(anyString())).thenAnswer(invocation -> "USAGE " + invocation.getArgument(0, String.class));
		sender = mock(CommandSender.class);

		command = new CuffCommand(mock(JavaPlugin.class), detainment, transit, transport, messages);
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
		when(player.getUniqueId()).thenReturn(java.util.UUID.randomUUID());
		bukkit.statics().when(() -> Bukkit.getPlayer(name)).thenReturn(player);
		return player;
	}

	@Test
	@DisplayName("a free player is handcuffed first, then the transit is scheduled, then the staff member is told")
	void adminCuff_schedulesTransit() {
		Player target = online("Steve");

		command.cuff(sender, "Steve");

		InOrder order = inOrder(detainment, transit, sender);
		order.verify(detainment).handcuff(target);
		order.verify(transit).schedule(target);
		order.verify(sender).sendMessage("CUFF_HANDCUFFED");
	}

	@Test
	@DisplayName("a player who is already handcuffed gets the shipped refusal and no second transit")
	void adminCuff_alreadyCuffed_noSecondSchedule() {
		Player target = online("Steve");
		when(detainment.isHandcuffed(target)).thenReturn(true);

		command.cuff(sender, "Steve");

		verify(sender).sendMessage("CUFF_ALREADY_CUFFED");
		verify(detainment, never()).handcuff(any());
		verifyNoInteractions(transit);
	}

	@Test
	@DisplayName("an offline name is answered with Player_Not_Found and nothing is cuffed or scheduled")
	void adminCuff_offline_nothing() {
		bukkit.statics().when(() -> Bukkit.getPlayer("Ghost")).thenReturn(null);

		command.cuff(sender, "Ghost");

		verify(sender).sendMessage("PLAYER_NOT_FOUND");
		verify(detainment, never()).handcuff(any());
		verifyNoInteractions(transit);
	}

	@Test
	@DisplayName("the transit mode line reads the leg after the schedule, so a missing transport service cannot throw")
	void adminCuff_transportAnswersNoLeg_stillCuffs() {
		Player target = online("Alex");
		when(transport.hasLeg(target.getUniqueId())).thenReturn(false);

		command.cuff(sender, "Alex");

		verify(transit).schedule(target);
		verify(transport).hasLeg(target.getUniqueId());
	}

	@Test
	@DisplayName("a jailed player is refused with Jail_Already_Jailed: no cuff, no transit")
	void adminCuff_jailed_noCuffNoSchedule() {
		Player target = online("Jailbird");
		when(detainment.isJailed(target)).thenReturn(true);

		command.cuff(sender, "Jailbird");

		verify(sender).sendMessage("JAIL_ALREADY_JAILED");
		verify(detainment, never()).handcuff(any());
		verifyNoInteractions(transit);
	}
}
