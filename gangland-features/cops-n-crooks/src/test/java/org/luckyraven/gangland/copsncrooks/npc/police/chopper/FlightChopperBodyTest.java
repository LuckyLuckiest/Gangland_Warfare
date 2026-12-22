package org.luckyraven.gangland.copsncrooks.npc.police.chopper;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.keystone.flight.FlightBody;
import org.luckyraven.keystone.flight.FlightInput;
import org.luckyraven.keystone.flight.FlightPilot;
import org.luckyraven.keystone.flight.FlightProfile;
import org.luckyraven.keystone.flight.FlightState;
import org.luckyraven.keystone.model.ModelHit;
import org.luckyraven.keystone.model.ModelInstance;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link FlightChopperBody} (0.23.0 chopper-bind, P-CH-1/P-CH-5/P-CH-7): the {@link ChopperBody} seam over a
 * keystone-flight {@link FlightBody}. The body is a Mockito mock (final class, inline mock maker); the state is a real
 * {@link FlightState} record.
 */
@DisplayName("FlightChopperBody")
class FlightChopperBodyTest {

	private final FlightBody body = mock(FlightBody.class);

	private static FlightState state(double yaw, double pitch, double roll, int contacts) {
		return new FlightState(1, 2, 3, 0, 0, 0, yaw, 0, pitch, roll, contacts);
	}

	private FlightChopperBody wrap(List<Integer> modelData) {
		return new FlightChopperBody(body, modelData);
	}

	@Test
	@DisplayName("delegates: id, location, alive, remove and rayHit pass through to the flight body")
	void delegates() {
		UUID     id       = UUID.randomUUID();
		Location location = new Location(mock(World.class), 4, 70, 5);
		Location origin   = new Location(mock(World.class), 0, 70, 0);
		Vector   dir      = new Vector(1, 0, 0);
		when(body.id()).thenReturn(id);
		when(body.location()).thenReturn(location);
		when(body.alive()).thenReturn(true, false);
		when(body.rayHit(origin, dir, 96.0)).thenReturn(OptionalDouble.of(7.5));
		FlightChopperBody chopper = wrap(List.of());

		assertEquals(id, chopper.id());
		assertSame(location, chopper.location());
		assertTrue(chopper.alive());
		assertFalse(chopper.alive());
		assertEquals(OptionalDouble.of(7.5), chopper.rayHit(origin, dir, 96.0));
		chopper.remove();
		verify(body, times(1)).remove();
	}

	@Test
	@DisplayName("a miss is an empty OptionalDouble, not an error")
	void rayMiss() {
		when(body.rayHit(any(Location.class), any(Vector.class), org.mockito.ArgumentMatchers.anyDouble()))
				.thenReturn(OptionalDouble.empty());

		assertTrue(wrap(List.of()).rayHit(mock(Location.class), new Vector(0, 1, 0), 10.0).isEmpty());
	}

	@Test
	@DisplayName("grounded_fromContacts: CONTACT_DOWN -> true; CONTACT_SIDE or CONTACT_UP only, or none -> false")
	void grounded_fromContacts() {
		FlightChopperBody chopper = wrap(List.of());

		when(body.state()).thenReturn(state(0, 0, 0, FlightState.CONTACT_DOWN));
		assertTrue(chopper.grounded());
		when(body.state()).thenReturn(state(0, 0, 0, FlightState.CONTACT_DOWN | FlightState.CONTACT_SIDE));
		assertTrue(chopper.grounded());
		when(body.state()).thenReturn(state(0, 0, 0, FlightState.CONTACT_SIDE));
		assertFalse(chopper.grounded());
		when(body.state()).thenReturn(state(0, 0, 0, FlightState.CONTACT_UP));
		assertFalse(chopper.grounded());
		when(body.state()).thenReturn(state(0, 0, 0, 0));
		assertFalse(chopper.grounded());
	}

	@Test
	@DisplayName("crash_setsDescendingSpinPilot: crash() sets a pilot whose input is (0, 0, -1, 1, 0, 1) whatever the state")
	void crash_setsDescendingSpinPilot() {
		wrap(List.of()).crash();

		ArgumentCaptor<FlightPilot> pilot = ArgumentCaptor.forClass(FlightPilot.class);
		verify(body, times(1)).setPilot(pilot.capture());
		FlightInput expected = new FlightInput(0, 0, -1, 1, 0, 1);
		assertEquals(expected, pilot.getValue().sample(state(10, 5, 3, 0), FlightProfile.helicopter()));
		assertEquals(expected, pilot.getValue().sample(state(200, -5, 9, FlightState.CONTACT_SIDE), FlightProfile.helicopter()));
	}

	@Test
	@DisplayName("attitude_fromState: yaw, pitch and roll are the flight state's")
	void attitude_fromState() {
		when(body.state()).thenReturn(state(30.0, 4.5, -7.0, 0));
		FlightChopperBody chopper = wrap(List.of());

		assertEquals(30.0, chopper.yaw(), 1e-9);
		assertEquals(4.5, chopper.pitch(), 1e-9);
		assertEquals(-7.0, chopper.roll(), 1e-9);
	}

	@Test
	@DisplayName("partModelData_fromBuiltItems: the list given at construction comes back in order, and is a copy")
	void partModelData_fromBuiltItems() {
		List<Integer>     given   = new ArrayList<>(List.of(1001, 0, 0));
		FlightChopperBody chopper = wrap(given);
		given.set(0, 9);

		assertEquals(List.of(1001, 0, 0), chopper.partModelData());
		assertThrows(UnsupportedOperationException.class, () -> chopper.partModelData().add(5));
	}

	private void modelZone(Location origin, Vector dir, OptionalDouble box, Double zone) {
		ModelInstance model = mock(ModelInstance.class);
		when(body.model()).thenReturn(Optional.of(model));
		when(body.rayHit(origin, dir, 96.0)).thenReturn(box);
		when(model.rayHit(origin, dir, 96.0)).thenReturn(zone == null ? Optional.empty()
		                                                               : Optional.of(new ModelHit("Tail", zone)));
	}

	@Test
	@DisplayName("rayHit_zoneOnly: the box misses and a zone at 7.0 gives 7.0")
	void rayHit_zoneOnly() {
		Location origin = new Location(mock(World.class), 0, 70, 0);
		Vector   dir    = new Vector(1, 0, 0);
		modelZone(origin, dir, OptionalDouble.empty(), 7.0);

		assertEquals(OptionalDouble.of(7.0), wrap(List.of()).rayHit(origin, dir, 96.0));
	}

	@Test
	@DisplayName("rayHit_nearerWins: the box at 5.0 and a zone at 4.0 give 4.0; the box when nearer")
	void rayHit_nearerWins() {
		Location origin = new Location(mock(World.class), 0, 70, 0);
		Vector   dir    = new Vector(1, 0, 0);
		modelZone(origin, dir, OptionalDouble.of(5.0), 4.0);
		assertEquals(OptionalDouble.of(4.0), wrap(List.of()).rayHit(origin, dir, 96.0));

		modelZone(origin, dir, OptionalDouble.of(5.0), 6.0);
		assertEquals(OptionalDouble.of(5.0), wrap(List.of()).rayHit(origin, dir, 96.0));
	}

	@Test
	@DisplayName("rayHit_wideFlightBox: a box that only keeps the model off walls stops no shot; the stock 1.5 / 1.0 box and the zones do")
	void rayHit_wideFlightBox() {
		World             world   = mock(World.class);
		FlightChopperBody chopper = new FlightChopperBody(body, List.of(), true);
		Vector            east    = new Vector(1, 0, 0);
		when(body.location()).thenReturn(new Location(world, 20, 70, 0));

		Location beside = new Location(world, 0, 70, 4.0);
		modelZone(beside, east, OptionalDouble.of(15.0), null);
		assertTrue(chopper.rayHit(beside, east, 96.0).isEmpty(), "4 blocks beside the cabin is a miss");
		modelZone(beside, east, OptionalDouble.of(15.0), 19.0);
		assertEquals(OptionalDouble.of(19.0), chopper.rayHit(beside, east, 96.0), "but a zone there is hit");

		Location straight = new Location(world, 0, 70.9, 1.4);
		modelZone(straight, east, OptionalDouble.of(15.0), null);
		assertEquals(18.5, chopper.rayHit(straight, east, 96.0).orElseThrow(), 1e-6);
		modelZone(straight, east, OptionalDouble.of(15.0), 17.0);
		assertEquals(17.0, chopper.rayHit(straight, east, 96.0).orElseThrow(), 1e-6);

		Location inside = new Location(world, 20, 70, 0);
		modelZone(inside, east, OptionalDouble.of(0.0), null);
		assertEquals(0.0, chopper.rayHit(inside, east, 96.0).orElseThrow(), 1e-6);

		modelZone(straight, east, OptionalDouble.empty(), null);
		assertTrue(chopper.rayHit(straight, east, 96.0).isEmpty(), "out of range or another world");
	}

	@Test
	@DisplayName("rayHit_partsBody_unchanged: a parts body answers with the box alone")
	void rayHit_partsBody_unchanged() {
		Location origin = new Location(mock(World.class), 0, 70, 0);
		Vector   dir    = new Vector(1, 0, 0);
		when(body.rayHit(origin, dir, 96.0)).thenReturn(OptionalDouble.of(3.0));

		assertEquals(OptionalDouble.of(3.0), wrap(List.of()).rayHit(origin, dir, 96.0));
	}

	@Test
	@DisplayName("a model body's partModelData is empty whatever was passed")
	void modelBody_noPartModelData() {
		when(body.model()).thenReturn(Optional.of(mock(ModelInstance.class)));

		assertTrue(wrap(List.of(1, 2)).partModelData().isEmpty());
	}
}
