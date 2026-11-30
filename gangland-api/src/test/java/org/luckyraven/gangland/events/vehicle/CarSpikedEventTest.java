package org.luckyraven.gangland.events.vehicle;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;

class CarSpikedEventTest {

	@Test
	@DisplayName("carriesValues: getters return the constructor values; handler list is non-null and shared")
	void carriesValues() {
		Player   driver  = mock(Player.class);
		Entity   vehicle = mock(Entity.class);
		Location at      = new Location(null, 1, 64, 2);

		CarSpikedEvent event = new CarSpikedEvent(driver, vehicle, at, 0.5, 50);

		assertSame(driver, event.getDriver());
		assertSame(vehicle, event.getVehicle());
		assertEquals(0.5, event.getSpeedMultiplier(), 1.0E-9);
		assertEquals(50, event.getDurabilityCost());
		assertEquals(1, event.getAt().getX(), 1.0E-9);
		assertNotNull(CarSpikedEvent.getHandlerList());
		assertSame(CarSpikedEvent.getHandlerList(), event.getHandlers());
	}

	@Test
	@DisplayName("locationIsCloned: mutating the passed or the returned Location does not change the event")
	void locationIsCloned() {
		Location       at    = new Location(null, 1, 64, 2);
		CarSpikedEvent event = new CarSpikedEvent(mock(Player.class), mock(Entity.class), at, 0.5, 50);

		at.setX(999);
		Location handed = event.getAt();
		handed.setX(777);

		assertNotSame(handed, event.getAt());
		assertEquals(1, event.getAt().getX(), 1.0E-9);
	}

	@Test
	@DisplayName("is synchronous and not cancellable; its handler list is distinct from the other vehicle events")
	void syncNotCancellableOwnHandlerList() {
		CarSpikedEvent event = new CarSpikedEvent(mock(Player.class), mock(Entity.class), new Location(null, 0, 0, 0),
		                                          0.5, 1);

		assertFalse(event.isAsynchronous());
		assertEquals(1, event.getDurabilityCost());
		assertFalse(Cancellable.class.isAssignableFrom(CarSpikedEvent.class));
		assertNotSame(CarMoveEvent.getHandlerList(), CarSpikedEvent.getHandlerList());
		assertNotSame(CarDamageEvent.getHandlerList(), CarSpikedEvent.getHandlerList());
	}
}
