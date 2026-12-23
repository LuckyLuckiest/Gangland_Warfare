package org.luckyraven.gangland.copsncrooks.listener.police;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.projectiles.ProjectileSource;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.bartizan.api.event.WeaponShootEvent;
import org.luckyraven.bartizan.api.weapon.Weapon;
import org.luckyraven.bartizan.api.weapon.GunWeapon;
import org.luckyraven.bartizan.api.weapon.WeaponType;
import org.luckyraven.bartizan.api.weapon.dto.ProjectileData;
import org.luckyraven.gangland.copsncrooks.npc.police.chopper.ChopperController;
import org.luckyraven.keystone.bean.listener.ListenerHandler;
import org.luckyraven.keystone.flight.FlightBody;
import org.luckyraven.keystone.flight.FlightBodyHitEvent;
import org.luckyraven.keystone.npc.NpcSupport;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link ChopperListener} (0.23.0 chopper-bind, P-CH-5, DESIGN-flight 15 r1 m6): vanilla hits on the chopper's parts,
 * Bartizan gun shots and quits become {@link ChopperController} calls. {@link FlightBodyHitEvent} has a package-private
 * constructor (KD-11), so it is a Mockito mock with {@code getBody()} and {@code getDamager()} stubbed.
 */
@DisplayName("ChopperListener")
class ChopperListenerTest {

	private final ChopperController controller = mock(ChopperController.class);
	private final ChopperListener   listener   = new ChopperListener(controller);
	private final UUID              bodyId     = UUID.randomUUID();

	private MockedStatic<NpcSupport> npcSupport;

	@BeforeEach
	void setUp() {
		npcSupport = Mockito.mockStatic(NpcSupport.class);
		npcSupport.when(() -> NpcSupport.isNpc(any(Entity.class))).thenReturn(false);
	}

	@AfterEach
	void tearDown() {
		npcSupport.close();
	}

	private FlightBodyHitEvent hit(Entity damager) {
		return hitOn(bodyId, null, damager);
	}

	/** A hit on body {@code id} whose location is {@code at} (null = the body reports no location). */
	private FlightBodyHitEvent hitOn(UUID id, Location at, Entity damager) {
		FlightBody body = mock(FlightBody.class);
		when(body.id()).thenReturn(id);
		when(body.location()).thenReturn(at);
		FlightBodyHitEvent event = mock(FlightBodyHitEvent.class);
		when(event.getBody()).thenReturn(body);
		when(event.getDamager()).thenReturn(damager);
		when(event.getDamage()).thenReturn(4.0);
		return event;
	}

	private static Arrow arrowFrom(ProjectileSource shooter) {
		Arrow arrow = mock(Arrow.class);
		when(arrow.getShooter()).thenReturn(shooter);
		return arrow;
	}

	private static WeaponShootEvent shot(LivingEntity shooter, WeaponType type) {
		Weapon weapon = mock(Weapon.class);
		when(weapon.getCategory()).thenReturn(type);
		return new WeaponShootEvent(weapon, shooter);
	}

	/** A gun whose projectile does {@code damage} before any distance drop or pellet split. */
	private static WeaponShootEvent gunShot(LivingEntity shooter, double damage) {
		ProjectileData projectile = mock(ProjectileData.class);
		when(projectile.getDamage()).thenReturn(damage);
		GunWeapon gun = mock(GunWeapon.class);
		when(gun.getCategory()).thenReturn(WeaponType.GUN);
		when(gun.getProjectileData()).thenReturn(projectile);
		return new WeaponShootEvent(gun, shooter);
	}

	private static Player playerAt(Location eye) {
		Player player = mock(Player.class);
		when(player.getEyeLocation()).thenReturn(eye);
		return player;
	}

	@Test
	@DisplayName("vanillaArrowFromPlayer_hits: an arrow shot by a player counts one hit for that player on the body")
	void vanillaArrowFromPlayer_hits() {
		Player player = mock(Player.class);

		listener.onHit(hit(arrowFrom(player)));

		verify(controller).onHit(eq(player), eq(bodyId), any(), eq(4.0));
	}

	@Test
	@DisplayName("a player's own melee or direct damage (the damager is the Player) counts too")
	void playerDamager_hits() {
		Player player = mock(Player.class);

		listener.onHit(hit(player));

		verify(controller).onHit(eq(player), eq(bodyId), any(), eq(4.0));
	}

	@Test
	@DisplayName("npcOrMobDamager_ignored: a skeleton's arrow, a Citizens player NPC, a null damager, an unowned arrow -> no onHit")
	void npcOrMobDamager_ignored() {
		LivingEntity skeleton = mock(LivingEntity.class);
		Player       npc      = mock(Player.class);
		npcSupport.when(() -> NpcSupport.isNpc(npc)).thenReturn(true);

		listener.onHit(hit(arrowFrom(skeleton)));
		listener.onHit(hit(npc));
		listener.onHit(hit(arrowFrom(npc)));
		listener.onHit(hit(null));
		listener.onHit(hit(arrowFrom(null)));
		listener.onHit(hit(mock(Entity.class)));

		verifyNoInteractions(controller);
	}

	@Test
	@DisplayName("a thrown trident or any Projectile with a player shooter counts like an arrow")
	void otherProjectile_hits() {
		Player     player     = mock(Player.class);
		Projectile projectile = mock(Projectile.class);
		when(projectile.getShooter()).thenReturn(player);

		listener.onHit(hit(projectile));

		verify(controller).onHit(eq(player), eq(bodyId), any(), eq(4.0));
	}

	@Test
	@DisplayName("hitEvent_isMocked: the event reads only getBody().id(), getDamager() and getDamage()")
	void hitEvent_isMocked() {
		Player             player = mock(Player.class);
		FlightBodyHitEvent event  = hit(player);

		listener.onHit(event);

		verify(event, atLeastOnce()).getBody();
		verify(event).getDamager();
		verify(event).getDamage();
	}

	@Test
	@DisplayName("every hit is forwarded with its damage source and its Bukkit damage; the controller takes the largest "
				 + "damage once per source and body per tick (an arrow is its own source)")
	void sameTickHits_forwardedToTheControllerDedupe() {
		World    w  = mock(World.class);
		Location at = new Location(w, 0, 90, 0);
		Player   p  = mock(Player.class);
		UUID     id = UUID.randomUUID();
		when(p.getUniqueId()).thenReturn(id);
		Arrow arrow   = arrowFrom(p);
		UUID  arrowId = UUID.randomUUID();
		when(arrow.getUniqueId()).thenReturn(arrowId);

		listener.onHit(hitOn(bodyId, at, p));
		listener.onHit(hitOn(bodyId, at, p));
		listener.onHit(hitOn(bodyId, at, arrow));

		verify(controller, times(2)).onHit(p, bodyId, id, 4.0);
		verify(controller).onHit(p, bodyId, arrowId, 4.0);
	}

	@Test
	@DisplayName("onShot_offWhileTargetsRegistered: with the ray-target provider registered a shot never counts twice")
	void onShot_offWhileTargetsRegistered() {
		Location eye = new Location(mock(World.class), 1, 70, 2);
		Player   player = playerAt(eye);
		Mockito.when(controller.rayTargetsRegistered()).thenReturn(true);

		listener.onShot(shot(player, WeaponType.GUN));

		verify(controller, Mockito.never()).onShot(Mockito.any(), Mockito.any(), Mockito.any(), Mockito.anyDouble());
	}

	@Test
	@DisplayName("gunShot_onlyPlayerGun: a player's GUN shot -> onShot(player, eye, direction, the gun's base damage)")
	void gunShot_playerGun() {
		Location eye = new Location(mock(World.class), 1, 70, 2);
		eye.setDirection(new Vector(0, 0, 1));
		Player player = playerAt(eye);

		listener.onShot(gunShot(player, 7.0));

		ArgumentCaptor<Location> where = ArgumentCaptor.forClass(Location.class);
		ArgumentCaptor<Vector>   dir   = ArgumentCaptor.forClass(Vector.class);
		verify(controller).onShot(Mockito.eq(player), where.capture(), dir.capture(), eq(7.0));
		assertEquals(1.0, where.getValue().getX(), 1e-9);
		assertEquals(0.0, dir.getValue().getX(), 1e-6);
		assertEquals(1.0, dir.getValue().getZ(), 1e-6);
	}

	@Test
	@DisplayName("gunShot_onlyPlayerGun: MELEE, THROWABLE, INCENDIARY, BIOLOGICAL, BEAM and OTHER shots never reach the controller")
	void gunShot_otherCategories() {
		Player player = playerAt(new Location(mock(World.class), 0, 70, 0));

		for (WeaponType type : WeaponType.values()) {
			if (type != WeaponType.GUN) {
				listener.onShot(shot(player, type));
			}
		}

		verifyNoInteractions(controller);
	}

	@Test
	@DisplayName("gunShot_onlyPlayerGun: an NPC shooter (Citizens player or a mob) never reaches the controller")
	void gunShot_npcShooter() {
		Player npc = playerAt(new Location(mock(World.class), 0, 70, 0));
		npcSupport.when(() -> NpcSupport.isNpc(npc)).thenReturn(true);

		listener.onShot(shot(npc, WeaponType.GUN));
		listener.onShot(shot(mock(LivingEntity.class), WeaponType.GUN));

		verifyNoInteractions(controller);
	}

	@Test
	@DisplayName("a weapon with no category does not throw and counts nothing")
	void gunShot_nullCategory() {
		Player player = playerAt(new Location(mock(World.class), 0, 70, 0));

		listener.onShot(shot(player, null));

		verifyNoInteractions(controller);
	}

	@Test
	@DisplayName("gunShot_onlyPlayerGun: onShot is a MONITOR handler that ignores cancelled events")
	void gunShot_monitorIgnoreCancelled() throws NoSuchMethodException {
		EventHandler handler = ChopperListener.class.getMethod("onShot", WeaponShootEvent.class)
		                                            .getAnnotation(EventHandler.class);

		assertNotNull(handler);
		assertEquals(EventPriority.MONITOR, handler.priority());
		assertTrue(handler.ignoreCancelled());
	}

	@Test
	@DisplayName("scanned @ListenerHandler with no condition (keystone-flight ships in the Keystone jar, Bartizan is a hard Plugins entry)")
	void scannedWithoutCondition() {
		ListenerHandler handler = ChopperListener.class.getAnnotation(ListenerHandler.class);

		assertNotNull(handler);
		assertEquals("", handler.condition());
	}

	@Test
	@DisplayName("quit_forwards: PlayerQuitEvent -> onQuit(player)")
	void quit_forwards() {
		Player player = mock(Player.class);

		listener.onQuit(new PlayerQuitEvent(player, "bye"));

		verify(controller).onQuit(player);
	}
}
