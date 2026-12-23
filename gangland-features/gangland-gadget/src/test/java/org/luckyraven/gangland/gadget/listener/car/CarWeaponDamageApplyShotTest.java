package org.luckyraven.gangland.gadget.listener.car;

import org.luckyraven.gangland.events.vehicle.CarDamageEvent;
import java.util.ArrayList;
import org.bukkit.Material;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.bartizan.api.event.WeaponShootEvent;
import org.luckyraven.bartizan.api.weapon.GunWeapon;
import org.luckyraven.bartizan.api.weapon.MeleeWeapon;
import org.luckyraven.gangland.gadget.car.Car;
import org.luckyraven.gangland.gadget.car.CarService;
import org.luckyraven.gangland.gadget.car.vehicle.ParkedVehicle;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleRegistry;
import org.luckyraven.gangland.gadget.car.vehicle.entity.VehicleEntity;

import org.luckyraven.keystone.testkit.BukkitStatics;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.doAnswer;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Task 13: {@link CarWeaponDamageListener#applyShot} is the one damage path for a bullet, by cart UUID, so the own-ride
 * and pending right-click guards hold for model zone hits too.
 */
@DisplayName("CarWeaponDamageListener.applyShot - the guards hold for zone hits")
class CarWeaponDamageApplyShotTest {

	private final UUID           cartId  = UUID.randomUUID();
	private final Player         shooter = mock(Player.class);
	private final CarDamageState state   = new CarDamageState();

	private CarService              cars;
	private CarWeaponDamageListener listener;

	@BeforeEach
	void setUp() {
		cars = mock(CarService.class);
		when(cars.getVehicleRegistry()).thenReturn(new VehicleRegistry());
		Car car = Car.builder().carId("car").displayName("Car").itemMaterial(Material.MINECART).lore(List.of())
		             .maxDurability(500).build();
		when(cars.getParkedVehicle(cartId)).thenReturn(new ParkedVehicle(mock(VehicleEntity.class), car,
		                                                                 UUID.randomUUID(), 0, 0, 500, null));
		when(shooter.getUniqueId()).thenReturn(UUID.randomUUID());
		listener = new CarWeaponDamageListener(cars, state);
	}

	@Test
	@DisplayName("a shot at a parked car damages it by the rounded-up damage")
	void normalShot_damages() {
		listener.applyShot(cartId, shooter, null, 6.2);

		verify(cars).damageParkedCar(cartId, 7);
	}

	@Test
	@DisplayName("a shot Bartizan gives no damage (a Dropoff past the base) does nothing; a fraction still takes 1")
	void zeroDamage_nothing() {
		listener.applyShot(cartId, shooter, null, 0.0);
		verify(cars, never()).damageParkedCar(any(), anyInt());

		listener.applyShot(cartId, shooter, null, 0.4);
		verify(cars).damageParkedCar(cartId, 1);
	}

	@Test
	@DisplayName("a shot at the shooter's own ride does nothing")
	void ownRide_nothing() {
		Minecart ride = mock(Minecart.class);
		when(ride.getUniqueId()).thenReturn(cartId);
		when(shooter.getVehicle()).thenReturn(ride);

		listener.applyShot(cartId, shooter, null, 6.2);

		verify(cars, never()).damageParkedCar(any(), anyInt());
	}

	@Test
	@DisplayName("a right click on a car he may not enter fires the gun, and that shot counts like any other")
	void rightClickOnAStrangersCar_damages() {
		state.markPendingRightClickInteract(shooter.getUniqueId());

		listener.applyShot(cartId, shooter, null, 6.2);

		verify(cars).damageParkedCar(cartId, 7);
	}

	@Test
	@DisplayName("the click that got somebody in fires nothing: his weapon is refused for as long as one click can fire it")
	void enteringShot_cancelled() {
		state.markEntering(shooter.getUniqueId());
		WeaponShootEvent shot = new WeaponShootEvent(mock(GunWeapon.class), shooter);
		listener.onWeaponShoot(shot);
		assertTrue(shot.isCancelled());
		assertFalse(state.hasShot(shooter.getUniqueId()));

		try (BukkitStatics ignored = BukkitStatics.install()) {
			state.removeEntering(shooter.getUniqueId());
			WeaponShootEvent next = new WeaponShootEvent(mock(GunWeapon.class), shooter);
			listener.onWeaponShoot(next);
			assertFalse(next.isCancelled());
			assertTrue(state.hasShot(shooter.getUniqueId()));
		}
	}

	@Test
	@DisplayName("one melee swing is five rays: a car they all meet is struck once, every pellet of a gun counts")
	void meleeSwing_strikesOnce() {
		try (BukkitStatics ignored = BukkitStatics.install()) {
			MeleeWeapon bat = mock(MeleeWeapon.class);
			for (int ray = 0; ray < 5; ray++) listener.applyShot(cartId, shooter, bat, 6);
			verify(cars, times(1)).damageParkedCar(cartId, 6);

			GunWeapon gun = mock(GunWeapon.class);
			listener.applyShot(cartId, shooter, gun, 2);
			listener.applyShot(cartId, shooter, gun, 2);
			verify(cars, times(2)).damageParkedCar(cartId, 2);
		}
	}

	@Test
	@DisplayName("a melee swing publishes CarDamageEvent once, and a listener that cancels it stops the damage")
	void meleeSwing_cancellable() {
		try (BukkitStatics bukkit = BukkitStatics.install()) {
			List<CarDamageEvent> published = new ArrayList<>();
			doAnswer(call -> {
				CarDamageEvent event = call.getArgument(0);
				event.setCancelled(true);
				published.add(event);
				return null;
			}).when(bukkit.pluginManager()).callEvent(any(CarDamageEvent.class));

			MeleeWeapon bat = mock(MeleeWeapon.class);
			for (int ray = 0; ray < 5; ray++) listener.applyShot(cartId, shooter, bat, 6);

			assertEquals(1, published.size());
			assertEquals(6.0, published.get(0).getDamage());
			assertSame(shooter, published.get(0).getDamager());
			verify(cars, never()).damageParkedCar(any(), anyInt());

			// a bullet is weapon damage, which publishes none
			listener.applyShot(cartId, shooter, mock(GunWeapon.class), 2);
			assertEquals(1, published.size());
		}
	}

	@Test
	@DisplayName("a UUID that is no car does nothing")
	void notACar_nothing() {
		listener.applyShot(UUID.randomUUID(), shooter, null, 6.2);

		verify(cars, never()).damageParkedCar(any(), anyInt());
	}
}
