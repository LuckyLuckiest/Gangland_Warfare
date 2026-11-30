package org.luckyraven.gangland.copsncrooks.command.hunter;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.hunter.HunterDispatcher;
import org.luckyraven.gangland.copsncrooks.hunter.HunterMessages;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.command.argument.types.OptionalArgument;
import org.luckyraven.keystone.datastructure.Tree;
import org.luckyraven.keystone.testkit.BukkitStatics;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** 0.22.0 P-HUNT-8: {@code /glw hunter send <player>}, op only, a tier-1 posse now. */
@DisplayName("/glw hunter send")
class HunterSendCommandTest {

	private BukkitStatics     bukkit;
	private HunterDispatcher  dispatcher;
	private HunterMessages    messages;
	private HunterSendCommand command;

	@BeforeEach
	void setUp() {
		bukkit     = BukkitStatics.install();
		dispatcher = mock(HunterDispatcher.class);
		messages   = mock(HunterMessages.class);
		when(messages.format(any(HunterMessages.Key.class), anyMap())).thenAnswer(
				invocation -> invocation.getArgument(0, HunterMessages.Key.class).name());

		command = new HunterSendCommand(mock(JavaPlugin.class), new Tree<>(), mock(Argument.class), dispatcher, messages);
	}

	@AfterEach
	void tearDown() {
		bukkit.close();
	}

	private CommandSender sender(boolean permitted) {
		CommandSender sender = mock(CommandSender.class);
		when(sender.hasPermission("gangland.hunter.send")).thenReturn(permitted);
		return sender;
	}

	private Player onlinePlayer(String name) {
		Player player = mock(Player.class);
		when(player.getName()).thenReturn(name);
		when(player.isOnline()).thenReturn(true);
		bukkit.statics().when(() -> Bukkit.getPlayerExact(name)).thenReturn(player);
		return player;
	}

	@Test
	@DisplayName("the node permission is exactly gangland.hunter.send")
	void nodePermission() {
		Argument parent = mock(Argument.class);
		when(parent.getPermission()).thenReturn("gangland.command.hunter");

		HunterSendCommand built = new HunterSendCommand(mock(JavaPlugin.class), new Tree<>(), parent, dispatcher, messages);

		assertEquals("gangland.hunter.send", built.getPermission());
	}

	@Test
	@DisplayName("a sender without the permission (not op) is refused and nothing is dispatched")
	void permissionDenied() {
		CommandSender nobody = sender(false);
		onlinePlayer("Bob");

		command.send(nobody, "Bob");

		verify(nobody).sendMessage("SEND_NO_PERMISSION");
		verifyNoInteractions(dispatcher);
	}

	@Test
	@DisplayName("an online player is sent after: dispatchNow once, the sender is told Send_Sent (the console may use it)")
	void sendsPosse() {
		CommandSender console = sender(true);
		Player        bob     = onlinePlayer("Bob");
		when(dispatcher.dispatchNow(bob)).thenReturn(true);

		command.send(console, "Bob");

		verify(dispatcher).dispatchNow(bob);
		verify(console).sendMessage("SEND_SENT");
	}

	@Test
	@DisplayName("no Citizens or no hidden spot (dispatchNow false): the sender is told Send_Failed")
	void dispatchFailed() {
		CommandSender console = sender(true);
		Player        bob     = onlinePlayer("Bob");
		when(dispatcher.dispatchNow(bob)).thenReturn(false);

		command.send(console, "Bob");

		verify(console).sendMessage("SEND_FAILED");
		verify(console, never()).sendMessage("SEND_SENT");
	}

	@Test
	@DisplayName("an offline or unknown player is answered with Send_Player_Not_Found, nothing is dispatched")
	void unknownPlayer() {
		CommandSender console = sender(true);

		command.send(console, "Nobody");

		verify(console).sendMessage("SEND_PLAYER_NOT_FOUND");
		verify(dispatcher, never()).dispatchNow(any());
	}

	@Test
	@DisplayName("no player argument: the usage line, nothing is dispatched")
	void missingArgumentShowsUsage() {
		CommandSender console = sender(true);

		command.send(console, null);

		verify(console).sendMessage("SEND_USAGE");
		verify(dispatcher, never()).dispatchNow(any());
	}

	@Test
	@DisplayName("the <player> operand is one chained OptionalArgument that tab-completes the online player names")
	void playerOperandCompletesOnlineNames() {
		Player bob = onlinePlayer("Bob");
		Player eve = onlinePlayer("Eve");
		bukkit.statics().when(Bukkit::getOnlinePlayers).thenReturn(List.of(bob, eve));

		var children = command.getNode().getChildren();

		assertEquals(1, children.size(), "exactly one <player> operand under send");
		assertInstanceOf(OptionalArgument.class, children.get(0).getData());
		OptionalArgument operand = (OptionalArgument) children.get(0).getData();
		assertTrue(operand.hasCustomStrings(), "no live suggestion source: tab completion offers nothing");
		assertEquals(List.of("Bob", "Eve"), operand.getArgumentString(mock(CommandSender.class)));
	}
}
