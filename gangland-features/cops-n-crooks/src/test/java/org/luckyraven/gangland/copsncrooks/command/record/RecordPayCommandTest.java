package org.luckyraven.gangland.copsncrooks.command.record;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentEconomyContract;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentEconomyContract.ChargeResult;
import org.luckyraven.gangland.copsncrooks.record.RecordFixture;
import org.luckyraven.gangland.copsncrooks.record.RecordLogCapture;
import org.luckyraven.gangland.copsncrooks.record.RecordMessages;
import org.luckyraven.gangland.copsncrooks.record.RecordStatus;
import org.luckyraven.gangland.copsncrooks.station.StationRegistry;
import org.luckyraven.gangland.copsncrooks.support.FakeRepository;
import org.luckyraven.gangland.data.region.PlaceNames;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.datastructure.Tree;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.luckyraven.gangland.copsncrooks.record.RecordFixture.DAY;
import static org.luckyraven.gangland.copsncrooks.record.RecordFixture.STEVE;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/**
 * {@code /glw record pay [district]} (0.22.0, P-REC-6, D-22-27): station radius, district choice, charge, PAID, and the
 * refusals that change nothing. The money goes nowhere: only {@code tryCharge} is ever called on the economy.
 */
@DisplayName("/glw record pay")
class RecordPayCommandTest {

	private final RecordFixture fx = new RecordFixture();

	private BukkitStatics                 bukkit;
	private World                         world;
	private DetainmentEconomyContract     economy;
	private RecordMessages                messages;
	private StationRegistry               stations;
	private Player                        player;
	private Location                      at;

	@BeforeEach
	void setUp() {
		bukkit  = BukkitStatics.install(); // SubArgument registers a Bukkit permission on construction
		world   = RecordFixture.world("world");
		economy = mock(DetainmentEconomyContract.class);
		when(economy.tryCharge(any(Player.class), anyDouble())).thenReturn(ChargeResult.SUCCESS);

		messages = mock(RecordMessages.class);
		when(messages.format(any(RecordMessages.Key.class), anyMap())).thenAnswer(
				invocation -> invocation.getArgument(0, RecordMessages.Key.class).name() +
				              new TreeMap<>(invocation.<Map<String, String>>getArgument(1)));

		stations = new StationRegistry(new FakeRepository<>());
		stations.create("Northside Station", new Location(world, 100, 64, 100));

		player = mock(Player.class);
		when(player.getUniqueId()).thenReturn(STEVE);
		when(player.getName()).thenReturn("Steve");
		standAt(104, 64, 100); // 4 blocks from the station

		fx.record.write(STEVE, "Kill_Cop", 150, "Market");
		fx.record.write(STEVE, "Kill_Cop", 150, "Market");
		fx.record.write(STEVE, "Store_Robbery", 200, "Market");
	}

	@AfterEach
	void tearDown() {
		bukkit.close();
	}

	private void standAt(double x, double y, double z) {
		at = new Location(world, x, y, z);
		when(player.getLocation()).thenReturn(at);
	}

	private RecordPayCommand command(PlaceNames places) {
		return new RecordPayCommand(mock(JavaPlugin.class), new Tree<>(), mock(Argument.class), fx.record,
		                            () -> fx.settings, messages, stations, places, economy);
	}

	private RecordPayCommand command() {
		return command(new PlaceNames());
	}

	private List<String> sent() {
		ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
		verify(player, org.mockito.Mockito.atLeast(0)).sendMessage(captor.capture());
		return captor.getAllValues();
	}

	private long openMarket() {
		return fx.record.districtBounty(STEVE, "Market");
	}

	@Test
	@DisplayName("pay Market at the station: charged 5,000, every Market crime PAID, the player is told")
	void pay_marksPaid_noDeposit() {
		command().pay(player, "Market");

		verify(economy).tryCharge(player, 5000.0);
		verifyNoMoreInteractions(economy);
		assertEquals(0L, openMarket());
		assertEquals(3, fx.record.sheet(STEVE).stream().filter(e -> e.status() == RecordStatus.PAID).count());
		assertEquals(List.of("PAY_DONE{amount=5,000, district=Market}"), sent());
	}

	@Test
	@DisplayName("a pay-off is logged at debug as 'RECORD paid ... district=<name> amount=<n>' (sandbox rows grep it)")
	void payIsLogged() {
		try (RecordLogCapture capture = new RecordLogCapture(RecordPayCommand.class)) {
			command().pay(player, "Market");

			List<String> lines = capture.lines("RECORD paid");
			assertEquals(1, lines.size(), lines.toString());
			assertTrue(lines.get(0).contains("district=Market") && lines.get(0).contains("amount=5000"), lines.get(0));
		}
	}

	@Test
	@DisplayName("the money goes nowhere: after a successful charge the economy saw only tryCharge")
	void moneyGoesToTheCity() {
		command().pay(player, "Market");

		verify(economy).tryCharge(any(Player.class), anyDouble());
		verifyNoMoreInteractions(economy);
	}

	@Test
	@DisplayName("pay: only the named district is paid; another district keeps its bounty")
	void paysOnlyThatDistrict() {
		fx.record.write(STEVE, "Car_Theft", 60, "Docks");

		command().pay(player, "Market");

		assertEquals(600L, fx.record.districtBounty(STEVE, "Docks"));
	}

	@Test
	@DisplayName("a district typed in another case is the same district")
	void districtArgumentIgnoresCase() {
		command().pay(player, "mArKeT");

		verify(economy).tryCharge(player, 5000.0);
	}

	@Test
	@DisplayName("no station within Station_Radius (20 blocks away): refused, nothing charged, crimes stay OPEN")
	void notNearStation_refused() {
		standAt(120, 64, 100);

		command().pay(player, "Market");

		verifyNoInteractions(economy);
		assertEquals(5000L, openMarket());
		assertEquals(1, sent().size());
		assertTrue(sent().get(0).startsWith("PAY_NOT_AT_STATION"), sent().toString());
	}

	@Test
	@DisplayName("the radius is horizontal and inclusive: exactly 8 blocks (and 100 blocks up) pays, 8.5 does not")
	void radiusBoundary() {
		standAt(108, 164, 100);
		command().pay(player, "Market");
		verify(economy).tryCharge(player, 5000.0);

		fx.record.write(STEVE, "Kill_Cop", 150, "Market");
		standAt(108.5, 64, 100);
		command().pay(player, "Market");
		verify(economy).tryCharge(any(Player.class), anyDouble()); // still only the first charge
	}

	@Test
	@DisplayName("Station_Radius is read from the settings: 20 pays at 20 blocks, 2 refuses at 4")
	void stationRadiusComesFromSettings() {
		fx.settings = RecordFixture.withRadius(20.0);
		standAt(120, 64, 100); // 20 blocks from the station

		command().pay(player, "Market");

		verify(economy).tryCharge(player, 5000.0);

		fx.record.write(STEVE, "Kill_Cop", 150, "Docks");
		fx.settings = RecordFixture.withRadius(2.0);
		standAt(104, 64, 100); // 4 blocks from the station

		command().pay(player, "Docks");

		verify(economy).tryCharge(any(Player.class), anyDouble()); // still only the first charge
		assertEquals(1500L, fx.record.districtBounty(STEVE, "Docks"));
		assertTrue(sent().get(sent().size() - 1).startsWith("PAY_NOT_AT_STATION"), sent().toString());
	}

	@Test
	@DisplayName("a station in another world is not near: refused")
	void stationInAnotherWorld() {
		World nether = RecordFixture.world("nether");
		when(player.getLocation()).thenReturn(new Location(nether, 100, 64, 100));

		command().pay(player, "Market");

		verifyNoInteractions(economy);
		assertEquals(5000L, openMarket());
	}

	@Test
	@DisplayName("no station exists at all: refused with Not_At_Station")
	void noStations() {
		stations.remove(1);

		command().pay(player, "Market");

		verifyNoInteractions(economy);
		assertTrue(sent().get(0).startsWith("PAY_NOT_AT_STATION"), sent().toString());
	}

	@Test
	@DisplayName("a player location without a world is refused and does not throw")
	void nullWorld() {
		when(player.getLocation()).thenReturn(new Location(null, 100, 64, 100));

		command().pay(player, "Market");

		verifyNoInteractions(economy);
		assertTrue(sent().get(0).startsWith("PAY_NOT_AT_STATION"), sent().toString());
	}

	@Test
	@DisplayName("insufficient funds: told so, nothing changes, crimes stay OPEN")
	void insufficientFunds_nothingChanges() {
		when(economy.tryCharge(any(Player.class), anyDouble())).thenReturn(ChargeResult.INSUFFICIENT_FUNDS);

		command().pay(player, "Market");

		assertEquals(5000L, openMarket());
		assertEquals(0, fx.record.sheet(STEVE).stream().filter(e -> e.status() == RecordStatus.PAID).count());
		assertEquals(1, sent().size());
		assertTrue(sent().get(0).startsWith("PAY_INSUFFICIENT"), sent().toString());
		assertTrue(sent().get(0).contains("amount=5,000"), sent().toString());
	}

	@Test
	@DisplayName("economy error (no economy): the economy error is answered and the crimes stay OPEN")
	void economyError_nothingChanges() {
		when(economy.tryCharge(any(Player.class), anyDouble())).thenReturn(ChargeResult.ECONOMY_ERROR);

		command().pay(player, "Market");

		assertEquals(5000L, openMarket());
		assertEquals(List.of("PAY_ECONOMY_ERROR{}"), sent());
	}

	@Test
	@DisplayName("price = bounty x Payoff.Multiplier, rounded half up: 3,015 x 0.5 is 1,508")
	void multiplierHalfRounds() {
		fx.settings = RecordFixture.with(true, 5.0, 1000, 10000, 0.25, 0.5);
		fx.record.write(STEVE, "Kill_Cop", 603, "Docks");

		command().pay(player, "Docks");

		verify(economy).tryCharge(player, 1508.0);
		assertEquals(0L, fx.record.districtBounty(STEVE, "Docks"));
	}

	@Test
	@DisplayName("a cooled bounty is charged at its cooled value: a day later 5,000 is 3,750")
	void chargesTheCooledBounty() {
		fx.clock.addAndGet(DAY);
		long expected = fx.record.districtBounty(STEVE, "Market");

		command().pay(player, "Market");

		assertEquals(3750L, expected, "1500 -> 1125 twice, 2000 -> 1500");
		verify(economy).tryCharge(player, (double) expected);
	}

	@Test
	@DisplayName("Payoff.Multiplier 0: the pay-off is free, no charge, crimes PAID")
	void multiplierZeroIsFree() {
		fx.settings = RecordFixture.with(true, 10.0, 1000, 10000, 0.25, 0.0);

		command().pay(player, "Market");

		verify(economy, never()).tryCharge(any(Player.class), anyDouble());
		assertEquals(0L, openMarket());
		assertEquals(3, fx.record.sheet(STEVE).stream().filter(e -> e.status() == RecordStatus.PAID).count());
	}

	@Test
	@DisplayName("no district argument: the district you stand in when it has an open bounty")
	void noArg_usesStandingDistrict() {
		fx.record.write(STEVE, "Kill_Cop", 900, "Docks"); // the larger one, 9,000

		command(RecordFixture.placesWith(RecordFixture.district("Market", 500))).pay(player, null);

		verify(economy).tryCharge(player, 5000.0);
		assertEquals(9000L, fx.record.districtBounty(STEVE, "Docks"));
	}

	@Test
	@DisplayName("no district argument and the standing district is clean: the largest bounty is paid")
	void noArg_cleanDistrict_usesLargest() {
		fx.record.write(STEVE, "Kill_Cop", 900, "Docks");

		command(RecordFixture.placesWith(RecordFixture.district("Northside", 500))).pay(player, null);

		verify(economy).tryCharge(player, 9000.0);
		assertEquals(5000L, openMarket());
	}

	@Test
	@DisplayName("no district argument and no districts at all: the largest bounty is paid")
	void noArg_noPlaces_usesLargest() {
		fx.record.write(STEVE, "Kill_Cop", 900, "Docks");

		command().pay(player, null);

		verify(economy).tryCharge(player, 9000.0);
	}

	@Test
	@DisplayName("nothing open (never offended, or already paid): Pay.Nothing, no charge")
	void nothingOwed() {
		fx.record.pay(STEVE, "Market");

		command().pay(player, null);
		command().pay(player, "Market");

		verifyNoInteractions(economy);
		assertEquals(List.of("PAY_NOTHING{}", "PAY_NOTHING{}"), sent());
	}

	@Test
	@DisplayName("a district the player has nothing open in is answered with Pay.Nothing, not charged")
	void unknownDistrictArgument() {
		command().pay(player, "Atlantis");

		verifyNoInteractions(economy);
		assertEquals(List.of("PAY_NOTHING{}"), sent());
		assertEquals(5000L, openMarket());
	}

	@Test
	@DisplayName("Record.Enabled false: pay shows nothing owed and charges nothing")
	void disabled() {
		fx.settings = RecordFixture.with(false, 10.0, 1000, 10000, 0.25, 1.0);

		command().pay(player, "Market");

		verifyNoInteractions(economy);
		assertEquals(List.of("PAY_NOTHING{}"), sent());
	}

	@Test
	@DisplayName("the command action reads the district from args[2] of {record, pay, <district>}")
	void action_readsTheDistrictFromArgs() {
		command().action().accept(mock(Argument.class), player, new String[]{"record", "pay", "Market"});

		verify(economy).tryCharge(player, 5000.0);
		assertEquals(0L, openMarket());
		assertEquals(List.of("PAY_DONE{amount=5,000, district=Market}"), sent());
	}

	@Test
	@DisplayName("the command action with no district ({record, pay}) pays the largest bounty")
	void action_noDistrictPaysTheLargest() {
		fx.record.write(STEVE, "Kill_Cop", 900, "Docks");

		command().action().accept(mock(Argument.class), player, new String[]{"record", "pay"});

		verify(economy).tryCharge(player, 9000.0);
	}

	@Test
	@DisplayName("the command action from the console is told to be a player and charges nothing")
	void action_consoleNeedsAPlayer() {
		CommandSender console = mock(CommandSender.class);

		command().action().accept(mock(Argument.class), console, new String[]{"record", "pay", "Market"});

		verifyNoInteractions(economy);
		assertEquals(5000L, openMarket());
		verify(console).sendMessage("NEEDS_PLAYER{}");
	}

	@Test
	@DisplayName("tab completion offers the player's districts with an open bounty, biggest first; nothing for the console")
	void completesOpenDistricts() {
		fx.record.write(STEVE, "Kill_Cop", 900, "Docks");
		fx.record.write(STEVE, "Car_Theft", 60, "Northside");
		fx.record.pay(STEVE, "Northside");

		assertEquals(List.of("Docks", "Market"), command().openDistricts(player));
		assertTrue(command().openDistricts(mock(CommandSender.class)).isEmpty());
	}
}
