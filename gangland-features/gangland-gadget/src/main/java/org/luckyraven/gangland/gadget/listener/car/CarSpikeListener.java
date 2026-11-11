package org.luckyraven.gangland.gadget.listener.car;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.luckyraven.gangland.events.vehicle.CarSpikedEvent;
import org.luckyraven.gangland.gadget.car.CarService;
import org.luckyraven.gangland.gadget.car.message.TyreMessages;

/**
 * Makes a car limp when it crosses a spike strip ({@link CarSpikedEvent}). Not yet annotated for scanning: the
 * green chunk adds {@code @ListenerHandler} + {@code @AutowireTarget}.
 */
public class CarSpikeListener implements Listener {

	public CarSpikeListener(CarService carService, TyreMessages messages) {
	}

	@EventHandler
	public void onCarSpiked(CarSpikedEvent event) {
		throw new UnsupportedOperationException("TDD stub");
	}

}
