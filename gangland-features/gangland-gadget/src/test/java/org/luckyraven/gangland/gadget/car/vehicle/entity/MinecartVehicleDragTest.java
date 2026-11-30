package org.luckyraven.gangland.gadget.car.vehicle.entity;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Minecart;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.gadget.car.Car;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * S0 / P-SPD-1..P-SPD-4 (council C-88, docket T-1059): a driven minecart is multiplied by the server's derailed velocity
 * modifier (vanilla 0.5 per axis) before it moves, so a commanded 0.8 blocks per tick moved about 0.4. While driven the
 * X and Z factors are 1.0 (Y keeps its own value so the slab step-up stays tuned); {@link MinecartVehicle#release()}
 * gives the cart back the factor it had before the first drive so a car nobody drives still comes to rest.
 *
 * <p>The cart is a stateful mock: {@code setDerailedVelocityMod} really changes what {@code getDerailedVelocityMod}
 * returns, so a wrapper that re-reads the factor on a later tick and saves its own driven value is caught.
 */
@DisplayName("MinecartVehicle - derailed velocity modifier while driven, restored on release")
class MinecartVehicleDragTest {

	private static final double EPS = 1e-9;

	private Minecart     cart;
	private Vector       modifier;
	private List<Vector> sets;
	private Car          car;

	@BeforeEach
	void setUp() {
		cart     = mock(Minecart.class);
		modifier = new Vector(0.5, 0.5, 0.5);
		sets     = new ArrayList<>();
		car      = Car.builder().carId("test_car").build();

		when(cart.isDead()).thenReturn(false);
		when(cart.isValid()).thenReturn(true);
		when(cart.getVelocity()).thenReturn(new Vector(0, 0, 0));
		when(cart.getDerailedVelocityMod()).thenAnswer(invocation -> modifier.clone());
		doAnswer(invocation -> {
			Vector value = ((Vector) invocation.getArgument(0)).clone();
			modifier = value;
			sets.add(value);
			return null;
		}).when(cart).setDerailedVelocityMod(any(Vector.class));

		// canStepUp probes the block ahead: open air, so no step-up and no extra velocity on the player path.
		Location location = mock(Location.class);
		Block    here     = mock(Block.class);
		Block    probe    = mock(Block.class);
		when(cart.getLocation()).thenReturn(location);
		when(location.getBlock()).thenReturn(here);
		when(here.getRelative(any(BlockFace.class))).thenReturn(probe);
		when(probe.getBlockData()).thenReturn(mock(BlockData.class));
		when(probe.getType()).thenReturn(Material.AIR);
	}

	private MinecartVehicle wrapper() {
		return new MinecartVehicle(car, cart);
	}

	private static void assertVector(double x, double y, double z, Vector actual) {
		assertEquals(x, actual.getX(), EPS, "x");
		assertEquals(y, actual.getY(), EPS, "y");
		assertEquals(z, actual.getZ(), EPS, "z");
	}

	@Test
	@DisplayName("drive_setsXzOneKeepsY: driven modifier is (1.0, 0.5, 1.0), applied before setVelocity")
	void drive_setsXzOneKeepsY() {
		wrapper().updateMovement(0.8, 0f);

		InOrder order = inOrder(cart);
		ArgumentCaptor<Vector> captor = ArgumentCaptor.forClass(Vector.class);
		order.verify(cart).setDerailedVelocityMod(captor.capture());
		order.verify(cart).setVelocity(any(Vector.class));
		assertVector(1.0, 0.5, 1.0, captor.getValue());
	}

	@Test
	@DisplayName("drive_velocityNotCompensated: the drag is fixed, the velocity is still exactly the commanded 0.8")
	void drive_velocityNotCompensated() {
		wrapper().updateMovement(0.8, 0f);

		verify(cart).setDerailedVelocityMod(any(Vector.class));
		ArgumentCaptor<Vector> captor = ArgumentCaptor.forClass(Vector.class);
		verify(cart).setVelocity(captor.capture());
		Vector velocity = captor.getValue();
		assertEquals(0.8, Math.hypot(velocity.getX(), velocity.getZ()), EPS, "horizontal length");
		assertEquals(0.0, velocity.getY(), EPS, "no step-up on open ground: Y keeps the cart's own velocity");
	}

	@Test
	@DisplayName("drive_customYKept: a cart whose saved modifier is (0.5, 0.3, 0.5) is driven at (1.0, 0.3, 1.0)")
	void drive_customYKept() {
		modifier = new Vector(0.5, 0.3, 0.5);

		wrapper().updateMovement(0.8, 0f);

		assertEquals(1, sets.size());
		assertVector(1.0, 0.3, 1.0, sets.get(0));
	}

	@Test
	@DisplayName("drive_everyCallWhileDriven: each updateMovement sets the driven modifier again, saved value stays")
	void drive_everyCallWhileDriven() {
		MinecartVehicle vehicle = wrapper();

		vehicle.updateMovement(0.8, 0f);
		vehicle.updateMovement(0.8, 0f);
		vehicle.updateMovement(0.8, 0f);

		assertEquals(3, sets.size());
		sets.forEach(value -> assertVector(1.0, 0.5, 1.0, value));
	}

	@Test
	@DisplayName("drive_atZeroSpeed: a driven car that is standing still still carries the driven modifier")
	void drive_atZeroSpeed() {
		wrapper().updateMovement(0.0, 0f);

		assertEquals(1, sets.size());
		assertVector(1.0, 0.5, 1.0, sets.get(0));
	}

	@Test
	@DisplayName("drive_reset_isApplied_again: something resets the modifier mid-drive -> the next tick sets 1.0 again")
	void drive_resetMidDrive_isAppliedAgain() {
		MinecartVehicle vehicle = wrapper();
		vehicle.updateMovement(0.8, 0f);
		modifier = new Vector(0.5, 0.5, 0.5);

		vehicle.updateMovement(0.8, 0f);

		assertVector(1.0, 0.5, 1.0, modifier);
		assertEquals(2, sets.size());
	}

	@Test
	@DisplayName("release_restoresSaved: drive then release -> the modifier read before the first drive is back")
	void release_restoresSaved() {
		MinecartVehicle vehicle = wrapper();
		vehicle.updateMovement(0.8, 0f);

		vehicle.release();

		assertVector(0.5, 0.5, 0.5, modifier);
	}

	@Test
	@DisplayName("release_restoresSaved_custom: a cart that had (0.4, 0.3, 0.4) gets exactly that back, all three axes")
	void release_restoresSavedCustom() {
		modifier = new Vector(0.4, 0.3, 0.4);
		MinecartVehicle vehicle = wrapper();
		vehicle.updateMovement(0.8, 0f);

		vehicle.release();

		assertVector(0.4, 0.3, 0.4, modifier);
	}

	@Test
	@DisplayName("release_afterManyTicks_restoresOriginal: re-reading the cart while driven must not save the driven value")
	void release_afterManyTicks_restoresOriginal() {
		MinecartVehicle vehicle = wrapper();
		vehicle.updateMovement(0.8, 0f);
		vehicle.updateMovement(0.8, 0f);
		vehicle.updateMovement(0.8, 0f);

		vehicle.release();

		assertVector(0.5, 0.5, 0.5, modifier);
	}

	@Test
	@DisplayName("release_neverSetsVelocity: release does not touch the velocity, the cart keeps it and slows by itself")
	void release_neverSetsVelocity() {
		MinecartVehicle vehicle = wrapper();
		vehicle.updateMovement(0.8, 0f);
		verify(cart, times(1)).setVelocity(any(Vector.class));

		vehicle.release();

		verify(cart, times(1)).setVelocity(any(Vector.class));
		assertEquals(2, sets.size(), "one drive set + one restore");
	}

	@Test
	@DisplayName("release_idempotent: release twice after one drive restores once")
	void release_idempotent() {
		MinecartVehicle vehicle = wrapper();
		vehicle.updateMovement(0.8, 0f);

		vehicle.release();
		vehicle.release();

		assertEquals(2, sets.size(), "one drive set + one restore");
		assertVector(0.5, 0.5, 0.5, sets.get(1));
	}

	@Test
	@DisplayName("release_neverDriven: a placed car that nobody drove gets no call (spawn keeps vanilla drag)")
	void release_neverDriven() {
		wrapper().release();

		verify(cart, never()).setDerailedVelocityMod(any(Vector.class));
	}

	@Test
	@DisplayName("release_nullCart_doesNotThrow: a wrapper that never spawned a cart releases quietly")
	void release_nullCart() {
		MinecartVehicle vehicle = new MinecartVehicle(car);

		assertDoesNotThrow(vehicle::release);
	}

	@Test
	@DisplayName("deadCart_noCalls: dead cart -> neither drive nor release touches the modifier")
	void deadCart_noCalls() {
		when(cart.isDead()).thenReturn(true);
		MinecartVehicle vehicle = wrapper();

		vehicle.updateMovement(0.8, 0f);
		vehicle.release();

		verify(cart, never()).setDerailedVelocityMod(any(Vector.class));
		verify(cart, never()).setVelocity(any(Vector.class));
	}

	@Test
	@DisplayName("release_diedWhileDriven_noCall: cart removed after the drive -> release makes no call")
	void release_diedWhileDriven() {
		MinecartVehicle vehicle = wrapper();
		vehicle.updateMovement(0.8, 0f);
		when(cart.isDead()).thenReturn(true);
		sets.clear();

		vehicle.release();

		assertTrue(sets.isEmpty());
	}

	@Test
	@DisplayName("release_unloadedNotDead_restores: invalid but not dead (chunk unloaded) -> restored exactly once")
	void release_unloadedNotDead_restores() {
		MinecartVehicle vehicle = wrapper();
		vehicle.updateMovement(0.8, 0f);
		when(cart.isValid()).thenReturn(false);
		when(cart.isDead()).thenReturn(false);
		sets.clear();

		vehicle.release();
		vehicle.release();

		assertEquals(1, sets.size(), "exactly one restore");
		assertVector(0.5, 0.5, 0.5, sets.get(0));
	}

	@Test
	@DisplayName("redrive_afterRelease: drive, release, drive -> the last modifier is driven again (1.0, 0.5, 1.0)")
	void redrive_afterRelease() {
		MinecartVehicle vehicle = wrapper();
		vehicle.updateMovement(0.8, 0f);
		vehicle.release();

		vehicle.updateMovement(0.8, 0f);

		assertVector(1.0, 0.5, 1.0, modifier);
		vehicle.release();
		assertVector(0.5, 0.5, 0.5, modifier);
	}

	@Test
	@DisplayName("spawn_leavesDrag: spawn keeps vanilla drag (setMaxSpeed 10, setSlowWhenEmpty false, no modifier call)")
	void spawn_leavesDrag() {
		World    world    = mock(World.class);
		Location location = mock(Location.class);
		when(location.getWorld()).thenReturn(world);
		when(location.clone()).thenReturn(location);
		when(world.spawn(location, Minecart.class)).thenReturn(cart);

		new MinecartVehicle(car).spawn(location);

		verify(cart).setMaxSpeed(10.0);
		verify(cart).setSlowWhenEmpty(false);
		verify(cart, never()).setDerailedVelocityMod(any(Vector.class));
	}

	@Test
	@DisplayName("reloadWrapper_leavesDrag: wrapping a survivor sets no modifier until the first updateMovement")
	void reloadWrapper_leavesDrag() {
		new MinecartVehicle(car, cart);

		verify(cart, never()).setDerailedVelocityMod(any(Vector.class));
	}

	@Test
	@DisplayName("vehicleEntityDefaultRelease_noop: an implementation that does not override release() is unaffected")
	void vehicleEntityDefaultRelease_noop() {
		VehicleEntity plain = new VehicleEntity() {
			@Override
			public void spawn(Location location) {
			}

			@Override
			public void mount(org.bukkit.entity.Player player) {
			}

			@Override
			public void despawn() {
			}

			@Override
			public void updateMovement(double speed, float yaw) {
			}

			@Override
			public void setFacing(float yaw) {
			}

			@Override
			public boolean isAlive() {
				return true;
			}

			@Override
			public Location getLocation() {
				return null;
			}

			@Override
			public org.bukkit.entity.Entity getBukkitEntity() {
				return null;
			}

			@Override
			public java.util.UUID getEntityUUID() {
				return null;
			}
		};

		assertDoesNotThrow(plain::release);
	}
}
