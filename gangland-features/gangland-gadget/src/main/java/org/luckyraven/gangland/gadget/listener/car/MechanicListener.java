package org.luckyraven.gangland.gadget.listener.car;

import lombok.RequiredArgsConstructor;
import net.citizensnpcs.api.event.NPCRightClickEvent;
import net.citizensnpcs.api.event.NPCSpawnEvent;
import org.bukkit.entity.Entity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.luckyraven.gangland.gadget.car.garage.Garage;
import org.luckyraven.gangland.gadget.car.garage.GarageMenu;
import org.luckyraven.gangland.gadget.car.garage.GarageRegistry;
import org.luckyraven.gangland.npc.GanglandNpcMetadata;
import org.luckyraven.keystone.bean.listener.ListenerHandler;

/**
 * The garage mechanic: a right click opens his garage's menu, and each body Citizens gives him is invulnerable and
 * stays where it stands.
 *
 * <p>{@code condition = "isCitizensAvailable"}: the handlers' parameters are Citizens events, so scanning this class on
 * a server without Citizens would throw {@code NoClassDefFoundError}.
 *
 * @since 0.24.0
 */
@ListenerHandler(condition = "isCitizensAvailable")
@RequiredArgsConstructor
public class MechanicListener implements Listener {

	private final GarageRegistry garages;
	private final GarageMenu     menu;

	@EventHandler
	public void onRightClick(NPCRightClickEvent event) {
		Object id = event.getNPC().data().get(GanglandNpcMetadata.MECHANIC_ID);
		if (!(id instanceof Integer garageId)) return;

		Garage garage = garages.get(garageId);
		if (garage != null) menu.open(event.getClicker(), garage);
	}

	/** Also after his chunk was unloaded and loaded again. */
	@EventHandler
	public void onSpawn(NPCSpawnEvent event) {
		if (!event.getNPC().data().has(GanglandNpcMetadata.MECHANIC_ID)) return;

		Entity body = event.getNPC().getEntity();
		body.setInvulnerable(true);
		body.setGravity(false);
	}

}
