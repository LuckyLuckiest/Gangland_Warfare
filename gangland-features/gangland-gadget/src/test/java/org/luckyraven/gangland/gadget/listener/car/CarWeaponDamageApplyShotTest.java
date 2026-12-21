package org.luckyraven.gangland.gadget.listener.car;

import org.bukkit.Material;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.gadget.car.Car;
import org.luckyraven.gangland.gadget.car.CarService;
import org.luckyraven.gangland.gadget.car.vehicle.ParkedVehicle;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleRegistry;
import org.luckyraven.gangland.gadget.car.vehicle.entity.VehicleEntity;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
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
	@DisplayName("a shooter mid right-click into a car does nothing")
	void pendingRightClick_nothing() {
		state.markPendingRightClickInteract(shooter.getUniqueId());

		listener.applyShot(cartId, shooter, null, 6.2);

		verify(cars, never()).damageParkedCar(any(), anyInt());
	}

	@Test
	@DisplayName("a UUID that is no car does nothing")
	void notACar_nothing() {
		listener.applyShot(UUID.randomUUID(), shooter, null, 6.2);

		verify(cars, never()).damageParkedCar(any(), anyInt());
	}
}
