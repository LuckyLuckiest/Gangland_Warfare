package org.luckyraven.gangland.copsncrooks.listener.wanted;

import org.bukkit.block.Block;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.entity.Zombie;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.bartizan.api.event.WeaponRaytraceImpactEvent;
import org.luckyraven.gangland.copsncrooks.place.breaker.BreakerService;
import org.luckyraven.gangland.copsncrooks.place.breaker.BreakerService.Cause;
import org.luckyraven.gangland.copsncrooks.place.breaker.BreakerSettings;
import org.luckyraven.keystone.bean.listener.ListenerHandler;
import org.bukkit.projectiles.ProjectileSource;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Lane breakers, P-PB-2 and BZ-RT-14 / BZ-RT-18: an arrow or an uncancelled Bartizan bullet on a breaker's trigger fires
 * it; a cosmetic falling block never lands.
 */
@DisplayName("BreakerTriggerListener - shoot the trigger, never place a falling block")
class BreakerTriggerListenerTest {

	private static final BreakerSettings SPEC = new BreakerSettings(true, 90, 6.0, 2, 5, 4.0, 400, true, true);

	private final BreakerService service = mock(BreakerService.class);
	private final Block          trigger = mock(Block.class);
	private final Block          other   = mock(Block.class);
	private final Player         shooter = mock(Player.class);

	private BreakerSettings settings = SPEC;

	private final BreakerTriggerListener listener = new BreakerTriggerListener(service, () -> settings);

	BreakerTriggerListenerTest() {
		when(service.breakerAt(trigger)).thenReturn("Bank Wall");
	}

	private ProjectileHitEvent arrowHit(Block hitBlock, ProjectileSource shooterOfArrow) {
		Arrow arrow = mock(Arrow.class);
		when(arrow.getShooter()).thenReturn(shooterOfArrow);
		ProjectileHitEvent event = mock(ProjectileHitEvent.class);
		when(event.getEntity()).thenReturn(arrow);
		when(event.getHitBlock()).thenReturn(hitBlock);
		return event;
	}

	private WeaponRaytraceImpactEvent bulletHit(Block hitBlock, boolean cancelled) {
		WeaponRaytraceImpactEvent event = mock(WeaponRaytraceImpactEvent.class);
		when(event.getHitBlock()).thenReturn(hitBlock);
		when(event.getShooter()).thenReturn(shooter);
		when(event.isCancelled()).thenReturn(cancelled);
		return event;
	}

	private FallingBlock faller(boolean tagged) {
		FallingBlock faller = mock(FallingBlock.class);
		when(faller.hasMetadata(BreakerService.FALLING_TAG)).thenReturn(tagged);
		return faller;
	}

	private EntityChangeBlockEvent landing(Entity entity) {
		EntityChangeBlockEvent event = mock(EntityChangeBlockEvent.class);
		when(event.getEntity()).thenReturn(entity);
		return event;
	}

	// ---- arrows ----

	@Test
	@DisplayName("an arrow hitting the trigger block fires that breaker, by its shooter, cause ARROW; another block fires nothing")
	void arrowOnTrigger_fires() {
		listener.onProjectileHit(arrowHit(trigger, shooter));

		verify(service).fire("Bank Wall", shooter, Cause.ARROW);

		listener.onProjectileHit(arrowHit(other, shooter));

		verify(service, times(1)).fire(anyString(), any(), any());
	}

	@Test
	@DisplayName("an arrow that hit an entity (no block) fires nothing")
	void arrowOnEntity_doesNothing() {
		listener.onProjectileHit(arrowHit(null, shooter));

		verify(service, never()).fire(anyString(), any(), any());
	}

	@Test
	@DisplayName("a skeleton's arrow fires it too, with no player shooter (null); a snowball on the trigger does not")
	void nonPlayerShooterFiresNonArrowDoesNot() {
		listener.onProjectileHit(arrowHit(trigger, mock(Zombie.class)));

		verify(service).fire("Bank Wall", null, Cause.ARROW);

		Snowball ball = mock(Snowball.class);
		ProjectileHitEvent event = mock(ProjectileHitEvent.class);
		when(event.getEntity()).thenReturn(ball);
		when(event.getHitBlock()).thenReturn(trigger);
		listener.onProjectileHit(event);

		verify(service, times(1)).fire(anyString(), any(), any());
	}

	@Test
	@DisplayName("Arrow_Trigger false: an arrow on the trigger fires nothing")
	void arrowTriggerOff() {
		settings = new BreakerSettings(true, 90, 6.0, 2, 5, 4.0, 400, false, true);

		listener.onProjectileHit(arrowHit(trigger, shooter));

		verify(service, never()).fire(anyString(), any(), any());
	}

	// ---- Bartizan bullets ----

	@Test
	@DisplayName("an uncancelled Bartizan bullet hitting the trigger block fires that breaker, cause BULLET; another block fires nothing")
	void bulletOnTrigger_fires() {
		listener.onBulletImpact(bulletHit(trigger, false));

		verify(service).fire("Bank Wall", shooter, Cause.BULLET);

		listener.onBulletImpact(bulletHit(other, false));

		verify(service, times(1)).fire(anyString(), any(), any());
	}

	@Test
	@DisplayName("a cancelled bullet impact fires nothing, even when the handler is called directly (BZ-RT-14)")
	void cancelledBulletDoesNotFire() {
		listener.onBulletImpact(bulletHit(trigger, true));

		verify(service, never()).fire(anyString(), any(), any());
	}

	@Test
	@DisplayName("the bullet handler is registered at MONITOR with ignoreCancelled = true")
	void bulletHandlerIgnoresCancelled() throws NoSuchMethodException {
		Method method = BreakerTriggerListener.class.getMethod("onBulletImpact", WeaponRaytraceImpactEvent.class);

		EventHandler handler = method.getAnnotation(EventHandler.class);

		assertNotNull(handler, "onBulletImpact is not an @EventHandler");
		assertTrue(handler.ignoreCancelled());
		assertEquals(EventPriority.MONITOR, handler.priority());
	}

	@Test
	@DisplayName("a bullet that hit an entity (no block) fires nothing")
	void bulletOnEntity_doesNothing() {
		listener.onBulletImpact(bulletHit(null, false));

		verify(service, never()).fire(anyString(), any(), any());
	}

	@Test
	@DisplayName("Bullet_Trigger false: a bullet on the trigger fires nothing, an arrow still does")
	void bulletTriggerOff() {
		settings = new BreakerSettings(true, 90, 6.0, 2, 5, 4.0, 400, true, false);

		listener.onBulletImpact(bulletHit(trigger, false));

		verify(service, never()).fire(anyString(), any(), any());

		listener.onProjectileHit(arrowHit(trigger, shooter));

		verify(service).fire("Bank Wall", shooter, Cause.ARROW);
	}

	@Test
	@DisplayName("a bullet shot by a mob (not a player) fires it with a null shooter")
	void bulletFromMob() {
		WeaponRaytraceImpactEvent event = bulletHit(trigger, false);
		LivingEntity mob = mock(Zombie.class);
		when(event.getShooter()).thenReturn(mob);

		listener.onBulletImpact(event);

		verify(service).fire("Bank Wall", null, Cause.BULLET);
	}

	// ---- falling blocks (BZ-RT-18) ----

	@Test
	@DisplayName("a tagged falling block landing is cancelled and the entity removed: it never places a block")
	void fallingBlockNeverPlaces() {
		FallingBlock tagged = faller(true);
		EntityChangeBlockEvent event = landing(tagged);

		listener.onFallingBlockLand(event);

		verify(event).setCancelled(true);
		verify(tagged).remove();
	}

	@Test
	@DisplayName("a falling block of someone else (untagged) and a non-falling entity are left alone")
	void foreignEntitiesAreLeftAlone() {
		FallingBlock sand = faller(false);
		EntityChangeBlockEvent sandEvent = landing(sand);
		Zombie zombie = mock(Zombie.class);
		EntityChangeBlockEvent zombieEvent = landing(zombie);

		listener.onFallingBlockLand(sandEvent);
		listener.onFallingBlockLand(zombieEvent);

		verify(sandEvent, never()).setCancelled(true);
		verify(sand, never()).remove();
		verify(zombieEvent, never()).setCancelled(true);
		verify(zombie, never()).remove();
	}

	@Test
	@DisplayName("Enabled false still neutralises a tagged falling block already in the air")
	void disabledStillCancelsFallingBlocks() {
		settings = new BreakerSettings(false, 90, 6.0, 2, 5, 4.0, 400, true, true);
		FallingBlock tagged = faller(true);
		EntityChangeBlockEvent event = landing(tagged);

		listener.onFallingBlockLand(event);

		verify(event).setCancelled(true);
		verify(tagged).remove();
	}

	@Test
	@DisplayName("it is a @ListenerHandler Listener, and Enabled false stops arrows and bullets from firing")
	void isAListenerHandlerAndRespectsEnabled() {
		assertTrue(BreakerTriggerListener.class.isAnnotationPresent(ListenerHandler.class));
		assertTrue(Listener.class.isAssignableFrom(BreakerTriggerListener.class));
		settings = new BreakerSettings(false, 90, 6.0, 2, 5, 4.0, 400, true, true);

		listener.onProjectileHit(arrowHit(trigger, shooter));
		listener.onBulletImpact(bulletHit(trigger, false));

		verify(service, never()).fire(anyString(), any(), any());
	}

	@Test
	@DisplayName("a projectile that is not an arrow never reads the settings (it is every snowball and egg on the server)")
	void nonArrowProjectileDoesNotReadSettings() {
		int[] reads = {0};
		BreakerTriggerListener counting = new BreakerTriggerListener(service, () -> {
			reads[0]++;
			return settings;
		});
		ProjectileHitEvent event = mock(ProjectileHitEvent.class);
		when(event.getEntity()).thenReturn(mock(Snowball.class));
		when(event.getHitBlock()).thenReturn(trigger);

		counting.onProjectileHit(event);

		assertEquals(0, reads[0]);
	}

}
