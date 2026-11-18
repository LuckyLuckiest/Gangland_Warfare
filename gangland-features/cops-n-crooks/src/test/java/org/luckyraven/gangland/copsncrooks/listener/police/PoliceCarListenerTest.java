package org.luckyraven.gangland.copsncrooks.listener.police;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.PlayerQuitEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.events.npc.CopDeathEvent;
import org.luckyraven.gangland.copsncrooks.npc.police.cars.PoliceCarUnits;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.events.vehicle.CarMoveEvent;
import org.luckyraven.keystone.bean.listener.ListenerHandler;
import org.luckyraven.keystone.npc.AbstractNpc;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 0.23.1 police cars: {@link PoliceCarListener} routes a cop's death, a suspect's car move and a quit to
 * {@link PoliceCarUnits}. {@code CopDeathEvent}, {@code CarMoveEvent} and {@code PlayerQuitEvent} are not Citizens
 * types, so no Citizens gate is needed on the listener.
 */
@DisplayName("PoliceCarListener")
class PoliceCarListenerTest {

	private final PoliceCarUnits    units    = mock(PoliceCarUnits.class);
	private final PoliceCarListener listener = new PoliceCarListener(units);
	private final CopNpc            cop      = mock(CopNpc.class);

	@Test
	@DisplayName("routes_copDeath: a death by a player, by nobody and a silent death each reach units.onDriverDeath(cop)")
	void routes_copDeath() {
		listener.onCopDeath(new CopDeathEvent(cop, mock(Player.class)));
		listener.onCopDeath(new CopDeathEvent(cop, null));
		listener.onCopDeath(new CopDeathEvent(cop, null, true, new Location(null, 1, 64, 1)));
		verify(units, times(3)).onDriverDeath(cop);
	}

	@Test
	@DisplayName("routes_copDeath_nonCopIgnored: an event whose npc is not a cop never reaches the unit")
	void routes_copDeath_nonCopIgnored() {
		CopDeathEvent event = mock(CopDeathEvent.class);
		when(event.getNpc()).thenReturn(mock(AbstractNpc.class));
		listener.onCopDeath(event);
		verify(units, never()).onDriverDeath(any(CopNpc.class));
	}

	@Test
	@DisplayName("routes_carMove: a CarMoveEvent reaches units.onCarMove(driver, to)")
	void routes_carMove() {
		Player   driver = mock(Player.class);
		Location from   = new Location(null, 0, 64, 0);
		Location to     = new Location(null, 3, 64, 0);
		listener.onCarMove(new CarMoveEvent(driver, mock(Entity.class), from, to, 12.0));
		verify(units).onCarMove(driver, to);
	}

	@Test
	@DisplayName("routes_quit: a PlayerQuitEvent reaches units.forget(uuid) of the quitting player")
	void routes_quit() {
		Player player = mock(Player.class);
		UUID   id     = UUID.randomUUID();
		when(player.getUniqueId()).thenReturn(id);
		listener.onQuit(new PlayerQuitEvent(player, "left"));
		verify(units).forget(id);
		verify(units, never()).onCarMove(any(), any());
	}

	@Test
	@DisplayName("shape: a @ListenerHandler without a Citizens gate taking PoliceCarUnits; the car move and death handlers run on MONITOR")
	void shape() throws Exception {
		assertTrue(PoliceCarListener.class.isAnnotationPresent(ListenerHandler.class));
		assertEquals("", PoliceCarListener.class.getAnnotation(ListenerHandler.class).condition(),
		             "no Citizens-typed handler, so no isCitizensAvailable gate");
		assertEquals(1, PoliceCarListener.class.getConstructors().length);
		assertEquals(PoliceCarUnits.class, PoliceCarListener.class.getConstructors()[0].getParameterTypes()[0]);
		EventHandler death = PoliceCarListener.class.getDeclaredMethod("onCopDeath", CopDeathEvent.class)
		                                            .getAnnotation(EventHandler.class);
		EventHandler move = PoliceCarListener.class.getDeclaredMethod("onCarMove", CarMoveEvent.class)
		                                           .getAnnotation(EventHandler.class);
		assertNotNull(death);
		assertNotNull(move);
		assertEquals(EventPriority.MONITOR, death.priority());
		assertEquals(EventPriority.MONITOR, move.priority());
		assertNotNull(PoliceCarListener.class.getDeclaredMethod("onQuit", PlayerQuitEvent.class)
		                                     .getAnnotation(EventHandler.class));
		verifyNoInteractions(units);
	}
}
