package org.luckyraven.gangland.gadget.listener.car;

import org.bukkit.entity.Minecart;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerQuitEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.gadget.car.CarService;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleRegistry;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleSession;
import org.luckyraven.gangland.gadget.car.vehicle.entity.VehicleEntity;

import java.util.UUID;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("CarQuitListener - a driver who quits")
class CarQuitListenerTest {

	@Test
	@DisplayName("quit_parksWithoutEjecting: parkCar empties the cart after the model got off; an eject here would throw its parts off")
	void quit_parksWithoutEjecting() {
		UUID     cartId = UUID.randomUUID();
		UUID     driver = UUID.randomUUID();
		Minecart cart   = mock(Minecart.class);
		Player   player = mock(Player.class);
		when(player.getUniqueId()).thenReturn(driver);

		VehicleEntity entity = mock(VehicleEntity.class);
		when(entity.getEntityUUID()).thenReturn(cartId);
		when(entity.getBukkitEntity()).thenReturn(cart);
		VehicleSession session = mock(VehicleSession.class);
		when(session.getEntity()).thenReturn(entity);
		when(session.getDriverUUID()).thenReturn(driver);
		VehicleRegistry registry = new VehicleRegistry();
		registry.register(session);
		CarService cars = mock(CarService.class);
		when(cars.getVehicleRegistry()).thenReturn(registry);

		new CarQuitListener(cars).onQuit(new PlayerQuitEvent(player, ""));

		verify(cars).parkCar(cartId);
		verify(cart, never()).eject();
	}
}
