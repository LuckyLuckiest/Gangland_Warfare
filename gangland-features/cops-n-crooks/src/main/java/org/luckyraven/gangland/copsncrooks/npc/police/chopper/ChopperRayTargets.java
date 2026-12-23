package org.luckyraven.gangland.copsncrooks.npc.police.chopper;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.ServicesManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.bartizan.api.event.WeaponRayTargetHitEvent;
import org.luckyraven.bartizan.api.raytrace.RayTarget;
import org.luckyraven.bartizan.api.raytrace.RayTargetProvider;
import org.luckyraven.bartizan.api.raytrace.RaytraceRequest;
import org.luckyraven.bartizan.api.weapon.WeaponType;
import org.luckyraven.keystone.npc.NpcSupport;

import java.util.Optional;
import java.util.UUID;

/**
 * Lets Bartizan's bullet steps find the police chopper, including a model's zones (the tail boom, the rotor), so a shot
 * ends on the chopper where it hits. The only class that names a Bartizan 0.6.3 type: the module registers it only when
 * {@code RayTargetProvider} resolves. Bartizan does the block check; this class does none.
 *
 * @since 0.24.0
 */
public final class ChopperRayTargets implements RayTargetProvider, Listener {

	/** The handle of a chopper target: which body the bullet reached. */
	public record ChopperTarget(UUID bodyId) {

	}

	private final ChopperController controller;

	public ChopperRayTargets(ChopperController controller) {
		this.controller = controller;
	}

	/**
	 * Builds the provider and hands its registration to {@code controller}, so it follows that bean's lifecycle. Called
	 * only once {@code RayTargetProvider} resolved.
	 */
	public static void install(JavaPlugin plugin, ChopperController controller) {
		ChopperRayTargets targets = new ChopperRayTargets(controller);
		controller.setRayTargets(() -> targets.register(plugin, Bukkit.getServicesManager()),
		                         () -> targets.unregister(Bukkit.getServicesManager()));
	}

	/** Registers the provider and the listener, and tells the controller its look-ray hits are no longer needed. */
	public void register(JavaPlugin plugin, ServicesManager services) {
		services.register(RayTargetProvider.class, this, plugin, ServicePriority.Normal);
		Bukkit.getPluginManager().registerEvents(this, plugin);
		controller.setRayTargetsRegistered(true);
	}

	public void unregister(ServicesManager services) {
		services.unregister(RayTargetProvider.class, this);
		HandlerList.unregisterAll(this);
		controller.setRayTargetsRegistered(false);
	}

	@Override
	public @Nullable RayTarget trace(RaytraceRequest request, Location origin, Vector direction, double max) {
		if (!(request.getShooter() instanceof Player shooter) || NpcSupport.isNpc(shooter)) {
			return null;
		}
		if (request.getWeapon() == null || request.getWeapon().getCategory() != WeaponType.GUN) {
			return null;
		}

		Optional<ChopperController.ChopperHit> hit = controller.rayHit(origin, direction, max);
		return hit.map(h -> new RayTarget(new ChopperTarget(h.bodyId()), h.distance())).orElse(null);
	}

	@EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
	public void onTargetHit(WeaponRayTargetHitEvent event) {
		if (!(event.getTarget().handle() instanceof ChopperTarget target) || !(event.getShooter() instanceof Player shooter)
		    || NpcSupport.isNpc(shooter)) {
			return;
		}

		// one event per ray: every bullet and pellet deals its own damage, which already carries the gun's distance drop
		controller.onHit(shooter, target.bodyId(), event.getDamage());
	}
}
