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
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleasePipeline;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleaseReason;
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
 * 0.23.2 admin uncuff (P-N05-3, CJ-17): {@code /glw uncuff <player>} ends the detention through the release pipeline
 * (reason ADMIN) and never calls {@code DetainmentService.release} directly.
 */
@DisplayName("/glw uncuff <player> - release pipeline")
class UncuffCommandPipelineTest {

	private BukkitStatics     bukkit;
	private DetainmentService detainment;
	private ReleasePipeline   pipeline;
	private CommandMessages   messages;
	private UncuffCommand     command;
	private CommandSender     sender;

	@BeforeEach
	void setUp() {
		bukkit = BukkitStatics.install();

		InformationManager information = mock(InformationManager.class);
		when(information.getCommands()).thenReturn(Map.of());
		Command.setInformationManager(information);

		detainment = mock(DetainmentService.class);
		pipeline   = mock(ReleasePipeline.class);
		messages   = mock(CommandMessages.class);
		when(messages.format(any(CommandMessages.Key.class), anyMap())).thenAnswer(
				invocation -> invocation.getArgument(0, CommandMessages.Key.class).name());
		when(messages.usage(anyString())).thenAnswer(invocation -> "USAGE " + invocation.getArgument(0, String.class));
		sender = mock(CommandSender.class);

		command = new UncuffCommand(mock(JavaPlugin.class), detainment, pipeline, messages);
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
		bukkit.statics().when(() -> Bukkit.getPlayer(name)).thenReturn(player);
		return player;
	}

	@Test
	@DisplayName("a cuffed player is released through the pipeline as ADMIN and the staff member is told")
	void uncuff_goesThroughThePipeline() {
		Player target = online("Steve");
		when(detainment.isHandcuffed(target)).thenReturn(true);

		command.uncuff(sender, "Steve");

		verify(pipeline).release(target, ReleaseReason.ADMIN);
		verify(detainment, never()).release(any());
		verify(sender).sendMessage("CUFF_RELEASED");
	}

	@Test
	@DisplayName("a player who is not cuffed gets the shipped answer and the pipeline is never called")
	void uncuff_notCuffed_noRelease() {
		Player target = online("Steve");
		when(detainment.isHandcuffed(target)).thenReturn(false);

		command.uncuff(sender, "Steve");

		verify(sender).sendMessage("CUFF_NOT_CUFFED");
		verifyNoInteractions(pipeline);
	}

	@Test
	@DisplayName("an offline name is answered with Player_Not_Found and nothing is released")
	void uncuff_offline() {
		bukkit.statics().when(() -> Bukkit.getPlayer("Ghost")).thenReturn(null);

		command.uncuff(sender, "Ghost");

		verify(sender).sendMessage("PLAYER_NOT_FOUND");
		verifyNoInteractions(pipeline);
	}

	@Test
	@DisplayName("a cuffed player running /glw uncuff on himself with no argument is released through the pipeline too")
	void uncuff_selfNoArgument_goesThroughThePipeline() {
		Player self = mock(Player.class);
		when(self.getName()).thenReturn("Alex");
		when(detainment.isHandcuffed(self)).thenReturn(true);

		command.onExecute(null, self, new String[0]);

		verify(pipeline).release(self, ReleaseReason.ADMIN);
		verify(detainment, never()).release(any());
	}
}
