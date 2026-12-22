package org.luckyraven.gangland.copsncrooks.detainment;

import com.cryptomorin.xseries.XPotion;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Horse;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.message.DetainmentMessageContract;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.jail.JailService;
import org.luckyraven.gangland.copsncrooks.support.FakeRepository;
import org.luckyraven.gangland.vehicle.CarFacts;
import org.luckyraven.gangland.vehicle.NpcCars;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.luckyraven.keystone.util.ActionBarManager;
import org.luckyraven.keystone.util.ChatUtil;
import org.mockito.InOrder;
import org.mockito.MockedStatic;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 0.24.0 F3: whoever is cuffed or jailed is out of his car, or off his horse, first. */
@DisplayName("DetainmentService - a seated player is taken out before the cuffs and before the cell")
class DetainmentServiceTakeOutTest {

	private static final UUID   PLAYER_ID = UUID.fromString("00000000-0000-0000-0000-0000000000f3");
	private static final String LINE      = "You are pulled out of your car.";

	private BukkitStatics                  bukkit;
	private MockedStatic<ActionBarManager> actionBar;
	private MockedStatic<ChatUtil>         chat;
	private MockedStatic<XPotion>          xpotion;

	private DetainmentService service;
	private NpcCars           cars;
	private Player            player;
	private Entity            seat;
	private Minecart          car;
	private Location          cell;
	/** The state and the leave to exit he had while he was put out. */
	private final List<String> during = new ArrayList<>();

	@BeforeEach
	void setUp() {
		bukkit    = BukkitStatics.install();
		actionBar = mockStatic(ActionBarManager.class);
		chat      = mockStatic(ChatUtil.class);
		xpotion   = mockStatic(XPotion.class);
		xpotion.when(() -> XPotion.of(anyString())).thenReturn(Optional.empty());

		JailRegistry jails = new JailRegistry();
		cell = new Location(null, 500, 70, 500);
		jails.setJailLocation(1, cell, 5);
		DetainmentRegistry registry = new DetainmentRegistry(new FakeRepository<>(), jails);
		JailService jailService = mock(JailService.class);
		doAnswer(invocation -> {
			jails.detainPlayer(1, PLAYER_ID);
			return null;
		}).when(jailService).detainPlayer(1, PLAYER_ID);
		service = new DetainmentService(mock(JavaPlugin.class), registry, jailService, jails,
		                                mock(DetainmentMessageContract.class), "gangland");

		player = mock(Player.class);
		when(player.getUniqueId()).thenReturn(PLAYER_ID);
		when(player.getName()).thenReturn("Suspect");
		when(player.isOnline()).thenReturn(true);
		when(player.getLocation()).thenReturn(new Location(null, 1, 64, 1));
		when(player.getVehicle()).thenAnswer(invocation -> seat);
		when(player.leaveVehicle()).thenAnswer(invocation -> {
			during.add(service.getState(player) + " leaving=" + service.isLeavingVehicle(player));
			seat = null;
			return true;
		});

		car  = mock(Minecart.class);
		cars = mock(NpcCars.class);
		when(cars.factsOf(car)).thenReturn(Optional.of(new CarFacts("sports_car", "Sports Car", "red")));
		when(cars.putOut(player)).thenAnswer(invocation -> {
			during.add(service.getState(player) + " leaving=" + service.isLeavingVehicle(player));
			seat = null;
			return true;
		});
		service.setCars(() -> Optional.of(cars), () -> LINE);
	}

	@AfterEach
	void tearDown() {
		xpotion.close();
		chat.close();
		actionBar.close();
		bukkit.close();
	}

	@Test
	@DisplayName("a driver is put out by the gadget module, told once, and may leave only while it lasts")
	void driver() {
		seat = car;

		assertTrue(service.takeOutOfVehicle(player, "cuffing"));

		assertEquals(List.of("NORMAL leaving=true"), during);
		assertFalse(service.isLeavingVehicle(player));
		verify(player).sendMessage(LINE);
		verify(player, never()).leaveVehicle();
	}

	@Test
	@DisplayName("a rider just leaves, without the line about a car; so does everyone without the gadget module")
	void riderAndNoGadgetModule() {
		Horse horse = mock(Horse.class);
		when(horse.getType()).thenReturn(EntityType.HORSE);
		when(cars.factsOf(horse)).thenReturn(Optional.empty());
		seat = horse;
		assertTrue(service.takeOutOfVehicle(player, "cuffing"));
		verify(cars, never()).putOut(player);

		service.setCars(Optional::empty, () -> LINE);
		when(car.getType()).thenReturn(EntityType.MINECART);
		seat = car;
		assertTrue(service.takeOutOfVehicle(player, "cuffing"));

		assertEquals(List.of("NORMAL leaving=true", "NORMAL leaving=true"), during);
		verify(player, never()).sendMessage(anyString());
	}

	@Test
	@DisplayName("on foot nothing happens; a refused exit answers false and says nothing; a blank line is not sent")
	void nothingToSay() {
		assertFalse(service.takeOutOfVehicle(player, "cuffing"));
		verify(cars, never()).putOut(player);

		seat = car;
		doReturn(false).when(cars).putOut(player);
		doReturn(false).when(player).leaveVehicle();
		assertFalse(service.takeOutOfVehicle(player, "cuffing"));
		verify(player, never()).sendMessage(anyString());

		doAnswer(invocation -> {
			seat = null;
			return true;
		}).when(cars).putOut(player);
		service.setCars(() -> Optional.of(cars), () -> "");
		assertTrue(service.takeOutOfVehicle(player, "cuffing"));
		verify(player, never()).sendMessage(anyString());
	}

	@Test
	@DisplayName("handcuff(): out of the car while he is still free, then cuffed")
	void handcuffTakesOutFirst() {
		seat = car;

		service.handcuff(player);

		assertEquals(List.of("NORMAL leaving=true"), during);
		assertTrue(service.isHandcuffed(player));
	}

	@Test
	@DisplayName("jail(): a prisoner still seated is let out, and only then moved to the cell")
	void jailTakesOutBeforeTheMove() {
		service.handcuff(player);
		seat = car;

		service.jail(player, 1);

		assertEquals(1, during.size());
		assertTrue(during.get(0).endsWith("leaving=true"), during.get(0));
		InOrder order = inOrder(cars, player);
		order.verify(cars).putOut(player);
		order.verify(player).teleport(cell);
	}

	@Test
	@DisplayName("carType: the type id of a gadget car, empty for anything else and without the gadget module")
	void carType() {
		assertEquals(Optional.of("sports_car"), service.carType(car));
		assertEquals(Optional.empty(), service.carType(mock(Entity.class)));
		service.setCars(Optional::empty, () -> LINE);
		assertEquals(Optional.empty(), service.carType(car));
	}
}
