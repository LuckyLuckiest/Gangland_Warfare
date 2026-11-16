package org.luckyraven.gangland.copsncrooks.listener.police;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Horse;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.entity.PlayerLeashEntityEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.events.npc.CopDeathEvent;
import org.luckyraven.gangland.copsncrooks.npc.police.mounted.MountedUnits;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.keystone.bean.listener.ListenerHandler;
import org.luckyraven.keystone.npc.AbstractNpc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.23.0 mounted, revision 1 (B2): a rider's death is SIGNALLED to {@link MountedUnits}, never inferred from an invalid
 * body (CopGroup.release despawns living cops). A silent death is fired again later; the unit makes the second a no-op.
 */
@DisplayName("MountedListener - CopDeathEvent frees a rider's horse")
class MountedListenerTest {

	private final MountedUnits    units    = mock(MountedUnits.class);
	private final MountedListener listener = new MountedListener(units);
	private final CopNpc          cop      = mock(CopNpc.class);

	@Test
	@DisplayName("copDeath_reachesTheUnit: a death by a player, a death by nobody and a silent death each reach units.onRiderDeath(cop); a @ListenerHandler on MONITOR taking MountedUnits")
	void copDeath_reachesTheUnit() throws Exception {
		listener.onCopDeath(new CopDeathEvent(cop, mock(Player.class)));
		listener.onCopDeath(new CopDeathEvent(cop, null));
		listener.onCopDeath(new CopDeathEvent(cop, null, true, new Location(null, 1, 64, 1)));
		verify(units, times(3)).onRiderDeath(cop);
		assertTrue(MountedListener.class.isAnnotationPresent(ListenerHandler.class));
		assertEquals("", MountedListener.class.getAnnotation(ListenerHandler.class).condition(), "no Citizens gate: CopDeathEvent is not a Citizens type");
		assertEquals(1, MountedListener.class.getConstructors().length);
		assertEquals(MountedUnits.class, MountedListener.class.getConstructors()[0].getParameterTypes()[0]);
		EventHandler handler = MountedListener.class.getDeclaredMethod("onCopDeath", CopDeathEvent.class).getAnnotation(EventHandler.class);
		assertTrue(handler != null && handler.priority() == EventPriority.MONITOR);
	}

	@Test
	@DisplayName("an event whose npc is not a cop never reaches the unit")
	void nonCopNpc_ignored() {
		CopDeathEvent event = mock(CopDeathEvent.class);
		when(event.getNpc()).thenReturn(mock(AbstractNpc.class));
		listener.onCopDeath(event);
		verify(units, never()).onRiderDeath(any(CopNpc.class));
	}

	// T-1054: nobody rides or leashes a police horse

	@Test
	@DisplayName("a right-click on a police horse (ridden or waiting) is cancelled, on one that is not is left alone")
	void interact_policeHorseCancelled() {
		Horse police = mock(Horse.class), other = mock(Horse.class);
		when(units.isPoliceHorse(police)).thenReturn(true);
		PlayerInteractEntityEvent hit  = new PlayerInteractEntityEvent(mock(Player.class), police);
		PlayerInteractEntityEvent miss = new PlayerInteractEntityEvent(mock(Player.class), other);
		listener.onInteract(hit);
		listener.onInteract(miss);
		assertTrue(hit.isCancelled());
		assertFalse(miss.isCancelled(), "a freed or unrelated horse stays stealable");
	}

	@Test
	@DisplayName("leashing a police horse is cancelled, leashing another entity is not")
	void leash_policeHorseCancelled() {
		Horse police = mock(Horse.class), other = mock(Horse.class);
		when(units.isPoliceHorse(police)).thenReturn(true);
		PlayerLeashEntityEvent hit  = new PlayerLeashEntityEvent(police, mock(Entity.class), mock(Player.class));
		PlayerLeashEntityEvent miss = new PlayerLeashEntityEvent(other, mock(Entity.class), mock(Player.class));
		listener.onLeash(hit);
		listener.onLeash(miss);
		assertTrue(hit.isCancelled());
		assertFalse(miss.isCancelled());
	}
}
