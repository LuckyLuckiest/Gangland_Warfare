package org.luckyraven.gangland.copsncrooks.listener.police;

import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.projectiles.ProjectileSource;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.bartizan.api.event.WeaponRaytraceImpactEvent;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.mounted.MountedUnits;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** T-1081 (C-105 B2), widened by T-1084: no NPC's gunfire may hurt police horses or the police dog. */
@DisplayName("PoliceAnimalFireListener - NPC fire on police animals is cancelled (T-1081, T-1084)")
class PoliceAnimalFireListenerTest {

	private final CopManager               copManager = mock(CopManager.class);
	private final MountedUnits             mounted    = mock(MountedUnits.class);
	private final PoliceAnimalFireListener listener   = new PoliceAnimalFireListener(copManager, mounted);
	private final LivingEntity             dog        = mock(LivingEntity.class);
	private final LivingEntity             horse      = mock(LivingEntity.class);
	private final LivingEntity             plainHorse = mock(LivingEntity.class);
	private final LivingEntity             cop        = mock(LivingEntity.class);
	private final LivingEntity             hunter     = mock(LivingEntity.class);
	private final Player                   player     = mock(Player.class);

	PoliceAnimalFireListenerTest() {
		when(copManager.isPoliceUnit(dog)).thenReturn(true);
		when(mounted.isPoliceHorse(horse)).thenReturn(true);
		when(cop.hasMetadata("NPC")).thenReturn(true);
		when(hunter.hasMetadata("NPC")).thenReturn(true);
	}

	@SuppressWarnings("deprecation")
	private EntityDamageByEntityEvent hit(Entity damager, Entity victim) {
		EntityDamageByEntityEvent event = new EntityDamageByEntityEvent(damager, victim, DamageCause.ENTITY_ATTACK, 10.0);
		listener.onDamage(event);
		return event;
	}

	private Arrow arrowFrom(Object shooter) {
		Arrow arrow = mock(Arrow.class);
		when(arrow.getShooter()).thenReturn((ProjectileSource) shooter);
		return arrow;
	}

	private WeaponRaytraceImpactEvent impact(Entity victim, LivingEntity shooter) {
		WeaponRaytraceImpactEvent event = mock(WeaponRaytraceImpactEvent.class);
		when(event.getHitEntity()).thenReturn(victim);
		when(event.getShooter()).thenReturn(shooter);
		listener.onWeaponImpact(event);
		return event;
	}

	@Test
	@DisplayName("an NPC's hit on the police dog is cancelled")
	void copHitOnDog_cancelled() {
		assertTrue(hit(cop, dog).isCancelled());
	}

	@Test
	@DisplayName("an NPC's hit on a police horse is cancelled")
	void copHitOnHorse_cancelled() {
		assertTrue(hit(cop, horse).isCancelled());
	}

	@Test
	@DisplayName("an NPC's projectile on the dog is cancelled")
	void copProjectileOnDog_cancelled() {
		assertTrue(hit(arrowFrom(cop), dog).isCancelled());
	}

	@Test
	@DisplayName("an NPC's projectile on a police horse is cancelled")
	void copProjectileOnHorse_cancelled() {
		assertTrue(hit(arrowFrom(cop), horse).isCancelled());
	}

	@Test
	@DisplayName("a player's hit on the dog or a police horse is not cancelled")
	void playerHit_notCancelled() {
		assertFalse(hit(player, dog).isCancelled());
		assertFalse(hit(player, horse).isCancelled());
	}

	@Test
	@DisplayName("an NPC's hit on a plain horse is not cancelled")
	void copHitOnPlainHorse_notCancelled() {
		assertFalse(hit(cop, plainHorse).isCancelled());
	}

	@Test
	@DisplayName("an NPC's weapon impact on the dog and on a police horse is cancelled")
	void copImpactOnPoliceAnimal_cancelled() {
		verify(impact(dog, cop)).setCancelled(true);
		verify(impact(horse, cop)).setCancelled(true);
	}

	@Test
	@DisplayName("a player's weapon impact, or an NPC's on a plain horse, is not cancelled")
	void otherImpacts_notCancelled() {
		verify(impact(dog, player), never()).setCancelled(true);
		verify(impact(plainHorse, cop), never()).setCancelled(true);
	}

	@Test
	@DisplayName("T-1084: a bounty hunter's hit on the dog or a police horse is cancelled")
	void hunterHit_cancelled() {
		assertTrue(hit(hunter, dog).isCancelled());
		assertTrue(hit(hunter, horse).isCancelled());
	}

	@Test
	@DisplayName("T-1084: a bounty hunter's projectile on the dog or a police horse is cancelled")
	void hunterProjectile_cancelled() {
		assertTrue(hit(arrowFrom(hunter), dog).isCancelled());
		assertTrue(hit(arrowFrom(hunter), horse).isCancelled());
	}

	@Test
	@DisplayName("T-1084: a bounty hunter's weapon impact on the dog or a police horse is cancelled")
	void hunterImpact_cancelled() {
		verify(impact(dog, hunter)).setCancelled(true);
		verify(impact(horse, hunter)).setCancelled(true);
	}

	@Test
	@DisplayName("an NPC's hit on a player or a plain horse is not cancelled")
	void npcHitOnOthers_notCancelled() {
		assertFalse(hit(hunter, player).isCancelled());
		assertFalse(hit(hunter, plainHorse).isCancelled());
		assertFalse(hit(cop, player).isCancelled());
		verify(impact(plainHorse, hunter), never()).setCancelled(true);
	}

	@Test
	@DisplayName("a real player's projectile on the dog or a police horse is not cancelled")
	void playerProjectile_notCancelled() {
		assertFalse(hit(arrowFrom(player), dog).isCancelled());
		assertFalse(hit(arrowFrom(player), horse).isCancelled());
	}

	@Test
	@DisplayName("m7: both handlers run at HIGH and skip cancelled events")
	void handlerAnnotations_pinned() throws Exception {
		EventHandler damage = PoliceAnimalFireListener.class.getMethod("onDamage", EntityDamageByEntityEvent.class)
		                                                    .getAnnotation(EventHandler.class);
		EventHandler impact = PoliceAnimalFireListener.class.getMethod("onWeaponImpact", WeaponRaytraceImpactEvent.class)
		                                                    .getAnnotation(EventHandler.class);
		assertEquals(EventPriority.HIGH, damage.priority());
		assertTrue(damage.ignoreCancelled());
		assertEquals(EventPriority.HIGH, impact.priority());
		assertTrue(impact.ignoreCancelled());
	}
}
