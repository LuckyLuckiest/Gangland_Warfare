package org.luckyraven.gangland.gadget.car.npc;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.gadget.car.Car;
import org.luckyraven.gangland.gadget.car.CarPaint;
import org.luckyraven.gangland.gadget.car.CarService;
import org.luckyraven.gangland.gadget.car.vehicle.ParkedVehicle;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleSession;
import org.luckyraven.gangland.gadget.car.vehicle.entity.VehicleEntity;
import org.luckyraven.gangland.vehicle.CarFacts;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/**
 * Lane npc-cars-seam (P-CAR-12, P-CAR-13): {@link GadgetNpcCars} is a thin adapter over {@link CarService}; the guards
 * are the ones the {@code NpcCars} javadoc names.
 */
class GadgetNpcCarsTest {

	private static final String CAR_ID = "police_cruiser";

	private CarService    carService;
	private GadgetNpcCars npcCars;
	private Entity        car;
	private UUID          carId;

	@BeforeEach
	void setUp() {
		carService = mock(CarService.class);
		when(carService.carOf(any())).thenAnswer(invocation -> invocation.getArgument(0));
		npcCars    = new GadgetNpcCars(carService);
		car        = mock(Entity.class);
		carId      = UUID.randomUUID();
		when(car.getUniqueId()).thenReturn(carId);
	}

	private VehicleSession session(boolean npcDriven) {
		VehicleSession session = mock(VehicleSession.class);
		when(session.isNpcDriven()).thenReturn(npcDriven);
		when(carService.sessionOf(carId)).thenReturn(session);
		return session;
	}

	private void stubParked(UUID id, Entity bukkit) {
		VehicleEntity entity = mock(VehicleEntity.class);
		when(entity.getBukkitEntity()).thenReturn(bukkit);
		ParkedVehicle parked = mock(ParkedVehicle.class);
		when(parked.getEntity()).thenReturn(entity);
		when(carService.getParkedVehicle(id)).thenReturn(parked);
	}

	// ---- spawn ----

	@Test
	@DisplayName("spawn: placeTransient null (unknown id or null world) -> Optional.empty()")
	void spawn_unknown_empty() {
		Location at    = mock(Location.class);
		UUID     owner = UUID.randomUUID();
		when(carService.placeTransient(CAR_ID, at, owner)).thenReturn(null);

		assertEquals(Optional.empty(), npcCars.spawn(CAR_ID, at, owner));
		verify(carService).placeTransient(CAR_ID, at, owner);
	}

	@Test
	@DisplayName("spawn: placeTransient UUID -> the parked car's Bukkit entity")
	void spawn_known_entity() {
		Location at    = mock(Location.class);
		UUID     owner = UUID.randomUUID();
		stubParked(carId, car);
		when(carService.placeTransient(CAR_ID, at, owner)).thenReturn(carId);

		Optional<Entity> result = npcCars.spawn(CAR_ID, at, owner);

		assertTrue(result.isPresent());
		assertSame(car, result.get());
	}

	@Test
	@DisplayName("spawn: transient car whose parked record is gone -> Optional.empty()")
	void spawn_parkedRecordMissing_empty() {
		Location at = mock(Location.class);
		when(carService.placeTransient(CAR_ID, at, null)).thenReturn(carId);
		when(carService.getParkedVehicle(carId)).thenReturn(null);

		assertEquals(Optional.empty(), npcCars.spawn(CAR_ID, at, null));
	}

	// ---- factsOf ----

	private static Car sportsCar(String colorName) {
		return Car.builder().carId("sports_car").displayName("&6Sports &lCar").colorName(colorName).build();
	}

	@Test
	@DisplayName("factsOf: a driven car -> its type, its name without color codes, its color name")
	void factsOf_drivenCar() {
		VehicleSession session = session(false);
		when(session.getCar()).thenReturn(sportsCar("red"));
		when(session.getPaint()).thenReturn(CarPaint.NONE);

		assertEquals(Optional.of(new CarFacts("sports_car", "Sports Car", "red")), npcCars.factsOf(car));
	}

	@Test
	@DisplayName("factsOf: a parked car answers too; a type without Color_Name has an empty color name")
	void factsOf_parkedCar_noColor() {
		ParkedVehicle parked = mock(ParkedVehicle.class);
		when(parked.getCar()).thenReturn(sportsCar(null));
		when(parked.getPaint()).thenReturn(CarPaint.NONE);
		when(carService.getParkedVehicle(carId)).thenReturn(parked);

		assertEquals(Optional.of(new CarFacts("sports_car", "Sports Car", "")), npcCars.factsOf(car));
	}

	@Test
	@DisplayName("factsOf: a repainted car -> its own color name, driven and parked")
	void factsOf_ownColor() {
		CarPaint       blue    = new CarPaint("Body=BLUE_CONCRETE", "blue");
		VehicleSession session = session(false);
		when(session.getCar()).thenReturn(sportsCar("red"));
		when(session.getPaint()).thenReturn(blue);
		assertEquals(Optional.of(new CarFacts("sports_car", "Sports Car", "blue")), npcCars.factsOf(car));

		when(carService.sessionOf(carId)).thenReturn(null);
		ParkedVehicle parked = mock(ParkedVehicle.class);
		when(parked.getCar()).thenReturn(sportsCar("red"));
		when(parked.getPaint()).thenReturn(blue);
		when(carService.getParkedVehicle(carId)).thenReturn(parked);
		assertEquals(Optional.of(new CarFacts("sports_car", "Sports Car", "blue")), npcCars.factsOf(car));
	}

	@Test
	@DisplayName("factsOf: any other entity (a horse, a plain minecart) -> Optional.empty()")
	void factsOf_notAGadgetCar_empty() {
		assertEquals(Optional.empty(), npcCars.factsOf(car));
	}

	// ---- seat ----

	@Test
	@DisplayName("seat: delegates to mountNpc(driver, car uuid) and returns its result")
	void seat_delegatesToMountNpc() {
		when(carService.isTransient(carId)).thenReturn(true);
		LivingEntity body = mock(LivingEntity.class);
		when(carService.mountNpc(body, carId)).thenReturn(true);
		assertTrue(npcCars.seat(car, body));

		LivingEntity other = mock(LivingEntity.class);
		when(carService.mountNpc(other, carId)).thenReturn(false);
		assertFalse(npcCars.seat(car, other));
	}

	@Test
	@DisplayName("seat: a car that is not transient (a player's parked car) -> false, mountNpc never called")
	void seat_nonTransient_false() {
		LivingEntity body = mock(LivingEntity.class);
		when(carService.isTransient(carId)).thenReturn(false);
		when(carService.mountNpc(body, carId)).thenReturn(true);

		assertFalse(npcCars.seat(car, body));
		verify(carService, never()).mountNpc(any(), any());
	}

	// ---- steer ----

	@Test
	@DisplayName("steer: NPC session gets setInput(forward,false,false,false) and a COPY of the path")
	void steer_npcSession_setsInputAndCopy() {
		VehicleSession session = session(true);
		List<Location> path    = new ArrayList<>(List.of(mock(Location.class), mock(Location.class)));
		List<Location> expect  = new ArrayList<>(path);

		npcCars.steer(car, true, path);

		verify(session).setInput(true, false, false, false);
		@SuppressWarnings("unchecked")
		ArgumentCaptor<List<Location>> captor = ArgumentCaptor.forClass(List.class);
		verify(session).setSteerPath(captor.capture());
		assertEquals(expect, captor.getValue());
		assertNotSame(path, captor.getValue());
		path.clear();
		assertEquals(expect, captor.getValue(), "mutating the caller's list must not change the session's path");
	}

	@Test
	@DisplayName("steer: forward=false brakes (input false) and an empty path is passed through")
	void steer_brake_emptyPath() {
		VehicleSession session = session(true);

		npcCars.steer(car, false, List.of());

		verify(session).setInput(false, false, false, false);
		verify(session).setSteerPath(List.of());
	}

	@Test
	@DisplayName("steer: a player session is a no-op")
	void steer_playerSession_noop() {
		VehicleSession session = session(false);

		npcCars.steer(car, true, List.of(mock(Location.class)));

		verify(session, never()).setInput(anyBoolean(), anyBoolean(), anyBoolean(), anyBoolean());
		verify(session, never()).setSteerPath(anyList());
	}

	@Test
	@DisplayName("steer: no session (parked or unknown car) is a no-op")
	void steer_noSession_noop() {
		when(carService.sessionOf(carId)).thenReturn(null);

		npcCars.steer(car, true, List.of());

		verify(carService).sessionOf(carId);
		verifyNoMoreInteractions(carService);
	}

	@Test
	@DisplayName("steer: null path throws NullPointerException before any lookup, also for an unknown car")
	void steer_nullPath_npe() {
		assertThrows(NullPointerException.class, () -> npcCars.steer(car, true, null));
		verify(carService, never()).sessionOf(any());
	}

	// ---- park ----

	@Test
	@DisplayName("park: NPC session -> parkCar(uuid)")
	void park_npcSession_parks() {
		session(true);

		npcCars.park(car);

		verify(carService).parkCar(carId);
	}

	@Test
	@DisplayName("park: player session or no session (parked car) -> never parkCar")
	void park_notNpc_noop() {
		session(false);
		npcCars.park(car);

		when(carService.sessionOf(carId)).thenReturn(null);
		npcCars.park(car);

		verify(carService, never()).parkCar(any());
	}

	// ---- factsOf a click box ----

	@Test
	@DisplayName("factsOf: a click box over a parked car answers for that car, so a click on it is a click on a car everywhere")
	void factsOf_clickBox() {
		Entity box = mock(Entity.class);
		when(box.getUniqueId()).thenReturn(UUID.randomUUID());
		when(carService.carOf(box)).thenReturn(car);
		ParkedVehicle parked = mock(ParkedVehicle.class);
		when(parked.getCar()).thenReturn(Car.builder().carId("sedan").displayName("Sedan").build());
		when(parked.getPaint()).thenReturn(CarPaint.NONE);
		when(carService.getParkedVehicle(carId)).thenReturn(parked);

		assertEquals("sedan", npcCars.factsOf(box).orElseThrow().typeId());
	}

	// ---- remove ----

	@Test
	@DisplayName("remove: a non-transient (player's) car -> destroyCar never called")
	void remove_nonTransient_noop() {
		when(carService.isTransient(carId)).thenReturn(false);

		npcCars.remove(car);

		verify(carService, never()).destroyCar(any(), anyBoolean());
	}

	@Test
	@DisplayName("remove: transient car with a real Player passenger (no NPC metadata) -> refused")
	void remove_playerPassenger_refused() {
		when(carService.isTransient(carId)).thenReturn(true);
		Player player = mock(Player.class);
		when(player.hasMetadata("NPC")).thenReturn(false);
		when(player.isValid()).thenReturn(true);
		when(car.getPassengers()).thenReturn(List.of(player));

		npcCars.remove(car);

		verify(carService, never()).destroyCar(any(), anyBoolean());
	}

	@Test
	@DisplayName("remove: the parts of the car's model on the cart are no players: alone they do not block it, before a player they do not hide him")
	void remove_partsAboard() {
		when(carService.isTransient(carId)).thenReturn(true);
		Player player = mock(Player.class);
		when(player.isValid()).thenReturn(true);
		when(car.getPassengers()).thenReturn(List.of(mock(Entity.class), player, mock(Entity.class)));

		npcCars.remove(car);
		verify(carService, never()).destroyCar(any(), anyBoolean());

		when(car.getPassengers()).thenReturn(List.of(mock(Entity.class), mock(Entity.class)));
		npcCars.remove(car);
		verify(carService).destroyCar(carId, false);
	}

	@Test
	@DisplayName("remove: a Citizens body (Player with NPC metadata) as passenger does not block removal")
	void remove_npcPassenger_removed() {
		when(carService.isTransient(carId)).thenReturn(true);
		Player body = mock(Player.class);
		when(body.hasMetadata("NPC")).thenReturn(true);
		when(car.getPassengers()).thenReturn(List.of(body));

		npcCars.remove(car);

		verify(carService).destroyCar(carId, false);
	}

	@Test
	@DisplayName("remove: design 14 #2 - invalid (unloaded), not dead, no passengers -> still destroyCar(uuid, false)")
	void remove_invalidUnloaded_stillRemoves() {
		when(carService.isTransient(carId)).thenReturn(true);
		when(car.isValid()).thenReturn(false);
		when(car.isDead()).thenReturn(false);
		when(car.getPassengers()).thenReturn(List.of());

		npcCars.remove(car);

		verify(carService).destroyCar(carId, false);
	}

	@Test
	@DisplayName("remove: T-1114 - a dead Player passenger without NPC metadata is ignored -> destroyCar(uuid, false)")
	void remove_deadPassenger_stillRemoves() {
		when(carService.isTransient(carId)).thenReturn(true);
		Player body = mock(Player.class);
		when(body.hasMetadata("NPC")).thenReturn(false);
		when(body.isDead()).thenReturn(true);
		when(body.isValid()).thenReturn(true);
		when(car.getPassengers()).thenReturn(List.of(body));

		npcCars.remove(car);

		verify(carService).destroyCar(carId, false);
	}

	@Test
	@DisplayName("remove: T-1114 - an invalid Player passenger without NPC metadata is ignored -> destroyCar(uuid, false)")
	void remove_invalidPassenger_stillRemoves() {
		when(carService.isTransient(carId)).thenReturn(true);
		Player body = mock(Player.class);
		when(body.hasMetadata("NPC")).thenReturn(false);
		when(body.isDead()).thenReturn(false);
		when(body.isValid()).thenReturn(false);
		when(car.getPassengers()).thenReturn(List.of(body));

		npcCars.remove(car);

		verify(carService).destroyCar(carId, false);
	}

	@Test
	@DisplayName("remove: T-1114 - a living valid real Player passenger still refuses removal")
	void remove_livingPlayerPassenger_stillRefused() {
		when(carService.isTransient(carId)).thenReturn(true);
		Player player = mock(Player.class);
		when(player.hasMetadata("NPC")).thenReturn(false);
		when(player.isDead()).thenReturn(false);
		when(player.isValid()).thenReturn(true);
		when(car.getPassengers()).thenReturn(List.of(player));

		npcCars.remove(car);

		verify(carService, never()).destroyCar(any(), anyBoolean());
	}
}
