package org.luckyraven.gangland.gadget.car.garage;

import lombok.CustomLog;
import lombok.RequiredArgsConstructor;
import org.bukkit.entity.Player;
import org.luckyraven.gangland.gadget.car.message.GarageMessages;

/**
 * What a mechanic offers.
 *
 * @since 0.24.0
 */
@CustomLog
@RequiredArgsConstructor
public final class GarageMenu {

	private final GarageMessages messages;

	/** Opens the menu of {@code garage} for {@code player}. */
	public void open(Player player, Garage garage) {
		log.debug("CAR_EVENT garage open {} garage={}", player.getName(), garage.name());
		player.sendMessage(messages.parkInside());
	}

}
