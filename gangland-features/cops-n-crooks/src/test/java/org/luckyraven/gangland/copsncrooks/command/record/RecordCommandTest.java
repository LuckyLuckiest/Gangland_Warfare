package org.luckyraven.gangland.copsncrooks.command.record;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.command.Command;
import org.luckyraven.gangland.command.data.InformationManager;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentEconomyContract;
import org.luckyraven.gangland.data.region.PlaceNames;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.command.argument.types.OptionalArgument;
import org.luckyraven.gangland.copsncrooks.record.RecordFixture;
import org.luckyraven.gangland.copsncrooks.record.RecordMessages;
import org.luckyraven.gangland.copsncrooks.station.StationRegistry;
import org.luckyraven.gangland.copsncrooks.support.FakeRepository;
import org.luckyraven.keystone.bean.command.CommandHandler;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.luckyraven.gangland.copsncrooks.record.RecordFixture.ALEX;
import static org.luckyraven.gangland.copsncrooks.record.RecordFixture.STEVE;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@code /glw record [player]} (0.22.0, P-REC-5): the rap sheet of yourself, of another player with
 * {@code gangland.command.record.others}, offline players who have played, and the disabled and empty cases. Tested
 * through {@code RecordCommand.Sheet#show}, the work behind the command tree.
 */
@DisplayName("/glw record [player]")
class RecordCommandTest {

	private final RecordFixture fx = new RecordFixture();

	private BukkitStatics   bukkit;
	private RecordMessages  messages;
	private World           world;
	private StationRegistry stations;
	private Player          steve;
	private Player          alex;

	@BeforeEach
	void setUp() {
		bukkit = BukkitStatics.install();
		Command.setInformationManager(mock(InformationManager.class));
		world  = RecordFixture.world("world");

		messages = mock(RecordMessages.class);
		when(messages.format(any(RecordMessages.Key.class), anyMap())).thenAnswer(
				invocation -> invocation.getArgument(0, RecordMessages.Key.class).name() +
				              new TreeMap<>(invocation.<Map<String, String>>getArgument(1)));

		stations = new StationRegistry(new FakeRepository<>());
		stations.create("Northside Station", new Location(world, 100, 64, 100));

		steve = player(STEVE, "Steve");
		alex  = player(ALEX, "Alex");

		fx.record.write(STEVE, "Kill_Cop", 150, "Market");
		fx.record.write(STEVE, "Kill_Cop", 150, "Market");
	}

	@AfterEach
	void tearDown() {
		Command.setInformationManager(null);
		bukkit.close();
	}

	private Player player(UUID id, String name) {
		Player player = mock(Player.class);
		when(player.getUniqueId()).thenReturn(id);
		when(player.getName()).thenReturn(name);
		when(player.getLocation()).thenReturn(new Location(world, 101, 64, 101));
		bukkit.statics().when(() -> Bukkit.getPlayerExact(name)).thenReturn(player);
		return player;
	}

	private RecordCommand.Sheet sheet() {
		return new RecordCommand.Sheet(fx.record, () -> fx.settings, messages, stations);
	}

	private static List<String> sent(CommandSender who) {
		ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
		verify(who, atLeast(0)).sendMessage(captor.capture());
		return captor.getAllValues();
	}

	@Test
	@DisplayName("your own sheet: header, the Market row, and 'Pay off at' the nearest station, last")
	void ownSheet() {
		sheet().show(steve, null);

		List<String> lines = sent(steve);
		assertEquals("SHEET_HEADER{player=Steve}", lines.get(0));
		assertEquals("SHEET_ROW{bounty=3,000, crimes=Kill_Cop x2, district=Market, heat=300}", lines.get(1));
		assertEquals("SHEET_PAY_AT{station=Northside Station}", lines.get(lines.size() - 1));
	}

	@Test
	@DisplayName("naming yourself needs no permission, whatever the case")
	void ownNameNeedsNoPermission() {
		sheet().show(steve, "sTeVe");

		assertEquals("SHEET_HEADER{player=Steve}", sent(steve).get(0));
	}

	@Test
	@DisplayName("another player's sheet without gangland.command.record.others: refused, nothing shown")
	void othersDenied() {
		when(alex.hasPermission(RecordCommand.OTHERS_PERMISSION)).thenReturn(false);

		sheet().show(alex, "Steve");

		assertEquals(List.of("NO_PERMISSION_OTHERS{}"), sent(alex));
	}

	@Test
	@DisplayName("with gangland.command.record.others another online player's sheet is shown, by their name")
	void othersAllowed() {
		when(alex.hasPermission("gangland.command.record.others")).thenReturn(true);

		sheet().show(alex, "Steve");

		List<String> lines = sent(alex);
		assertEquals("SHEET_HEADER{player=Steve}", lines.get(0));
		assertEquals("SHEET_ROW{bounty=3,000, crimes=Kill_Cop x2, district=Market, heat=300}", lines.get(1));
	}

	@Test
	@DisplayName("an offline player who has played is shown from their stored record")
	void offlinePlayedBefore() {
		UUID          zedId = UUID.fromString("00000000-0000-0000-0000-0000000000c3");
		OfflinePlayer zed   = mock(OfflinePlayer.class);
		when(zed.getUniqueId()).thenReturn(zedId);
		when(zed.getName()).thenReturn("Zed");
		when(zed.hasPlayedBefore()).thenReturn(true);
		bukkit.statics().when(() -> Bukkit.getPlayerExact("Zed")).thenReturn(null);
		bukkit.statics().when(() -> Bukkit.getOfflinePlayer("Zed")).thenReturn(zed);
		fx.record.write(zedId, "Car_Theft", 60, "Docks");
		when(alex.hasPermission(RecordCommand.OTHERS_PERMISSION)).thenReturn(true);

		sheet().show(alex, "Zed");

		List<String> lines = sent(alex);
		assertEquals("SHEET_HEADER{player=Zed}", lines.get(0));
		assertEquals("SHEET_ROW{bounty=600, crimes=Car_Theft, district=Docks, heat=60}", lines.get(1));
	}

	@Test
	@DisplayName("a name that never played is Player_Not_Found, not an empty sheet")
	void neverPlayed() {
		OfflinePlayer ghost = mock(OfflinePlayer.class);
		when(ghost.getUniqueId()).thenReturn(UUID.randomUUID());
		when(ghost.hasPlayedBefore()).thenReturn(false);
		bukkit.statics().when(() -> Bukkit.getPlayerExact("Ghost")).thenReturn(null);
		bukkit.statics().when(() -> Bukkit.getOfflinePlayer("Ghost")).thenReturn(ghost);
		when(alex.hasPermission(RecordCommand.OTHERS_PERMISSION)).thenReturn(true);

		sheet().show(alex, "Ghost");

		assertEquals(List.of("PLAYER_NOT_FOUND{player=Ghost}"), sent(alex));
	}

	@Test
	@DisplayName("the console must name a player")
	void consoleNeedsPlayer() {
		CommandSender console = mock(CommandSender.class);

		sheet().show(console, null);

		assertEquals(List.of("NEEDS_PLAYER{}"), sent(console));
	}

	@Test
	@DisplayName("the console with permission sees a named sheet, without a 'Pay off at' line (no position)")
	void consoleSeesNamedSheet() {
		CommandSender console = mock(CommandSender.class);
		when(console.hasPermission(RecordCommand.OTHERS_PERMISSION)).thenReturn(true);

		sheet().show(console, "Steve");

		List<String> lines = sent(console);
		assertEquals("SHEET_HEADER{player=Steve}", lines.get(0));
		assertTrue(lines.stream().noneMatch(l -> l.startsWith("SHEET_PAY_AT")), lines.toString());
	}

	@Test
	@DisplayName("a player with no crimes sees the empty-sheet line only")
	void emptySheet() {
		sheet().show(alex, null);

		assertEquals(List.of("SHEET_EMPTY{player=Alex}"), sent(alex));
	}

	@Test
	@DisplayName("Record.Enabled false: the sheet is empty even with crimes on file")
	void disabledShowsNothing() {
		fx.settings = RecordFixture.with(false, 10.0, 1000, 10000, 0.25, 1.0);

		sheet().show(steve, null);

		assertEquals(List.of("SHEET_EMPTY{player=Steve}"), sent(steve));
	}

	@Test
	@DisplayName("the command is a @CommandHandler for /glw record and names the others permission")
	void isACommandHandler() {
		assertNotNull(RecordCommand.class.getAnnotation(CommandHandler.class), "@CommandHandler");
		assertEquals("gangland.command.record.others", RecordCommand.OTHERS_PERMISSION);
	}

	// ---- the command tree (the sheet logic above is reached through it) ----

	private final DetainmentEconomyContract economy = mock(DetainmentEconomyContract.class);

	@Test
	@DisplayName("/glw record pay <district> through the tree: the district node pays Market at the station")
	void payDistrictNodeCharges() {
		when(economy.tryCharge(any(Player.class), anyDouble())).thenReturn(DetainmentEconomyContract.ChargeResult.SUCCESS);
		Argument pay      = children(registered().getArgument()).stream()
				.filter(child -> !(child instanceof OptionalArgument)).findFirst().orElseThrow();
		Argument district = children(pay).get(0);

		district.getAction().accept(district, steve, new String[]{"record", "pay", "Market"});

		verify(economy).tryCharge(steve, 3000.0);
		assertEquals(0L, fx.record.districtBounty(STEVE, "Market"));
	}

	private RecordCommand registered() {
		RecordCommand command = new RecordCommand(mock(JavaPlugin.class), fx.record, () -> fx.settings, messages, stations,
		                                          new PlaceNames(), economy);
		command.initializeArguments();
		return command;
	}

	private static List<Argument> children(Argument parent) {
		List<Argument> result = new ArrayList<>();
		for (var child : parent.getNode().getChildren()) {
			result.add(child.getData());
		}
		return result;
	}

	private static Argument playerNode(RecordCommand command) {
		return children(command.getArgument()).stream().filter(OptionalArgument.class::isInstance).findFirst().orElseThrow();
	}

	@Test
	@DisplayName("tree: /glw record has the pay sub-command and one optional player argument, nodes gangland.command.record[.pay]")
	void treeHasPayAndOptionalPlayer() {
		RecordCommand command = registered();

		assertEquals("gangland.command.record", command.getPermission());
		List<Argument> children = children(command.getArgument());
		assertEquals(2, children.size(), children.toString());
		Argument pay = children.stream().filter(child -> !(child instanceof OptionalArgument)).findFirst().orElseThrow();
		assertEquals("pay", pay.getArguments()[0]);
		assertEquals("gangland.command.record.pay", pay.getPermission());
		assertEquals(1, children.stream().filter(OptionalArgument.class::isInstance).count());
		List<Argument> payChildren = children(pay);
		assertEquals(1, payChildren.size(), "pay takes one optional district");
		assertTrue(payChildren.get(0) instanceof OptionalArgument, payChildren.toString());
	}

	@Test
	@DisplayName("/glw record alone (the command's own action) shows the sender's sheet; the console is told to name a player")
	void onExecuteShowsOwnSheet() {
		RecordCommand command = registered();
		CommandSender console = mock(CommandSender.class);

		command.onExecute(command.getArgument(), steve, new String[]{"record"});
		command.onExecute(command.getArgument(), console, new String[]{"record"});

		assertEquals("SHEET_HEADER{player=Steve}", sent(steve).get(0));
		assertEquals(List.of("NEEDS_PLAYER{}"), sent(console));
	}

	@Test
	@DisplayName("/glw record <player>: the optional argument's action reads the name from args[1]")
	void optionalPlayerArgumentRoutesTheName() {
		RecordCommand command = registered();
		Argument      node    = playerNode(command);
		when(alex.hasPermission(RecordCommand.OTHERS_PERMISSION)).thenReturn(true);

		node.getAction().accept(node, alex, new String[]{"record", "Steve"});

		List<String> lines = sent(alex);
		assertEquals("SHEET_HEADER{player=Steve}", lines.get(0));
		assertEquals("SHEET_ROW{bounty=3,000, crimes=Kill_Cop x2, district=Market, heat=300}", lines.get(1));
	}

	@Test
	@DisplayName("/glw record <player> without the others permission is refused through the tree too")
	void optionalPlayerArgumentRefusesWithoutPermission() {
		RecordCommand command = registered();
		Argument      node    = playerNode(command);
		when(alex.hasPermission(RecordCommand.OTHERS_PERMISSION)).thenReturn(false);

		node.getAction().accept(node, alex, new String[]{"record", "Steve"});

		assertEquals(List.of("NO_PERMISSION_OTHERS{}"), sent(alex));
	}

	@Test
	@DisplayName("tab completion of <player>: every online name with the others permission, only your own without it")
	void playerNameCompletion() {
		bukkit.statics().when(Bukkit::getOnlinePlayers).thenAnswer(invocation -> List.of(steve, alex));
		Argument node = playerNode(registered());
		when(alex.hasPermission(RecordCommand.OTHERS_PERMISSION)).thenReturn(true);
		when(steve.hasPermission(RecordCommand.OTHERS_PERMISSION)).thenReturn(false);

		List<String> asStaff  = node.getArgumentString(alex);
		List<String> asPlayer = node.getArgumentString(steve);

		assertTrue(asStaff.containsAll(List.of("Steve", "Alex")), asStaff.toString());
		assertTrue(asPlayer.contains("Steve") && !asPlayer.contains("Alex"), asPlayer.toString());
	}
}
