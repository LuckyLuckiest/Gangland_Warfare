package org.luckyraven.gangland.copsncrooks.listener.police;

import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.projectiles.ProjectileSource;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.bartizan.api.event.WeaponRaytraceImpactEvent;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.mounted.MountedUnits;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** T-1081 (C-105 B2): cops' own gunfire must not kill police horses or the police dog. */
@DisplayName("PoliceAnimalFireListener - cop fire on police animals is cancelled (T-1081)")
class PoliceAnimalFireListenerTest {

	private final CopManager               copManager = mock(CopManager.class);
	private final MountedUnits             mounted    = mock(MountedUnits.class);
	private final PoliceAnimalFireListener listener   = new PoliceAnimalFireListener(copManager, mounted);
	private final LivingEntity             dog        = mock(LivingEntity.class);
	private final LivingEntity             horse      = mock(LivingEntity.class);
	private final LivingEntity             plainHorse = mock(LivingEntity.class);
	private final LivingEntity             cop        = mock(LivingEntity.class);
	private final Player                   player     = mock(Player.class);

	PoliceAnimalFireListenerTest() {
		when(copManager.isPoliceUnit(dog)).thenReturn(true);
		when(mounted.isPoliceHorse(horse)).thenReturn(true);
		when(copManager.isCopNpc(cop)).thenReturn(true);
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
	@DisplayName("a cop's hit on the police dog is cancelled")
	void copHitOnDog_cancelled() {
		assertTrue(hit(cop, dog).isCancelled());
	}

	@Test
	@DisplayName("a cop's hit on a police horse is cancelled")
	void copHitOnHorse_cancelled() {
		assertTrue(hit(cop, horse).isCancelled());
	}

	@Test
	@DisplayName("a cop's projectile on the dog is cancelled")
	void copProjectileOnDog_cancelled() {
		assertTrue(hit(arrowFrom(cop), dog).isCancelled());
	}

	@Test
	@DisplayName("a cop's projectile on a police horse is cancelled")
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
	@DisplayName("a cop's hit on a plain horse is not cancelled")
	void copHitOnPlainHorse_notCancelled() {
		assertFalse(hit(cop, plainHorse).isCancelled());
	}

	@Test
	@DisplayName("a cop's weapon impact on the dog and on a police horse is cancelled")
	void copImpactOnPoliceAnimal_cancelled() {
		verify(impact(dog, cop)).setCancelled(true);
		verify(impact(horse, cop)).setCancelled(true);
	}

	@Test
	@DisplayName("a player's weapon impact, or a cop's on a plain horse, is not cancelled")
	void otherImpacts_notCancelled() {
		verify(impact(dog, player), never()).setCancelled(true);
		verify(impact(plainHorse, cop), never()).setCancelled(true);
	}
}
