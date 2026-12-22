package org.luckyraven.gangland.gadget.car.garage;

import lombok.CustomLog;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.gadget.config.GadgetPhysicsConfig;
import org.luckyraven.keystone.bean.BeanLifecycle;
import org.luckyraven.keystone.diagnostics.Diagnostics;
import org.luckyraven.keystone.diagnostics.Fault;
import org.luckyraven.keystone.npc.NpcSupport;
import org.luckyraven.keystone.util.ChatUtil;

import java.util.HashMap;
import java.util.Map;

/**
 * The mechanic NPCs: one per garage with a mechanic's spot, spawned after a start and a reload and taken away at a
 * shutdown, a reload and the removal of the garage. Without Citizens nobody is spawned and the rows stay.
 *
 * @since 0.24.0
 */
@CustomLog
public final class GarageMechanics implements BeanLifecycle {

	/** As for the bankers: Citizens is ready and the worlds are loaded by then. */
	private static final long SPAWN_DELAY_TICKS = 40L;

	private final JavaPlugin          plugin;
	private final GarageRegistry      garages;
	private final GadgetPhysicsConfig settings;

	private final Map<Integer, MechanicNpc> standing = new HashMap<>();
	private       boolean                   missingCitizensReported;

	public GarageMechanics(JavaPlugin plugin, GarageRegistry garages, GadgetPhysicsConfig settings) {
		this.plugin   = plugin;
		this.garages  = garages;
		this.settings = settings;
	}

	@Override
	public void onInitialize(boolean firstLoad) {
		Bukkit.getScheduler().runTaskLater(plugin, this::spawnAll, SPAWN_DELAY_TICKS);
	}

	@Override
	public void onPreClear() {
		removeAll();
	}

	@Override
	public void onShutdown() {
		removeAll();
	}

	/** Puts the garage's mechanic on his spot, a standing one first taken away; {@code false} without Citizens. */
	public boolean place(Garage garage) {
		remove(garage);

		Location spot = garage.mechanicLocation();
		if (spot == null || !NpcSupport.available()) return false;

		MechanicNpc mechanic = MechanicNpc.spawn(garage.id(), ChatUtil.color(settings.getGarageMechanicName()), spot);
		if (mechanic == null) return false;
		standing.put(garage.id(), mechanic);
		log.debug("CAR_EVENT mechanic spawn garage={} at={},{},{} yaw={}", garage.name(), spot.getX(), spot.getY(),
		          spot.getZ(), spot.getYaw());
		return true;
	}

	public void remove(Garage garage) {
		MechanicNpc mechanic = standing.remove(garage.id());
		if (mechanic != null) destroy(garage.id(), mechanic);
	}

	private void spawnAll() {
		for (Garage garage : garages.all()) {
			if (garage.mechanic() == null || standing.containsKey(garage.id())) continue;
			if (!NpcSupport.available()) {
				reportMissingCitizens();
				return;
			}
			place(garage);
		}
	}

	private void reportMissingCitizens() {
		if (missingCitizensReported) return;
		missingCitizensReported = true;
		Diagnostics.active()
		           .report(Fault.dependency(NpcSupport.FAULT_CITIZENS_MISSING,
		                                    "Citizens is not installed or not enabled - garage mechanics will not spawn.")
		                        .build());
	}

	private void removeAll() {
		standing.forEach(this::destroy);
		standing.clear();
	}

	private void destroy(int garageId, MechanicNpc mechanic) {
		try {
			mechanic.destroy();
			log.debug("CAR_EVENT mechanic remove garage_id={}", garageId);
		} catch (RuntimeException exception) {
			log.warn("Failed to remove the mechanic of garage {}: {}", garageId, exception.getMessage());
		}
	}

}
