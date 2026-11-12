package org.luckyraven.gangland.copsncrooks.listener.police;

import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.projectiles.BlockProjectileSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.k9.K9Controller;
import org.luckyraven.gangland.copsncrooks.npc.police.k9.K9Unit;
import org.luckyraven.keystone.bean.listener.ListenerHandler;
import org.luckyraven.keystone.npc.NpcSupport;
import org.mockito.MockedStatic;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.23.0 k9-bind: {@link K9Listener}. A hit on the dog is an assault on its handler (P-K9-7), the dog's death is
 * reported with its killer and leaves no drops and no XP (P-K9-7, P-K9-9). Bukkit types only, no Citizens gate.
 */
@DisplayName("K9Listener")
class K9ListenerTest {

	private final K9Controller k9       = mock(K9Controller.class);
	private final K9Listener   listener = new K9Listener(k9);
	private final K9Unit       unit     = mock(K9Unit.class);
	private final LivingEntity dog      = mock(LivingEntity.class);
	private final Player       player   = mock(Player.class);

	private MockedStatic<NpcSupport> npcs;

	@BeforeEach
	void setUp() {
		// every entity is a real player unless a test says it is a Citizens NPC player
		npcs = mockStatic(NpcSupport.class);
	}

	@AfterEach
	void tearDown() {
		npcs.close();
	}

	private EntityDamageByEntityEvent damage(Entity damager, Entity victim) {
		return new EntityDamageByEntityEvent(damager, victim, DamageCause.ENTITY_ATTACK, 3.0);
	}

	private EntityDeathEvent death(LivingEntity victim, List<ItemStack> drops, int xp) {
		return new EntityDeathEvent(victim, drops, xp);
	}

	@Test
	@DisplayName("wiring: a @ListenerHandler taking the K9Controller; onDamage is MONITOR + ignoreCancelled, onDeath is LOWEST: Citizens despawns the NPC at LOW (A-K9-11)")
	void wiring_isDeclared() throws Exception {
		assertTrue(K9Listener.class.isAnnotationPresent(ListenerHandler.class));
		assertEquals(1, K9Listener.class.getConstructors().length);
		assertEquals(K9Controller.class, K9Listener.class.getConstructors()[0].getParameterTypes()[0]);
		EventHandler hit = K9Listener.class.getDeclaredMethod("onDamage", EntityDamageByEntityEvent.class)
		                                   .getAnnotation(EventHandler.class);
		assertTrue(hit != null && hit.ignoreCancelled() && hit.priority() == EventPriority.MONITOR);
		EventHandler die = K9Listener.class.getDeclaredMethod("onDeath", EntityDeathEvent.class)
		                                   .getAnnotation(EventHandler.class);
		assertTrue(die != null);
		assertEquals(EventPriority.LOWEST, die.priority(), "Citizens despawns the NPC at LOW; at NORMAL unitOfDog sees null");
	}

	@Test
	@DisplayName("playerHitsDog_alertsHandler: a player hitting the dog -> k9.onDogHit(unit, player)")
	void playerHitsDog_alertsHandler() {
		when(k9.unitOfDog(dog)).thenReturn(unit);

		listener.onDamage(damage(player, dog));

		verify(k9).onDogHit(unit, player);
	}

	@Test
	@DisplayName("projectileShooterHitsDog: an arrow shot by a player -> onDogHit(unit, player); by a skeleton, a dispenser or nobody -> ignored")
	void projectileShooterHitsDog() {
		when(k9.unitOfDog(dog)).thenReturn(unit);
		Projectile byPlayer = mock(Projectile.class);
		when(byPlayer.getShooter()).thenReturn(player);
		Projectile bySkeleton = mock(Projectile.class);
		when(bySkeleton.getShooter()).thenReturn(mock(LivingEntity.class));
		Projectile byDispenser = mock(Projectile.class);
		when(byDispenser.getShooter()).thenReturn(mock(BlockProjectileSource.class));
		Projectile byNobody = mock(Projectile.class);

		listener.onDamage(damage(bySkeleton, dog));
		listener.onDamage(damage(byDispenser, dog));
		listener.onDamage(damage(byNobody, dog));
		verify(k9, never()).onDogHit(any(), any());
		listener.onDamage(damage(byPlayer, dog));

		verify(k9).onDogHit(unit, player);
	}

	@Test
	@DisplayName("nonDogIgnored: unitOfDog null -> no call, whatever the attacker")
	void nonDogIgnored() {
		LivingEntity cow = mock(LivingEntity.class);
		when(k9.unitOfDog(cow)).thenReturn(null);

		listener.onDamage(damage(player, cow));

		verify(k9, never()).onDogHit(any(), any());
	}

	@Test
	@DisplayName("the dog bite (dog is the damager, a player the victim) is no hit on the dog")
	void dogBite_isIgnored() {
		when(k9.unitOfDog(dog)).thenReturn(unit);

		listener.onDamage(damage(dog, player));

		verify(k9, never()).onDogHit(any(), any());
	}

	@Test
	@DisplayName("a non-player damager (a zombie) hitting the dog is ignored")
	void nonPlayerDamager_isIgnored() {
		when(k9.unitOfDog(dog)).thenReturn(unit);

		listener.onDamage(damage(mock(LivingEntity.class), dog));

		verify(k9, never()).onDogHit(any(), any());
	}

	@Test
	@DisplayName("dogDeath_clearsDropsAndXp: the dog dying -> onDogDeath(unit, killer), drops empty, xp 0")
	void dogDeath_clearsDropsAndXp() {
		when(k9.unitOfDog(dog)).thenReturn(unit);
		when(dog.getKiller()).thenReturn(player);
		List<ItemStack> drops = new ArrayList<>(List.of(mock(ItemStack.class), mock(ItemStack.class)));
		EntityDeathEvent event = death(dog, drops, 7);

		listener.onDeath(event);

		verify(k9).onDogDeath(unit, player);
		assertTrue(event.getDrops().isEmpty());
		assertEquals(0, event.getDroppedExp());
	}

	@Test
	@DisplayName("a dog killed by no player (a zombie, fall damage) -> onDogDeath(unit, null); drops and xp still cleared")
	void dogDeath_withoutKiller() {
		when(k9.unitOfDog(dog)).thenReturn(unit);
		when(dog.getKiller()).thenReturn(null);
		EntityDeathEvent event = death(dog, new ArrayList<>(List.of(mock(ItemStack.class))), 5);

		listener.onDeath(event);

		verify(k9).onDogDeath(unit, null);
		assertTrue(event.getDrops().isEmpty());
		assertEquals(0, event.getDroppedExp());
	}

	@Test
	@DisplayName("a non-dog death is untouched: no call, drops and xp stay")
	void nonDogDeath_isUntouched() {
		LivingEntity cow = mock(LivingEntity.class);
		when(k9.unitOfDog(cow)).thenReturn(null);
		EntityDeathEvent event = death(cow, new ArrayList<>(List.of(mock(ItemStack.class))), 5);

		listener.onDeath(event);

		verify(k9, never()).onDogDeath(any(), any());
		assertEquals(1, event.getDrops().size());
		assertEquals(5, event.getDroppedExp());
	}

	@Test
	@DisplayName("a Citizens NPC player (cop, civilian, hunter) hitting the dog is ignored, no alert against the NPC")
	void npcPlayerDamager_isIgnored() {
		when(k9.unitOfDog(dog)).thenReturn(unit);
		npcs.when(() -> NpcSupport.isNpc(player)).thenReturn(true);

		listener.onDamage(damage(player, dog));

		verify(k9, never()).onDogHit(any(), any());
	}

	@Test
	@DisplayName("an arrow shot by a Citizens NPC player is ignored too")
	void npcShotProjectile_isIgnored() {
		when(k9.unitOfDog(dog)).thenReturn(unit);
		npcs.when(() -> NpcSupport.isNpc(player)).thenReturn(true);
		Projectile byNpc = mock(Projectile.class);
		when(byNpc.getShooter()).thenReturn(player);

		listener.onDamage(damage(byNpc, dog));

		verify(k9, never()).onDogHit(any(), any());
	}

	@Test
	@DisplayName("a dog killed by a Citizens NPC player -> onDogDeath(unit, null), drops and xp still cleared")
	void dogDeath_npcKiller() {
		when(k9.unitOfDog(dog)).thenReturn(unit);
		when(dog.getKiller()).thenReturn(player);
		npcs.when(() -> NpcSupport.isNpc(player)).thenReturn(true);
		EntityDeathEvent event = death(dog, new ArrayList<>(List.of(mock(ItemStack.class))), 5);

		listener.onDeath(event);

		verify(k9).onDogDeath(unit, null);
		assertTrue(event.getDrops().isEmpty());
		assertEquals(0, event.getDroppedExp());
	}
}
