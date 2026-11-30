package org.luckyraven.gangland.copsncrooks.command.jail;

import net.md_5.bungee.api.chat.BaseComponent;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.command.CommandMessages;
import org.luckyraven.gangland.copsncrooks.jail.JailMessages;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.jail.JailTestSupport;
import org.luckyraven.gangland.copsncrooks.jail.volume.JailVolumes.Part;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.datastructure.Tree;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.mockito.ArgumentCaptor;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** P-JAIL-1: {@code /glw jail info <id>} lists the volumes the jail has. */
@DisplayName("/glw jail info <id> - volumes")
class JailInfoVolumesTest {

	private BukkitStatics     bukkit;
	private JailTestSupport   support;
	private JailRegistry      jails;
	private CommandMessages  messages;
	private JailMessages      jailMessages;
	private JailInfoCommand   command;
	private CommandSender     sender;

	@BeforeEach
	void setUp() {
		bukkit = BukkitStatics.install();

		support = new JailTestSupport();
		jails   = new JailRegistry();
		jails.setJailLocation(1, support.at(0, 64, 0), 4);

		messages = mock(CommandMessages.class);
		when(messages.format(any(CommandMessages.Key.class), anyMap())).thenReturn("line");
		jailMessages = mock(JailMessages.class);
		when(jailMessages.format(any(JailMessages.Key.class), anyMap()))
				.thenAnswer(invocation -> "J:" + invocation.getArgument(0));

		command = new JailInfoCommand(mock(JavaPlugin.class), new Tree<>(), mock(Argument.class), jails, messages,
		                              support.volumes, jailMessages);

		sender = mock(CommandSender.class);
		when(sender.spigot()).thenReturn(mock(CommandSender.Spigot.class));
	}

	@AfterEach
	void tearDown() {
		bukkit.close();
	}

	@SuppressWarnings("unchecked")
	private Map<String, String> infoVolumesValues() {
		ArgumentCaptor<Map<String, String>> values = ArgumentCaptor.forClass(Map.class);
		verify(jailMessages).format(any(JailMessages.Key.class), values.capture());
		return values.getValue();
	}

	@Test
	@DisplayName("a jail with a cell block and a yard lists them as 'cells, yard'")
	void listsTheVolumes() {
		support.volumes.save(1, Part.YARD, support.at(0, 60, 0), support.at(4, 64, 4));
		support.volumes.save(1, Part.CELLS, support.at(10, 60, 0), support.at(14, 64, 4));

		command.showInfo(sender, "1");

		verify(sender).sendMessage("J:" + JailMessages.Key.INFO_VOLUMES);
		assertEquals("cells, yard", infoVolumesValues().get("volumes"));
	}

	@Test
	@DisplayName("a jail without volumes says so (P-JAIL-6: it keeps working as in 0.21.8)")
	void noVolumesIsAMessageNotAnError() {
		command.showInfo(sender, "1");

		verify(sender).sendMessage("J:" + JailMessages.Key.INFO_NO_VOLUMES);
		verify(sender, never()).sendMessage("J:" + JailMessages.Key.INFO_VOLUMES);
	}

	@Test
	@DisplayName("the header and location lines are still sent (the 0.21.8 output is kept)")
	void headerAndLocationLinesStay() {
		command.showInfo(sender, "1");

		verify(sender.spigot()).sendMessage(any(BaseComponent[].class));
		verify(sender).sendMessage("line");
	}

	@Test
	@DisplayName("the constructor without volumes still works and prints no volume line")
	void oldConstructorHasNoVolumeLine() {
		JailInfoCommand legacy = new JailInfoCommand(mock(JavaPlugin.class), new Tree<>(), mock(Argument.class), jails,
		                                             messages);

		legacy.showInfo(sender, "1");

		verify(jailMessages, never()).format(any(JailMessages.Key.class), anyMap());
	}
}
