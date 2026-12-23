package org.luckyraven.gangland.gadget.listener.car;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.ScoreboardManager;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.bartizan.api.event.WeaponRayTargetHitEvent;
import org.luckyraven.bartizan.api.raytrace.RayTarget;
import org.luckyraven.bartizan.api.raytrace.RaytraceRequest;
import org.luckyraven.bartizan.api.weapon.GunWeapon;
import org.luckyraven.bartizan.api.weapon.Weapon;
import org.luckyraven.bartizan.api.weapon.WeaponType;
import org.luckyraven.bartizan.api.weapon.dto.DamageData;
import org.luckyraven.gangland.gadget.car.Car;
import org.luckyraven.gangland.gadget.car.CarModels;
import org.luckyraven.gangland.gadget.car.CarService;
import org.luckyraven.gangland.gadget.car.ParkedCar;
import org.luckyraven.gangland.gadget.car.vehicle.ParkedVehicle;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleRegistry;
import org.luckyraven.gangland.gadget.car.vehicle.VehicleSession;
import org.luckyraven.gangland.gadget.car.vehicle.entity.VehicleEntity;
import org.luckyraven.gangland.gadget.config.GadgetPhysicsConfig;
import org.luckyraven.keystone.sound.SoundEffect;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.mockito.ArgumentCaptor;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Task 13: Bartizan's bullets find a drawn car's zones; a gun hit on a tyre punctures it and makes the car flat, every
 * other hit is damage through {@link CarWeaponDamageListener#applyShot}.
 */
@DisplayName("CarRayTargets - bullets on car models")
class CarRayTargetsTest {

	private final VehicleRegistry          registry = new VehicleRegistry();
	private final Map<UUID, ParkedCar>     records  = new HashMap<>();
	private final UUID                     cartId   = UUID.randomUUID();
	private final Minecart                 cart     = mock(Minecart.class);
	private final Player                   shooter  = mock(Player.class);

	private CarService                cars;
	private CarModels                 models;
	private CarWeaponDamageListener   damage;
	private CarRayTargets             targets;
	private GadgetPhysicsConfig       settings;
	private SoundEffect               damagedSound;
	private SoundEffect               burstSound;

	@BeforeEach
	void setUp() {
		cars   = mock(CarService.class);
		models = mock(CarModels.class);
		damage = mock(CarWeaponDamageListener.class);
		when(cars.getVehicleRegistry()).thenReturn(registry);
		when(cars.getParkedCarRecords()).thenReturn(records);
		when(cart.getUniqueId()).thenReturn(cartId);
		when(models.isTyre(cartId, "Front_Tyre_Left")).thenReturn(true);
		when(models.puncture(cartId, "Front_Tyre_Left")).thenReturn(true);
		settings     = mock(GadgetPhysicsConfig.class);
		damagedSound = mock(SoundEffect.class);
		burstSound   = mock(SoundEffect.class);
		when(settings.getCarTyreShotsToBurst()).thenReturn(2);
		when(settings.getCarTyreDamagedSound()).thenReturn(damagedSound);
		when(settings.getCarTyreBurstSound()).thenReturn(burstSound);
		targets = new CarRayTargets(cars, models, damage, settings);
	}

	private static Car car() {
		return Car.builder().carId("sports_car").displayName("Car").itemMaterial(Material.MINECART).lore(List.of())
		          .maxDurability(500).model("sports_car").build();
	}

	private static Weapon weapon(WeaponType type) {
		Weapon weapon = mock(Weapon.class);
		when(weapon.getCategory()).thenReturn(type);
		return weapon;
	}

	private WeaponRayTargetHitEvent hit(WeaponType type, String zone) {
		return new WeaponRayTargetHitEvent(weapon(type), shooter, new RayTarget(new CarRayTargets.CarTarget(cartId,
		                                                                                                     zone), 3),
		                                   new Location(mock(World.class), 0, 0, 0), 7.5);
	}

	private VehicleSession driven(double multiplier) {
		VehicleEntity  entity  = mock(VehicleEntity.class);
		VehicleSession session = mock(VehicleSession.class);
		when(entity.getEntityUUID()).thenReturn(cartId);
		when(session.getEntity()).thenReturn(entity);
		when(session.getDriverUUID()).thenReturn(UUID.randomUUID());
		when(session.getCar()).thenReturn(car());
		when(session.getSpeedMultiplier()).thenReturn(multiplier);
		registry.register(session);
		return session;
	}

	private void parked(double multiplier) {
		VehicleEntity entity = mock(VehicleEntity.class);
		when(entity.getBukkitEntity()).thenReturn(cart);
		when(cars.getParkedVehicle(cartId)).thenReturn(new ParkedVehicle(entity, car(), UUID.randomUUID(), 0, 0, 500,
		                                                                 null));
		ParkedCar record = new ParkedCar("db", "sports_car", "world", 0, 0, 0, 0f, 0, 0, 500, null, null);
		record.setTyreMultiplier(multiplier);
		records.put(cartId, record);
	}

	@Test
	@DisplayName("trace: passes the shooter's own cart as except and wraps the hit")
	void trace_wrapsTheHit() {
		Location        origin    = new Location(mock(World.class), 0, 0, 0);
		Vector          direction = new Vector(1, 0, 0);
		RaytraceRequest request   = mock(RaytraceRequest.class);
		UUID            own       = UUID.randomUUID();
		Minecart        ownCart   = mock(Minecart.class);
		when(ownCart.getUniqueId()).thenReturn(own);
		when(shooter.getVehicle()).thenReturn(ownCart);
		when(request.getShooter()).thenReturn(shooter);
		when(models.zoneHit(eq(origin), eq(direction), eq(40.0), eq(own), any(), any()))
				.thenReturn(Optional.of(new CarModels.ZoneHit(cartId, "Body", 6.5)));

		RayTarget target = targets.trace(request, origin, direction, 40);

		assertEquals(new CarRayTargets.CarTarget(cartId, "Body"), target.handle());
		assertEquals(6.5, target.distance(), 1e-9);
	}

	@Test
	@DisplayName("trace: no zone hit gives null")
	void trace_noHit() {
		RaytraceRequest request = mock(RaytraceRequest.class);
		when(request.getShooter()).thenReturn(shooter);
		when(models.zoneHit(any(), any(), anyDouble(), any(), any(), any())).thenReturn(Optional.empty());

		assertNull(targets.trace(request, new Location(mock(World.class), 0, 0, 0), new Vector(1, 0, 0), 40));
	}

	@Test
	@DisplayName("trace_riderRule: the shot's origin goes along; only a rider Bartizan would hit lets Body through "
				 + "(GC-5, GC-6)")
	void trace_riderRule() {
		try (BukkitStatics ignored = BukkitStatics.install()) {
			Location        origin    = new Location(mock(World.class), 0, 0, 0);
			Location        eye       = new Location(mock(World.class), 0, 1.6, 0);
			Vector          direction = new Vector(1, 0, 0);
			RaytraceRequest request   = mock(RaytraceRequest.class);
			Zombie          filtered  = mock(Zombie.class);
			when(request.getShooter()).thenReturn(shooter);
			when(request.getOrigin()).thenReturn(eye);
			when(request.getEntityFilter()).thenReturn(entity -> entity != filtered);

			targets.trace(request, origin, direction, 40);

			@SuppressWarnings("unchecked")
			ArgumentCaptor<Predicate<Entity>> rule = ArgumentCaptor.forClass(Predicate.class);
			verify(models).zoneHit(eq(origin), eq(direction), eq(40.0), isNull(), eq(eye), rule.capture());
			Predicate<Entity> hittable = rule.getValue();

			assertTrue(hittable.test(mock(Zombie.class)));
			assertTrue(hittable.test(mock(Player.class)));
			assertFalse(hittable.test(filtered), "the request's entity filter");
			assertFalse(hittable.test(shooter), "the shooter himself");
			assertFalse(hittable.test(mock(ArmorStand.class)));
			Player downed = mock(Player.class);
			when(downed.isDead()).thenReturn(true);
			assertFalse(hittable.test(downed), "a player CombatEligibility rules out");

			GunWeapon  teamGun = mock(GunWeapon.class);
			DamageData data    = mock(DamageData.class);
			when(teamGun.getDamageData()).thenReturn(data);
			when(request.getWeapon()).thenReturn(teamGun);
			assertTrue(hittable.test(mock(Zombie.class)));
			when(data.isIgnoreTeams()).thenReturn(true);

			// Ignore_Teams spares only a rider on the shooter's main-scoreboard team, as Bartizan's DamageRules does
			ScoreboardManager manager = mock(ScoreboardManager.class);
			Scoreboard        board   = mock(Scoreboard.class);
			Team              own     = mock(Team.class);
			Team              enemy   = mock(Team.class);
			ignored.statics().when(Bukkit::getScoreboardManager).thenReturn(manager);
			when(manager.getMainScoreboard()).thenReturn(board);
			when(shooter.getName()).thenReturn("Shooter");
			when(board.getEntryTeam("Shooter")).thenReturn(own);
			Zombie mate  = mock(Zombie.class);
			Zombie other = mock(Zombie.class);
			Player rival = mock(Player.class);
			when(mate.getUniqueId()).thenReturn(UUID.randomUUID());
			when(other.getUniqueId()).thenReturn(UUID.randomUUID());
			when(rival.getName()).thenReturn("Rival");
			when(board.getEntryTeam(mate.getUniqueId().toString())).thenReturn(own);
			when(board.getEntryTeam(other.getUniqueId().toString())).thenReturn(enemy);
			when(board.getEntryTeam("Rival")).thenReturn(enemy);
			assertFalse(hittable.test(mate), "a rider on the shooter's team: the body");
			assertTrue(hittable.test(other), "a rider on another team stays hittable");
			assertTrue(hittable.test(rival), "a player on another team stays hittable");
			Zombie loner = mock(Zombie.class);
			when(loner.getUniqueId()).thenReturn(UUID.randomUUID());
			assertTrue(hittable.test(loner), "a rider on no team stays hittable");
		}
	}

	@Test
	@DisplayName("gunOnTyre_drivenCar: punctures and flattens at the car's Flat_Tyre_Speed, no durability")
	void gunOnTyre_drivenCar() {
		VehicleSession session = driven(1.0);

		targets.onTargetHit(hit(WeaponType.GUN, "Front_Tyre_Left"));

		verify(models).puncture(cartId, "Front_Tyre_Left");
		verify(session).setSpeedMultiplier(0.5);
		verify(session).setFlat(true);
		verify(damage, never()).applyShot(any(), any(), any(), anyDouble());
	}

	@Test
	@DisplayName("gunOnTyre_spikedDrivenCar: a car already at 0.3 stays at 0.3")
	void gunOnTyre_spikedDrivenCar() {
		VehicleSession session = driven(0.3);

		targets.onTargetHit(hit(WeaponType.GUN, "Front_Tyre_Left"));

		verify(session).setSpeedMultiplier(0.3);
		verify(session).setFlat(true);
	}

	@Test
	@DisplayName("gunOnTyre_parkedCar: markFlat at 0.5 on a fresh car, 0.3 on a spiked one")
	void gunOnTyre_parkedCar() {
		parked(1.0);
		targets.onTargetHit(hit(WeaponType.GUN, "Front_Tyre_Left"));
		verify(cars).markFlat(cart, 0.5);

		parked(0.3);
		targets.onTargetHit(hit(WeaponType.GUN, "Front_Tyre_Left"));
		verify(cars).markFlat(cart, 0.3);
		verify(damage, never()).applyShot(any(), any(), any(), anyDouble());
		verify(cars, never()).damageParkedCar(any(), org.mockito.ArgumentMatchers.anyInt());
	}

	@Test
	@DisplayName("gunOnTyre_holds: a hit that does not burst plays Damaged_Sound at the impact; no flat, no durability")
	void gunOnTyre_holds() {
		VehicleSession session = driven(1.0);
		when(models.wearTyre(cartId, "Front_Tyre_Left", 2)).thenReturn(true);
		WeaponRayTargetHitEvent event = hit(WeaponType.GUN, "Front_Tyre_Left");

		targets.onTargetHit(event);

		verify(damagedSound).playAtLocation(event.getImpactPoint());
		verifyNoInteractions(burstSound, damage);
		verify(models, never()).puncture(any(), anyString());
		verify(session, never()).setFlat(anyBoolean());
	}

	@Test
	@DisplayName("gunOnTyre_bursts: the last hit plays Burst_Sound at the impact, once; an empty sound is silent")
	void gunOnTyre_bursts() {
		VehicleSession session = driven(1.0);
		WeaponRayTargetHitEvent event = hit(WeaponType.GUN, "Front_Tyre_Left");

		targets.onTargetHit(event);

		verify(burstSound).playAtLocation(event.getImpactPoint());
		verifyNoInteractions(damagedSound);

		when(settings.getCarTyreBurstSound()).thenReturn(null);
		targets.onTargetHit(event);
		verify(session, times(2)).setFlat(true);
	}

	@Test
	@DisplayName("leak: a damaged tyre goes flat as if shot, with Burst_Sound at the car; one the car cannot store does nothing")
	void leak() {
		VehicleSession session = driven(1.0);
		Location       at      = new Location(mock(World.class), 1, 2, 3);
		when(models.cartOf(cartId)).thenReturn(cart);
		when(cart.getLocation()).thenReturn(at);

		targets.leak(cartId, "Front_Tyre_Left");
		verify(session).setSpeedMultiplier(0.5);
		verify(session).setFlat(true);
		verify(burstSound).playAtLocation(at);

		targets.leak(cartId, "Rear_Tyre_Left");
		verify(session).setFlat(true);
		verifyNoInteractions(damagedSound, damage);

		when(settings.getCarTyreBurstSound()).thenReturn(null);
		targets.leak(cartId, "Front_Tyre_Left");
		verify(session, times(2)).setFlat(true);
	}

	@Test
	@DisplayName("gunOnTyre_samePellets: another pellet of the same shot does not count on that tyre, it damages the car")
	void gunOnTyre_samePellets() {
		VehicleSession session = driven(1.0);
		when(settings.getCarTyreShotGapTicks()).thenReturn(6);
		when(models.sameShot(cartId, "Front_Tyre_Left", 6)).thenReturn(true);

		WeaponRayTargetHitEvent event = hit(WeaponType.GUN, "Front_Tyre_Left");
		targets.onTargetHit(event);

		verify(models, never()).wearTyre(any(), anyString(), anyInt());
		verify(models, never()).puncture(any(), anyString());
		verify(session, never()).setFlat(anyBoolean());
		verifyNoInteractions(damagedSound, burstSound);
		verify(damage).applyShot(cartId, shooter, event.getWeapon(), event.getDamage());
	}

	@Test
	@DisplayName("gunOnBody: applyShot with the event's damage")
	void gunOnBody() {
		driven(1.0);
		WeaponRayTargetHitEvent event = hit(WeaponType.GUN, "Body");

		targets.onTargetHit(event);

		verify(damage).applyShot(cartId, shooter, event.getWeapon(), 7.5);
		verify(models, never()).puncture(any(), anyString());
	}

	@Test
	@DisplayName("nonGunOnTyre: a melee or explosive hit on a tyre is damage too")
	void nonGunOnTyre() {
		driven(1.0);
		WeaponRayTargetHitEvent event = hit(WeaponType.MELEE, "Front_Tyre_Left");

		targets.onTargetHit(event);

		verify(damage).applyShot(cartId, shooter, event.getWeapon(), 7.5);
		verify(models, never()).puncture(any(), anyString());
	}

	@Test
	@DisplayName("cancelledOrForeign: a cancelled event and a foreign handle do nothing")
	void cancelledOrForeign() {
		driven(1.0);
		WeaponRayTargetHitEvent cancelled = hit(WeaponType.GUN, "Front_Tyre_Left");
		cancelled.setCancelled(true);
		targets.onTargetHit(cancelled);

		targets.onTargetHit(new WeaponRayTargetHitEvent(weapon(WeaponType.GUN), shooter, new RayTarget("other", 1),
		                                                new Location(mock(World.class), 0, 0, 0), 7.5));

		verify(models, never()).puncture(any(), anyString());
		verify(models, never()).isTyre(any(), anyString());
		verifyNoInteractions(damage);
	}

	@Test
	@DisplayName("zeroDamageOnTyre: a gun hit Bartizan gives no damage leaves the tyre whole and deals nothing")
	void zeroDamageOnTyre() {
		VehicleSession session = driven(1.0);

		targets.onTargetHit(new WeaponRayTargetHitEvent(weapon(WeaponType.GUN), shooter, new RayTarget(
				new CarRayTargets.CarTarget(cartId, "Front_Tyre_Left"), 3), new Location(mock(World.class), 0, 0, 0),
		                                                0.0));

		verify(models, never()).puncture(any(), anyString());
		verify(session, never()).setFlat(anyBoolean());
		verify(damage, never()).applyShot(any(), any(), any(), anyDouble());
	}

	@Test
	@DisplayName("punctureRefused: a tyre the car cannot store is damage, not a flat")
	void punctureRefused() {
		VehicleSession session = driven(1.0);
		when(models.puncture(cartId, "Front_Tyre_Left")).thenReturn(false);
		WeaponRayTargetHitEvent event = hit(WeaponType.GUN, "Front_Tyre_Left");

		targets.onTargetHit(event);

		verify(session, never()).setFlat(anyBoolean());
		verify(damage).applyShot(cartId, shooter, event.getWeapon(), 7.5);
	}
}
