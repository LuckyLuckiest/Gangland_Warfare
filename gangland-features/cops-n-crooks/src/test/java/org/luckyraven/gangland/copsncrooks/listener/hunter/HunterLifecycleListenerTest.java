package org.luckyraven.gangland.copsncrooks.listener.hunter;

import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.civilians.events.CivilianDeathEvent;
import org.luckyraven.gangland.civilians.npc.npc.CivilianNpc;
import org.luckyraven.gangland.copsncrooks.hunter.HunterDispatcher;
import org.luckyraven.gangland.core.downed.PlayerDownedEvent;
import org.luckyraven.gangland.core.events.wanted.WantedLevelChangeEvent;
import org.luckyraven.gangland.core.wanted.Wanted;
import org.luckyraven.gangland.core.wanted.WantedCause;

import java.lang.reflect.Method;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** 0.22.0 P-HUNT-6: the events that end a posse or feed it. */
@DisplayName("HunterLifecycleListener")
class HunterLifecycleListenerTest {

	private final HunterDispatcher dispatcher = mock(HunterDispatcher.class);
	private final HunterLifecycleListener listener = new HunterLifecycleListener(dispatcher);
	private final UUID   id     = UUID.randomUUID();
	private final Player player = mock(Player.class);

	HunterLifecycleListenerTest() {
		when(player.getUniqueId()).thenReturn(id);
	}

	private WantedLevelChangeEvent change(int from, int to, WantedCause cause) {
		return new WantedLevelChangeEvent(player, mock(Wanted.class), from, to, cause);
	}

	@Test
	@DisplayName("starsMidHuntStandDown: a star landing on the mark stands the posse down (STOOD_DOWN)")
	void starsMidHuntStandDown() {
		listener.onWantedLevelChange(change(0, 1, WantedCause.CRIME));

		verify(dispatcher).end(id, HunterDispatcher.End.STOOD_DOWN);
	}

	@Test
	@DisplayName("going back to 0 stars, or a RESTORE of the level at join, does not stand a posse down")
	void zeroOrRestoreDoesNotStandDown() {
		listener.onWantedLevelChange(change(2, 0, WantedCause.EVASION));
		listener.onWantedLevelChange(change(0, 2, WantedCause.RESTORE));

		verify(dispatcher, never()).end(any(), any());
	}

	@Test
	@DisplayName("the mark quitting ends the posse QUIT")
	void quitEndsPosse() {
		PlayerQuitEvent event = mock(PlayerQuitEvent.class);
		when(event.getPlayer()).thenReturn(player);

		listener.onQuit(event);

		verify(dispatcher).end(id, HunterDispatcher.End.QUIT);
	}

	@Test
	@DisplayName("the mark dying, or going down, ends the posse DEATH")
	void deathAndDownedEndPosse() {
		PlayerDeathEvent death = mock(PlayerDeathEvent.class);
		when(death.getEntity()).thenReturn(player);

		listener.onDeath(death);
		listener.onDowned(new PlayerDownedEvent(player));

		verify(dispatcher, org.mockito.Mockito.times(2)).end(id, HunterDispatcher.End.DEATH);
	}

	@Test
	@DisplayName("a civilian death is handed to the dispatcher, which knows whether it was a hunter")
	void civilianDeathForwarded() {
		CivilianNpc npc = mock(CivilianNpc.class);

		listener.onHunterDeath(new CivilianDeathEvent(npc, null, 0));

		verify(dispatcher).onHunterDeath(npc);
	}

	@Test
	@DisplayName("a hit on a hunter by a player or by his arrow tells the dispatcher who the attacker is")
	void damageForwardedWithShooterResolved() {
		Entity victim = mock(Entity.class);
		EntityDamageByEntityEvent melee = mock(EntityDamageByEntityEvent.class);
		when(melee.getEntity()).thenReturn(victim);
		when(melee.getDamager()).thenReturn(player);

		listener.onHunterDamaged(melee);

		verify(dispatcher).onHunterDamaged(victim, player);

		Projectile arrow = mock(Projectile.class);
		when(arrow.getShooter()).thenReturn(player);
		EntityDamageByEntityEvent shot = mock(EntityDamageByEntityEvent.class);
		when(shot.getEntity()).thenReturn(victim);
		when(shot.getDamager()).thenReturn(arrow);

		listener.onHunterDamaged(shot);

		verify(dispatcher, org.mockito.Mockito.times(2)).onHunterDamaged(victim, player);
	}

	@Test
	@DisplayName("every handler is MONITOR, and the ones on cancellable events ignore cancelled ones")
	void monitorPriority() throws NoSuchMethodException {
		for (Method method : HunterLifecycleListener.class.getDeclaredMethods()) {
			EventHandler handler = method.getAnnotation(EventHandler.class);
			if (handler == null) continue;
			assertEquals(EventPriority.MONITOR, handler.priority(), method.getName());
		}
		assertTrue(HunterLifecycleListener.class.getMethod("onWantedLevelChange", WantedLevelChangeEvent.class)
		                                        .getAnnotation(EventHandler.class).ignoreCancelled());
		assertTrue(HunterLifecycleListener.class.getMethod("onHunterDamaged", EntityDamageByEntityEvent.class)
		                                        .getAnnotation(EventHandler.class).ignoreCancelled());
		verifyNoInteractions(dispatcher);
	}
}
