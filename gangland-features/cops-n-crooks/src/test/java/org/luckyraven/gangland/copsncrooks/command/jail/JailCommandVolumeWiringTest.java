package org.luckyraven.gangland.copsncrooks.command.jail;

import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.command.Command;
import org.luckyraven.gangland.command.data.InformationManager;
import org.luckyraven.gangland.copsncrooks.command.CommandMessages;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentRegistry;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.intake.JailIntakeService;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleasePipeline;
import org.luckyraven.gangland.copsncrooks.integration.detainment.DetainmentSettings;
import org.luckyraven.gangland.copsncrooks.jail.JailExitService;
import org.luckyraven.gangland.copsncrooks.jail.JailMessages;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.jail.JailService;
import org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawnManager;
import org.luckyraven.gangland.copsncrooks.station.StationRegistry;
import org.luckyraven.gangland.copsncrooks.jail.JailTestSupport;
import org.luckyraven.gangland.copsncrooks.jail.volume.JailVolumes.Part;
import org.luckyraven.gangland.copsncrooks.setup.SetupSelections;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.testkit.BukkitStatics;

import java.util.Arrays;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * P-JAIL-1 end to end through the real {@code JailCommand} argument tree: {@code /glw jail volume <id> <part>} is
 * registered under {@code jail} and reaches {@code JailVolumes} with the wand selection, and {@code /glw jail info <id>}
 * is handed the volumes.
 */
@DisplayName("JailCommand - the volume sub-command is wired")
class JailCommandVolumeWiringTest {

	private BukkitStatics     bukkit;
	private JailTestSupport   support;
	private SetupSelections   selections;
	private JailMessages      jailMessages;
	private JailCommand       command;
	private Player            admin;
	private UUID              adminId;

	@BeforeEach
	void setUp() {
		bukkit = BukkitStatics.install();
		Command.setInformationManager(mock(InformationManager.class)); // the help layer the constructor reads

		support = new JailTestSupport();
		JailRegistry jails = new JailRegistry();
		jails.setJailLocation(1, support.at(0, 64, 0), 4);
		selections = new SetupSelections();
		jailMessages = mock(JailMessages.class);
		when(jailMessages.format(any(JailMessages.Key.class), anyMap()))
				.thenAnswer(invocation -> "J:" + invocation.getArgument(0));
		CommandMessages commandMessages = mock(CommandMessages.class);
		when(commandMessages.format(any(CommandMessages.Key.class), anyMap())).thenReturn("line");

		command = new JailCommand(mock(JavaPlugin.class), mock(JailService.class), jails,
		                          mock(DetainmentService.class), mock(DetainmentRegistry.class),
		                          mock(JailIntakeService.class), mock(ReleasePipeline.class),
		                          mock(JailExitService.class), mock(DetainmentSettings.class), commandMessages,
		                          support.volumes, selections, jailMessages,
		                          mock(StationRegistry.class), mock(CopSpawnManager.class));
		command.initializeArguments();

		adminId = UUID.randomUUID();
		admin   = mock(Player.class);
		when(admin.getUniqueId()).thenReturn(adminId);
		when(admin.spigot()).thenReturn(mock(Player.Spigot.class));
	}

	@AfterEach
	void tearDown() {
		bukkit.close();
		Command.setInformationManager(null);
	}

	private Argument sub(Argument parent, String name) {
		for (var child : parent.getNode().getChildren()) {
			if (Arrays.asList(child.getData().getArguments()).contains(name)) return child.getData();
		}
		return null;
	}

	@Test
	@DisplayName("jail volume <id> <part> saves the wand selection through the real JailVolumes")
	void volumeSubSavesTheSelection() {
		selections.get(adminId).set(support.at(0, 60, 0), true);
		selections.get(adminId).set(support.at(10, 70, 10), false);

		Argument volume = sub(command.getArgument(), "volume");
		assertNotNull(volume, "volume is not registered under /glw jail");
		Argument idArg   = volume.getNode().getChildren().get(0).getData();
		Argument partArg = idArg.getNode().getChildren().get(0).getData();
		partArg.getAction().accept(partArg, admin, new String[] {"jail", "volume", "1", "cells"});

		assertTrue(support.volumes.contains(1, Part.CELLS, support.at(5, 65, 5)));
		verify(admin).sendMessage("J:" + JailMessages.Key.VOLUME_SAVED);
	}

	@Test
	@DisplayName("typing only the jail id (no part) shows the usage and saves nothing")
	void idWithoutPartShowsUsage() {
		when(jailMessages.usage(any())).thenAnswer(invocation -> "U:" + invocation.getArgument(0));
		Argument volume = sub(command.getArgument(), "volume");
		assertNotNull(volume);
		Argument idArg = volume.getNode().getChildren().get(0).getData();

		idArg.getAction().accept(idArg, admin, new String[] {"jail", "volume", "1"});

		assertTrue(support.regions.all().isEmpty());
		verify(admin).sendMessage("U:/glw jail volume <jailId> <part>");
	}

	@Test
	@DisplayName("the bare command /glw jail volume shows the usage")
	void bareVolumeShowsUsage() {
		when(jailMessages.usage(any())).thenAnswer(invocation -> "U:" + invocation.getArgument(0));
		Argument volume = sub(command.getArgument(), "volume");
		assertNotNull(volume);

		volume.executeArgument(admin, new String[0]);

		verify(admin).sendMessage("U:/glw jail volume <jailId> <part>");
	}

	@Test
	@DisplayName("jail info <id> is handed the volumes: a jail with a yard lists it")
	void infoListsTheVolumes() {
		support.regions.create("jail-1-yard", support.at(0, 60, 0), support.at(4, 64, 4), "jail_yard");
		Argument info  = sub(command.getArgument(), "info");
		assertNotNull(info);
		Argument idArg = info.getNode().getChildren().get(0).getData();

		idArg.getAction().accept(idArg, admin, new String[] {"jail", "info", "1"});

		verify(admin).sendMessage("J:" + JailMessages.Key.INFO_VOLUMES);
		assertEquals(1, support.volumes.list(1).size());
	}
}
