package org.luckyraven.gangland.copsncrooks.listener.police;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.vehicle.VehicleExitEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.intake.JailIntakeService;
import org.luckyraven.gangland.copsncrooks.detainment.inventory.SeizedInventoryService;
import org.luckyraven.gangland.copsncrooks.detainment.paperwork.PaperworkItemFactory;
import org.luckyraven.gangland.copsncrooks.detainment.paperwork.PaperworkView;
import org.luckyraven.gangland.copsncrooks.detainment.transit.TransitService;
import org.luckyraven.gangland.copsncrooks.jail.JailService;
import org.luckyraven.gangland.events.vehicle.CarMoveEvent;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 0.24.0 F3: a cuffed or jailed player drives no gadget car, and the police can still take him out of one. */
@DisplayName("DetainmentListener - a restrained player and gadget cars")
class DetainmentListenerDriverTest {

	private DetainmentService  detainment;
	private DetainmentListener listener;
	private Player             player;
	private Minecart           car;

	@BeforeEach
	void setUp() {
		detainment = mock(DetainmentService.class);
		listener   = new DetainmentListener(detainment, mock(JailService.class), mock(TransitService.class),
		                                    mock(PaperworkItemFactory.class), mock(PaperworkView.class),
		                                    mock(JailIntakeService.class), mock(SeizedInventoryService.class));
		player     = mock(Player.class);
		car        = mock(Minecart.class);
		when(detainment.isRestrained(player)).thenReturn(true);
		when(detainment.carType(any(Entity.class))).thenReturn(Optional.empty());
		when(detainment.carType(car)).thenReturn(Optional.of("sports_car"));
	}

	@Test
	@DisplayName("his own exit is refused, the one the police make is not")
	void exit() {
		VehicleExitEvent own = new VehicleExitEvent(car, player);
		listener.onVehicleExit(own);
		assertTrue(own.isCancelled());

		when(detainment.isLeavingVehicle(player)).thenReturn(true);
		VehicleExitEvent taken = new VehicleExitEvent(car, player);
		listener.onVehicleExit(taken);
		assertFalse(taken.isCancelled());
	}

	@Test
	@DisplayName("a click on a gadget car is refused; one on anything else, or by a free player, is not this handler's")
	void boarding() {
		PlayerInteractEntityEvent onCar = new PlayerInteractEntityEvent(player, car);
		listener.onBoardCar(onCar);
		assertTrue(onCar.isCancelled());
		verify(detainment).tickVisuals(player);

		PlayerInteractEntityEvent onOther = new PlayerInteractEntityEvent(player, mock(Entity.class));
		listener.onBoardCar(onOther);
		assertFalse(onOther.isCancelled());

		when(detainment.isRestrained(player)).thenReturn(false);
		PlayerInteractEntityEvent free = new PlayerInteractEntityEvent(player, car);
		listener.onBoardCar(free);
		assertFalse(free.isCancelled());
	}

	@Test
	@DisplayName("P1: while a cop is cuffing him he gets into no gadget car; once the cop lets go he does")
	void boardingWhileBeingCuffed() {
		when(detainment.isRestrained(player)).thenReturn(false);
		when(detainment.isBeingCuffed(player)).thenReturn(true);
		PlayerInteractEntityEvent held = new PlayerInteractEntityEvent(player, car);
		listener.onBoardCar(held);
		assertTrue(held.isCancelled());

		PlayerInteractEntityEvent onOther = new PlayerInteractEntityEvent(player, mock(Entity.class));
		listener.onBoardCar(onOther);
		assertFalse(onOther.isCancelled());

		when(detainment.isBeingCuffed(player)).thenReturn(false);
		PlayerInteractEntityEvent free = new PlayerInteractEntityEvent(player, car);
		listener.onBoardCar(free);
		assertFalse(free.isCancelled());
	}

	@Test
	@DisplayName("the click is refused before the gadget module's NORMAL handler could seat him")
	void boardingRunsFirst() throws NoSuchMethodException {
		EventHandler handler = DetainmentListener.class.getMethod("onBoardCar", PlayerInteractEntityEvent.class)
		                                               .getAnnotation(EventHandler.class);
		assertEquals(EventPriority.LOWEST, handler.priority());
	}

	@Test
	@DisplayName("a restrained player whose car moves is taken out of it; a free driver is left alone")
	void moving() {
		Location     at   = new Location(null, 0, 64, 0);
		CarMoveEvent move = new CarMoveEvent(player, car, at, at, 16);
		listener.onCarMove(move);
		verify(detainment).takeOutOfVehicle(player, "steer");

		Player free = mock(Player.class);
		listener.onCarMove(new CarMoveEvent(free, car, at, at, 16));
		verify(detainment, never()).takeOutOfVehicle(org.mockito.ArgumentMatchers.eq(free), anyString());
	}
}
