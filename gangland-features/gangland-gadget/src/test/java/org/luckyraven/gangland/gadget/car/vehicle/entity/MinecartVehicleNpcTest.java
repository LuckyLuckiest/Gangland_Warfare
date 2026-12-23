package org.luckyraven.gangland.gadget.car.vehicle.entity;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.gadget.car.Car;
import org.luckyraven.keystone.testkit.BukkitStatics;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Lane gadget-npc-drive, brief R6 and docket T-1113 (council C-91): any entity can be seated in a car (an NPC body is
 * not a {@link Player} type), and the wrapper built around a car entity that survived a restart gets the same cart
 * settings a spawned one gets - Bukkit's maxSpeed is a transient field (default 0.4) that the NBT does not keep, so
 * without it the reclaimed car tops out at half the speed {@code CarMoveEvent} reports once car-speed removed the drag.
 *
 * <p>{@code VehicleEntity.mount(Player)} stays an abstract method on purpose: car-speed's
 * {@code MinecartVehicleDragTest} implements it with {@code @Override} and is kept as merged. The new
 * {@code mount(Entity)} is a default method that forwards a {@code Player} to it.
 */
@DisplayName("MinecartVehicle - mount(Entity) and the reclaimed-survivor wrapper")
class MinecartVehicleNpcTest {

	private Minecart cart;
	private Car      car;

	@BeforeEach
	void setUp() {
		cart = mock(Minecart.class);
		when(cart.isDead()).thenReturn(false);
		car = Car.builder().carId("test_car").build();
	}

	// ------------------------------------------------------------------ wobble

	@Test
	@DisplayName("wobble_partsAreNoRiders: a cart that carries only its model's parts wobbles, one with somebody in it does not")
	void wobble_partsAreNoRiders() {
		try (BukkitStatics bukkit = BukkitStatics.install()) {
			when(cart.getLocation()).thenReturn(new Location(null, 1, 64, 1));
			when(bukkit.scheduler().runTaskTimer(any(Plugin.class), any(Runnable.class), anyLong(), anyLong()))
					.thenReturn(mock(BukkitTask.class));
			MinecartVehicle vehicle = new MinecartVehicle(car, cart);
			JavaPlugin      plugin  = mock(JavaPlugin.class);

			when(cart.getPassengers()).thenReturn(List.of(mock(Entity.class), mock(LivingEntity.class)));
			vehicle.wobble(plugin);
			verify(bukkit.scheduler(), never()).runTaskTimer(any(Plugin.class), any(Runnable.class), anyLong(), anyLong());

			when(cart.getPassengers()).thenReturn(List.of(mock(Entity.class)));
			vehicle.wobble(plugin);
			verify(bukkit.scheduler()).runTaskTimer(any(Plugin.class), any(Runnable.class), anyLong(), anyLong());
		}
	}

	// ------------------------------------------------------------------ mount(Entity)

	@Test
	@DisplayName("mount_npcBody_addsPassenger: a body that is not a Player is seated with addPassenger")
	void mount_npcBody_addsPassenger() {
		MinecartVehicle vehicle = new MinecartVehicle(car, cart);
		LivingEntity    body    = mock(LivingEntity.class);

		vehicle.mount((Entity) body);

		verify(cart).addPassenger(body);
	}

	@Test
	@DisplayName("mount_playerBody_addsPassenger: the player path still seats the player exactly once")
	void mount_playerBody_addsPassenger() {
		MinecartVehicle vehicle = new MinecartVehicle(car, cart);
		Player          player  = mock(Player.class);

		vehicle.mount(player);

		verify(cart).addPassenger(player);
	}

	@Test
	@DisplayName("mount_playerTypedAsEntity_addsPassenger: a Citizens PLAYER body passed as an Entity is seated too")
	void mount_playerTypedAsEntity_addsPassenger() {
		MinecartVehicle vehicle = new MinecartVehicle(car, cart);
		Player          citizen = mock(Player.class);

		vehicle.mount((Entity) citizen);

		verify(cart).addPassenger(citizen);
	}

	@Test
	@DisplayName("mount_deadCart_noop: a removed cart seats nobody, whoever is passed")
	void mount_deadCart_noop() {
		when(cart.isDead()).thenReturn(true);
		MinecartVehicle vehicle = new MinecartVehicle(car, cart);

		vehicle.mount((Entity) mock(LivingEntity.class));
		vehicle.mount(mock(Player.class));

		verify(cart, never()).addPassenger(any(Entity.class));
	}

	@Test
	@DisplayName("defaultMount_playerBody_delegates: an implementation that only knows mount(Player) still gets a Player")
	void defaultMount_playerBody_delegates() {
		List<Player> mounted = new ArrayList<>();
		VehicleEntity plain = new VehicleEntity() {
			@Override
			public void spawn(Location location) {
			}

			@Override
			public void mount(Player player) {
				mounted.add(player);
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
			public Entity getBukkitEntity() {
				return null;
			}

			@Override
			public UUID getEntityUUID() {
				return null;
			}
		};
		Player player = mock(Player.class);

		plain.mount((Entity) player);
		plain.mount((Entity) mock(LivingEntity.class));

		assertEquals(1, mounted.size(), "only the Player is forwarded; a plain living body is ignored by the default");
		assertSame(player, mounted.get(0));
	}

	// ------------------------------------------------------------------ T-1113

	@Test
	@DisplayName("reclaimedWrapper_setsMaxSpeedAndSlowWhenEmpty: T-1113, the survivor gets setMaxSpeed(10) and setSlowWhenEmpty(false)")
	void reclaimedWrapper_setsMaxSpeedAndSlowWhenEmpty() {
		new MinecartVehicle(car, cart);

		verify(cart).setMaxSpeed(10.0);
		verify(cart).setSlowWhenEmpty(false);
	}

	@Test
	@DisplayName("reclaimedWrapper_stillLeavesDrag: car-speed's rule holds, no derailed modifier call until the first drive")
	void reclaimedWrapper_stillLeavesDrag() {
		new MinecartVehicle(car, cart);

		verify(cart, never()).setDerailedVelocityMod(any(Vector.class));
	}
}
