package org.luckyraven.gangland.gadget.listener.car;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.ServicesManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.ScoreboardManager;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.bartizan.api.combat.CombatEligibility;
import org.luckyraven.bartizan.api.event.WeaponRayTargetHitEvent;
import org.luckyraven.bartizan.api.raytrace.RayTarget;
import org.luckyraven.bartizan.api.raytrace.RayTargetProvider;
import org.luckyraven.bartizan.api.raytrace.RaytraceRequest;
import org.luckyraven.bartizan.api.weapon.GunWeapon;
import org.luckyraven.bartizan.api.weapon.WeaponType;
import org.luckyraven.gangland.gadget.car.CarModels;
import org.luckyraven.gangland.gadget.car.CarService;
import org.luckyraven.gangland.gadget.car.ParkedCar;
import org.luckyraven.gangland.gadget.car.vehicle.ParkedVehicle;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleSession;
import org.luckyraven.gangland.gadget.config.GadgetPhysicsConfig;
import org.luckyraven.keystone.sound.SoundEffect;

import java.util.UUID;

/**
 * Answers Bartizan's bullets for drawn cars: a bullet that meets a model zone stops on the car. A gun hit on a tyre
 * damages that tyre, and the last of {@code Shots_To_Burst}, or {@code Leak_Seconds}, hides it and makes the car flat; every other hit is damage through {@link CarWeaponDamageListener#applyShot}.
 * The only gadget class that names a Bartizan 0.6.3 type: the gadget config installs it only when
 * {@code RayTargetProvider} resolves. Bartizan does the block check, the range, spread and pellets; this class does
 * none of that.
 *
 * @since 0.24.0
 */
public final class CarRayTargets implements RayTargetProvider, Listener {

	/** The handle of a car target: which cart and which zone the bullet reached. */
	public record CarTarget(UUID cart, String zone) {

	}

	private final CarService              cars;
	private final CarModels               models;
	private final CarWeaponDamageListener damage;
	private final GadgetPhysicsConfig     settings;

	public CarRayTargets(CarService cars, CarModels models, CarWeaponDamageListener damage, GadgetPhysicsConfig settings) {
		this.cars     = cars;
		this.models   = models;
		this.damage   = damage;
		this.settings = settings;
	}

	/**
	 * Builds the provider and hands its registration to {@code models}, so it follows that bean's lifecycle. Called only
	 * once {@code RayTargetProvider} resolved.
	 */
	public static void install(JavaPlugin plugin, CarService cars, CarModels models,
	                           CarWeaponDamageListener damage, GadgetPhysicsConfig settings) {
		CarRayTargets targets = new CarRayTargets(cars, models, damage, settings);
		models.setRayTargets(() -> targets.register(plugin, Bukkit.getServicesManager()),
		                     () -> targets.unregister(Bukkit.getServicesManager()));
		models.setLeaks(settings::getCarTyreLeakSeconds, targets::leak);
	}

	public void register(JavaPlugin plugin, ServicesManager services) {
		services.register(RayTargetProvider.class, this, plugin, ServicePriority.Normal);
		Bukkit.getPluginManager().registerEvents(this, plugin);
	}

	public void unregister(ServicesManager services) {
		services.unregister(RayTargetProvider.class, this);
		HandlerList.unregisterAll(this);
	}

	@Override
	public @Nullable RayTarget trace(RaytraceRequest request, Location origin, Vector direction, double max) {
		LivingEntity shooter = request.getShooter();
		Entity       ride    = shooter == null ? null : shooter.getVehicle();
		return models.zoneHit(origin, direction, max, ride == null ? null : ride.getUniqueId(), request.getOrigin(),
		                      rider -> hittable(rider, shooter, request))
		             .map(hit -> new RayTarget(new CarTarget(hit.cart(), hit.zone()), hit.distance()))
		             .orElse(null);
	}

	/**
	 * Whether Bartizan would hit this rider with this shot, as far as its API shows its target rules; only then does the
	 * car body let the shot through to the rider. A gun with Ignore_Teams spares a rider on the shooter's
	 * main-scoreboard team, the same check Bartizan's DamageRules runs, so that rider stops the shot on the body.
	 */
	private static boolean hittable(Entity rider, @Nullable LivingEntity shooter, RaytraceRequest request) {
		if (rider == shooter || rider instanceof ItemFrame || rider instanceof ArmorStand) return false;
		if (rider instanceof LivingEntity && request.getWeapon() instanceof GunWeapon gun &&
		    gun.getDamageData().isIgnoreTeams() && sameTeam(shooter, rider)) {
			return false;
		}
		if (rider instanceof Player player && !CombatEligibility.resolve().canBeHit(player)) return false;
		return request.getEntityFilter().test(rider);
	}

	private static boolean sameTeam(@Nullable LivingEntity shooter, Entity rider) {
		ScoreboardManager manager = Bukkit.getScoreboardManager();
		if (shooter == null || manager == null) return false;

		Scoreboard board = manager.getMainScoreboard();
		Team       team  = board.getEntryTeam(entryName(shooter));
		return team != null && team.equals(board.getEntryTeam(entryName(rider)));
	}

	private static String entryName(Entity entity) {
		return entity instanceof Player player ? player.getName() : entity.getUniqueId().toString();
	}

	@EventHandler(ignoreCancelled = true)
	public void onTargetHit(WeaponRayTargetHitEvent event) {
		if (event.isCancelled() || !(event.getTarget().handle() instanceof CarTarget target)) return;
		// a hit Bartizan gives no damage (a Dropoff past its base) neither punctures nor damages, as on the helicopter
		if (!(event.getDamage() > 0)) return;

		boolean gun = event.getWeapon() != null && event.getWeapon().getCategory() == WeaponType.GUN;
		// another pellet or bullet of a shot that already counted on the tyre damages the car, as every other hit does
		if (gun && models.isTyre(target.cart(), target.zone()) &&
		    !models.sameShot(target.cart(), target.zone(), settings.getCarTyreShotGapTicks())) {
			if (models.wearTyre(target.cart(), target.zone(), settings.getCarTyreShotsToBurst())) {
				play(settings.getCarTyreDamagedSound(), event);
				return;
			}
			if (models.puncture(target.cart(), target.zone())) {
				flatten(target.cart());
				play(settings.getCarTyreBurstSound(), event);
				return;
			}
		}
		damage.applyShot(target.cart(), event.getShooter(), event.getWeapon(), event.getDamage());
	}

	/** A damaged tyre has lost its air: as the shot that bursts it. */
	void leak(UUID cart, String tyre) {
		if (!models.puncture(cart, tyre)) return;
		flatten(cart);
		SoundEffect sound = settings.getCarTyreBurstSound();
		Entity      car   = models.cartOf(cart);
		if (sound != null && car != null) sound.playAtLocation(car.getLocation());
	}

	private static void play(@Nullable SoundEffect sound, WeaponRayTargetHitEvent event) {
		if (sound != null) sound.playAtLocation(event.getImpactPoint());
	}

	/** As a spike strip, without its durability cost; a shot never speeds up a car that is already slower. */
	private void flatten(UUID cart) {
		VehicleSession session = cars.getVehicleRegistry().getByEntity(cart);
		if (session != null) {
			session.setSpeedMultiplier(Math.min(session.getCar().getFlatTyreSpeed(), session.getSpeedMultiplier()));
			session.setFlat(true);
			return;
		}

		ParkedVehicle parked = cars.getParkedVehicle(cart);
		if (parked == null) return;
		ParkedCar record  = cars.getParkedCarRecords().get(cart);
		double    current = record == null ? parked.getTyreMultiplier() : record.getTyreMultiplier();
		cars.markFlat(parked.getEntity().getBukkitEntity(), Math.min(parked.getCar().getFlatTyreSpeed(), current));
	}
}
