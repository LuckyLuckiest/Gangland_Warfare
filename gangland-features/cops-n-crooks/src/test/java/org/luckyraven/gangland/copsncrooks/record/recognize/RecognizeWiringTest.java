package org.luckyraven.gangland.copsncrooks.record.recognize;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.config.RecordModuleConfig;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentRegistry;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentState;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.patrol.PatrolManager;
import org.luckyraven.gangland.copsncrooks.npc.police.radio.CopRadio;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.core.wanted.WantedCause;
import org.luckyraven.gangland.core.wanted.WantedStars;
import org.luckyraven.gangland.copsncrooks.record.CriminalRecord;
import org.luckyraven.gangland.copsncrooks.record.RecordMessages;
import org.luckyraven.gangland.copsncrooks.record.RecordSettings;
import org.luckyraven.gangland.data.region.PlaceNames;
import org.luckyraven.keystone.bean.Bean;
import org.luckyraven.keystone.bean.Configuration;
import org.luckyraven.keystone.bean.Phase;
import org.luckyraven.keystone.bean.Qualifier;
import org.luckyraven.keystone.testkit.BukkitStatics;

import java.lang.reflect.Method;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 0.22.0 lane recognized: the two tick beans are appended to {@link RecordModuleConfig} (still a CONFIG-phase
 * {@code @Configuration}) and are wired to the live server: online players from Bukkit, the cops of {@code CopManager}
 * and {@code PatrolManager}, the held states of the {@code DetainmentRegistry}, the standoff clock of {@code CopRadio}.
 */
@DisplayName("RecordModuleConfig - recognized lane beans")
class RecognizeWiringTest {

	private static final long RADIO_NOW = 7_000L;

	private BukkitStatics     bukkit;
	private RecognizeFixture  f;
	private CopManager        copManager;
	private PatrolManager     patrol;
	private DetainmentRegistry detainments;
	private CopRadio          radio;
	private WantedStars       stars;
	private final RecordModuleConfig config = new RecordModuleConfig();

	@BeforeEach
	void setUp() {
		bukkit      = BukkitStatics.install();
		f           = new RecognizeFixture();
		copManager  = mock(CopManager.class);
		patrol      = mock(PatrolManager.class);
		detainments = mock(DetainmentRegistry.class);
		radio       = mock(CopRadio.class);
		stars       = mock(WantedStars.class);
		when(radio.now()).thenReturn(RADIO_NOW);
		when(stars.raise(any(), anyInt(), any())).thenReturn(1);
		when(detainments.getState(any())).thenReturn(DetainmentState.NORMAL);
		bukkit.statics().when(Bukkit::getOnlinePlayers).thenAnswer(invocation -> f.online);
	}

	@AfterEach
	void tearDown() {
		bukkit.close();
	}

	private RecognitionTick recognitionBean() {
		return config.recognitionTick(f.plugin, f.users, stars, f.fx.record, () -> f.fx.settings, f.messages, f.places,
		                              copManager, patrol, detainments);
	}

	private DeadOrAlive deadOrAliveBean() {
		return config.deadOrAlive(f.plugin, f.users, f.fx.record, () -> f.fx.settings, f.messages, f.places, copManager,
		                          radio);
	}

	@Test
	@DisplayName("RecordModuleConfig stays a CONFIG-phase @Configuration after the append")
	void stillAConfigPhaseConfiguration() {
		Configuration annotation = RecordModuleConfig.class.getAnnotation(Configuration.class);

		assertNotNull(annotation);
		assertEquals(Phase.CONFIG, annotation.phase());
	}

	@Test
	@DisplayName("recognitionTick and deadOrAlive are @Bean methods; the online UserManager is the @Qualifier(\"online\") one")
	void twoBeans() throws NoSuchMethodException {
		Method recognition = RecordModuleConfig.class.getMethod("recognitionTick", org.bukkit.plugin.java.JavaPlugin.class,
		                                                        UserManager.class, WantedStars.class,
		                                                        CriminalRecord.class, RecordSettings.Source.class,
		                                                        RecordMessages.class, PlaceNames.class, CopManager.class,
		                                                        PatrolManager.class, DetainmentRegistry.class);
		Method dead = RecordModuleConfig.class.getMethod("deadOrAlive", org.bukkit.plugin.java.JavaPlugin.class,
		                                                 UserManager.class, CriminalRecord.class,
		                                                 RecordSettings.Source.class, RecordMessages.class,
		                                                 PlaceNames.class, CopManager.class, CopRadio.class);

		for (Method method : List.of(recognition, dead)) {
			assertTrue(method.isAnnotationPresent(Bean.class), method.getName() + " is not a @Bean");
			Qualifier qualifier = method.getParameters()[1].getAnnotation(Qualifier.class);
			assertNotNull(qualifier, method.getName() + " users parameter has no @Qualifier");
			assertEquals("online", qualifier.value());
		}
	}

	@Test
	@DisplayName("the recognition bean ticks the online players: a squad cop from CopManager.liveCops() recognizes him")
	void recognitionBean_usesLiveCops() {
		f.crime("Market", 150);
		CopNpc cop = f.cop("Officer Bob", 10.0, f.world);
		when(copManager.liveCops()).thenReturn(List.of(cop));
		when(patrol.beatCops()).thenReturn(List.of());

		recognitionBean().tick();

		verify(stars).raise(f.user, 1, WantedCause.RECOGNIZED);
	}

	@Test
	@DisplayName("the recognition bean also sees beat cops (PatrolManager.beatCops()): the patrol cop of the page")
	void recognitionBean_usesBeatCops() {
		f.crime("Market", 150);
		CopNpc cop = f.cop("Patrol Pat", 10.0, f.world);
		when(copManager.liveCops()).thenReturn(List.of());
		when(patrol.beatCops()).thenReturn(List.of(cop));

		recognitionBean().tick();

		verify(stars).raise(f.user, 1, WantedCause.RECOGNIZED);
	}

	@Test
	@DisplayName("the recognition bean never recognizes a cuffed, in-transit or jailed player (DetainmentRegistry state != NORMAL)")
	void recognitionBean_skipsHeldPlayers() {
		f.crime("Market", 150);
		CopNpc cop = f.cop("Officer Bob", 10.0, f.world);
		when(copManager.liveCops()).thenReturn(List.of(cop));
		when(patrol.beatCops()).thenReturn(List.of());
		when(detainments.getState(RecognizeFixture.STEVE)).thenReturn(DetainmentState.HANDCUFFED);

		recognitionBean().tick();

		verifyNoInteractions(stars);
	}

	@Test
	@DisplayName("the Dead-or-Alive bean flags the target's cops from copManager.getCopsForPlayer")
	void deadOrAliveBean_flagsCops() {
		RecognizeFixture.setLevel(f.wanted, 3);
		f.crime("Market", 1000);
		CopNpc cop = f.cop("Officer Bob", 10.0, f.world);
		when(copManager.getCopsForPlayer(RecognizeFixture.STEVE)).thenReturn(List.of(cop));

		deadOrAliveBean().tick();

		verify(cop).setCombatForced(true);
	}

	@Test
	@DisplayName("the Dead-or-Alive bean asks the group about a standoff on the radio clock (CopRadio.now), not the wall clock")
	void deadOrAliveBean_usesTheRadioClock() {
		RecognizeFixture.setLevel(f.wanted, 3);
		f.crime("Market", 1000);
		CopNpc   cop   = f.cop("Officer Bob", 10.0, f.world);
		CopGroup group = mock(CopGroup.class);
		when(group.isStandoff(RADIO_NOW)).thenReturn(true);
		when(copManager.getCopsForPlayer(RecognizeFixture.STEVE)).thenReturn(List.of(cop));
		when(copManager.groupOf(RecognizeFixture.STEVE)).thenReturn(group);

		deadOrAliveBean().tick();

		verify(group).isStandoff(RADIO_NOW);
		verify(cop, never()).setCombatForced(anyBoolean());
	}
}
