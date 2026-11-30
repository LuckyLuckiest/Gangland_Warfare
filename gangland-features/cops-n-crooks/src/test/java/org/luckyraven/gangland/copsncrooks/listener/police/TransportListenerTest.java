package org.luckyraven.gangland.copsncrooks.listener.police;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.PlayerQuitEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleaseReason;
import org.luckyraven.gangland.copsncrooks.detainment.transport.TransportFixture;
import org.luckyraven.gangland.copsncrooks.detainment.transport.TransportLeg;
import org.luckyraven.gangland.copsncrooks.detainment.transport.TransportService;
import org.luckyraven.gangland.copsncrooks.events.npc.CopDeathEvent;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.keystone.bean.listener.ListenerHandler;

import java.lang.reflect.Method;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 0.22.0 lane transport: the leg's two outside events. */
@DisplayName("TransportListener - a leg cop's death and the prisoner's quit")
class TransportListenerTest {

	private final TransportService transport = mock(TransportService.class);
	private final TransportListener listener = new TransportListener(transport);

	private Method handler(String name, Class<?> eventType) throws NoSuchMethodException {
		return TransportListener.class.getMethod(name, eventType);
	}

	@Test
	@DisplayName("it is a @ListenerHandler without a Citizens condition (both events are plain Bukkit)")
	void isAPlainListenerHandler() {
		ListenerHandler annotation = TransportListener.class.getAnnotation(ListenerHandler.class);

		assertNotNull(annotation, "the bean scan would not register it");
		assertEquals("", annotation.condition());
	}

	@Test
	@DisplayName("both handlers are @EventHandler, the death at MONITOR so every other listener has seen it")
	void handlersAreRegistered() throws NoSuchMethodException {
		EventHandler death = handler("onCopDeath", CopDeathEvent.class).getAnnotation(EventHandler.class);
		EventHandler quit  = handler("onQuit", PlayerQuitEvent.class).getAnnotation(EventHandler.class);

		assertNotNull(death);
		assertEquals(EventPriority.MONITOR, death.priority());
		assertNotNull(quit);
	}

	@Test
	@DisplayName("it depends on the transport service alone: the shipped quit handling is not its business")
	void constructorTakesOnlyTheService() {
		assertEquals(1, TransportListener.class.getConstructors().length);
		assertArrayEquals(new Class<?>[] {TransportService.class},
		                  TransportListener.class.getConstructors()[0].getParameterTypes());
	}

	@Test
	@DisplayName("no handler parameter is a Citizens type (it must load on a server without Citizens)")
	void noCitizensTypedHandler() {
		for (Method method : TransportListener.class.getDeclaredMethods()) {
			for (Class<?> type : method.getParameterTypes()) {
				assertFalse(type.getName().startsWith("net.citizensnpcs"), method.getName() + " takes " + type);
			}
		}
	}

	@Test
	@DisplayName("a prisoner quitting ends his leg as QUIT, and nothing else is called")
	void prisonerQuitEndsLeg() {
		Player            player = mock(Player.class);
		UUID              id     = UUID.randomUUID();
		PlayerQuitEvent   event  = mock(PlayerQuitEvent.class);
		when(player.getUniqueId()).thenReturn(id);
		when(event.getPlayer()).thenReturn(player);

		listener.onQuit(event);

		verify(transport).end(id, TransportService.End.QUIT);
		org.mockito.Mockito.verifyNoMoreInteractions(transport);
	}

	@Test
	@DisplayName("a leg cop's death goes to the wipe check")
	void escortDeath_reachesTheService() {
		CopNpc cop = mock(CopNpc.class);

		listener.onCopDeath(new CopDeathEvent(cop, null));

		verify(transport).onCopDeath(cop);
	}

	@Test
	@DisplayName("a silent death counts too: the cop is gone whether or not the city knows")
	void silentDeath_countsToo() {
		CopNpc cop = mock(CopNpc.class);

		listener.onCopDeath(new CopDeathEvent(cop, null, true, new Location(null, 1, 2, 3)));

		verify(transport).onCopDeath(cop);
	}

	@Nested
	class WithARealService {

		private TransportFixture fixture;
		private TransportService real;
		private TransportListener realListener;

		@BeforeEach
		void setUp() {
			fixture      = new TransportFixture();
			real         = fixture.service();
			realListener = new TransportListener(real);
		}

		@AfterEach
		void tearDown() {
			fixture.close();
		}

		@Test
		@DisplayName("CopDeathEvents of the driver and both escorts free the prisoner RESCUED, once, and not before")
		void escortDeath_viaCopDeathEvent_countsTowardWipe() {
			TransportLeg leg = real.start(fixture.prisoner).leg();
			assertNotNull(leg, "no leg started");

			realListener.onCopDeath(new CopDeathEvent(leg.getDriver(), null));
			realListener.onCopDeath(new CopDeathEvent(leg.getEscorts().get(0), null));
			assertTrue(fixture.released.isEmpty(), "two of three is no wipe");
			realListener.onCopDeath(new CopDeathEvent(leg.getEscorts().get(1), null));
			realListener.onCopDeath(new CopDeathEvent(leg.getEscorts().get(1), null));

			assertEquals(List.of(ReleaseReason.RESCUED), fixture.releaseReasons());
			assertFalse(real.hasLeg(fixture.prisoner.getUniqueId()));
		}

		@Test
		@DisplayName("the prisoner quitting ends the leg: cops despawned, no commit, no release")
		void quit_endsLegThroughTheRealService() {
			TransportLeg    leg   = real.start(fixture.prisoner).leg();
			PlayerQuitEvent event = mock(PlayerQuitEvent.class);
			when(event.getPlayer()).thenReturn(fixture.prisoner);
			assertNotNull(leg, "no leg started");

			realListener.onQuit(event);

			assertFalse(real.hasLeg(fixture.prisoner.getUniqueId()));
			for (CopNpc cop : leg.cops()) {
				fixture.verifyDestroyedWithMark(cop);
			}
			assertTrue(fixture.committed.isEmpty());
			assertTrue(fixture.released.isEmpty());
			verify(fixture.detainment, never()).release(any());
		}
	}
}
