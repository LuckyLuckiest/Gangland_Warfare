package org.luckyraven.gangland.copsncrooks.command.jail;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.jail.JailMessages;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.jail.JailTestSupport;
import org.luckyraven.gangland.copsncrooks.jail.volume.JailVolumes.Part;
import org.luckyraven.gangland.copsncrooks.setup.SetupSelections;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.datastructure.Tree;
import org.luckyraven.keystone.testkit.BukkitStatics;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * P-JAIL-1: {@code /glw jail volume <jailId> <cells|quarry|yard>} stores the wand selection (read only) as that part of
 * the jail through {@code JailVolumes}.
 */
@DisplayName("/glw jail volume <jailId> <part>")
class JailVolumeCommandTest {

	private BukkitStatics     bukkit;
	private JailTestSupport   support;
	private JailRegistry      jails;
	private SetupSelections   selections;
	private JailMessages      messages;
	private JailVolumeCommand command;
	private Player            admin;
	private UUID              adminId;

	@BeforeEach
	void setUp() {
		bukkit = BukkitStatics.install(); // SubArgument registers a Bukkit permission on construction

		support    = new JailTestSupport();
		jails      = new JailRegistry();
		jails.setJailLocation(1, support.at(0, 64, 0), 4);
		selections = new SetupSelections();
		messages   = mock(JailMessages.class);
		when(messages.format(any(JailMessages.Key.class), anyMap()))
				.thenAnswer(invocation -> "M:" + invocation.getArgument(0));
		when(messages.usage(anyString())).thenAnswer(invocation -> "U:" + invocation.getArgument(0));

		command = new JailVolumeCommand(mock(JavaPlugin.class), new Tree<>(), mock(Argument.class), jails,
		                                support.volumes, selections, messages);

		adminId = UUID.randomUUID();
		admin   = mock(Player.class);
		when(admin.getUniqueId()).thenReturn(adminId);
	}

	@AfterEach
	void tearDown() {
		bukkit.close();
	}

	private void select(boolean pos1, boolean pos2) {
		if (pos1) selections.get(adminId).set(support.at(0, 60, 0), true);
		if (pos2) selections.get(adminId).set(support.at(10, 70, 10), false);
	}

	@Test
	@DisplayName("pos1 and pos2 set: the selection becomes the tagged region jail-1-cells, also restricted")
	void savesSelectionAsTaggedRegion() {
		select(true, true);

		command.apply(admin, "1", "cells");

		assertEquals(1, support.regions.withTag("jail_cells").size());
		assertEquals("jail-1-cells", support.regions.withTag("jail_cells").get(0).getName());
		assertEquals(1, support.regions.withTag("restricted").size(), "the cell block is restricted");
		assertTrue(support.volumes.contains(1, Part.CELLS, support.at(5, 65, 5)));
		verify(admin).sendMessage("M:" + JailMessages.Key.VOLUME_SAVED);
	}

	@Test
	@DisplayName("quarry and yard are saved with their own tag and no restricted tag")
	void quarryAndYard() {
		select(true, true);

		command.apply(admin, "1", "quarry");
		command.apply(admin, "1", "yard");

		assertEquals(1, support.regions.withTag("jail_quarry").size());
		assertEquals(1, support.regions.withTag("jail_yard").size());
		assertTrue(support.regions.withTag("restricted").isEmpty());
	}

	@Test
	@DisplayName("the part name is case-insensitive")
	void partIsCaseInsensitive() {
		select(true, true);

		command.apply(admin, "1", "QuArRy");

		assertEquals(1, support.regions.withTag("jail_quarry").size());
	}

	@Test
	@DisplayName("no pos2 is refused with a message and nothing is saved")
	void incompleteSelectionRefused() {
		select(true, false);

		command.apply(admin, "1", "yard");

		assertTrue(support.regions.all().isEmpty());
		verify(admin).sendMessage("M:" + JailMessages.Key.INCOMPLETE_SELECTION);
	}

	@Test
	@DisplayName("an admin who never used the wand is refused the same way")
	void noSelectionAtAllRefused() {
		command.apply(admin, "1", "yard");

		assertTrue(support.regions.all().isEmpty());
		verify(admin).sendMessage("M:" + JailMessages.Key.INCOMPLETE_SELECTION);
	}

	@Test
	@DisplayName("an unknown jail id is refused and nothing is saved")
	void unknownJailRefused() {
		select(true, true);

		command.apply(admin, "99", "cells");

		assertTrue(support.regions.all().isEmpty());
		verify(admin).sendMessage("M:" + JailMessages.Key.UNKNOWN_JAIL);
	}

	@Test
	@DisplayName("a non-numeric jail id is a bad operand")
	void badIdRefused() {
		select(true, true);

		command.apply(admin, "abc", "cells");

		assertTrue(support.regions.all().isEmpty());
		verify(admin).sendMessage("M:" + JailMessages.Key.BAD_ID);
	}

	@Test
	@DisplayName("a part other than cells, quarry or yard is refused")
	void unknownPartRefused() {
		select(true, true);

		command.apply(admin, "1", "moat");

		assertTrue(support.regions.all().isEmpty());
		verify(admin).sendMessage("M:" + JailMessages.Key.UNKNOWN_PART);
	}

	@Test
	@DisplayName("the console has no selection: refused with the not-a-player message")
	void consoleRefused() {
		CommandSender console = mock(CommandSender.class);

		command.apply(console, "1", "cells");

		assertTrue(support.regions.all().isEmpty());
		verify(console).sendMessage("M:" + JailMessages.Key.NOT_PLAYER);
	}

	@Test
	@DisplayName("running it again replaces that part, and the wand selection is only read, never changed")
	void replacesAndLeavesSelectionAlone() {
		select(true, true);
		command.apply(admin, "1", "yard");
		selections.get(adminId).set(support.at(100, 60, 100), true);
		selections.get(adminId).set(support.at(110, 70, 110), false);

		command.apply(admin, "1", "yard");

		assertEquals(1, support.regions.withTag("jail_yard").size());
		assertTrue(support.volumes.contains(1, Part.YARD, support.at(105, 65, 105)));
		assertNotNull(selections.peek(adminId));
		assertNotNull(selections.peek(adminId).getPos1(), "pos1 stays");
		assertNotNull(selections.peek(adminId).getPos2(), "pos2 stays");
		verify(admin, never()).sendMessage("M:" + JailMessages.Key.INCOMPLETE_SELECTION);
	}
}
