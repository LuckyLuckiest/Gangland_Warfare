package org.luckyraven.gangland.copsncrooks.npc.police.state.behavior;

import net.citizensnpcs.api.npc.NPC;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopConfigProvider;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.patrol.PatrolServices;
import org.luckyraven.gangland.copsncrooks.npc.police.perception.CopPerception;
import org.luckyraven.gangland.copsncrooks.npc.police.radio.RadioRig;
import org.luckyraven.gangland.copsncrooks.npc.police.spawn.CopSpawnManager;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopBehavior;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopBehaviorFactory;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CuffLockRegistry;
import org.luckyraven.gangland.npc.RetreatSettings;
import org.luckyraven.keystone.testkit.BukkitStatics;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** 0.24.0: the cop who takes the driver out and cuffs him says both, and the suspect hears both. */
@DisplayName("CuffingBehavior - Out_Of_Car and Cuffing are heard")
class CuffingRadioTest {

	private static final int AI_TICKS = 10;

	private final World             world      = mock(World.class);
	private final Player            suspect    = mock(Player.class);
	private final UUID              id         = UUID.randomUUID();
	private final CopNpc            cop        = mock(CopNpc.class);
	private final DetainmentService detainment = mock(DetainmentService.class);
	private final Entity            car        = mock(Entity.class);
	private final CopGroup          group      = new CopGroup(id);

	private Entity          seat;
	private BukkitStatics   bukkit;
	private RadioRig        rig;
	private CuffingBehavior behavior;

	@BeforeEach
	void setUp() {
		bukkit = BukkitStatics.install();
		bukkit.statics().when(() -> Bukkit.getPlayer(id)).thenReturn(suspect);
		when(suspect.getUniqueId()).thenReturn(id);
		when(suspect.getName()).thenReturn("Raven");
		when(suspect.isOnline()).thenReturn(true);
		when(suspect.getLocation()).thenReturn(new Location(world, 0, 64, 0));
		when(suspect.getVehicle()).thenAnswer(inv -> seat);

		NPC          npc  = mock(NPC.class);
		LivingEntity body = mock(LivingEntity.class);
		when(npc.getUniqueId()).thenReturn(UUID.randomUUID());
		when(body.getLocation()).thenReturn(new Location(world, 1, 64, 0));
		when(cop.getNpc()).thenReturn(npc);
		when(cop.getEntity()).thenReturn(body);
		when(cop.isValid()).thenReturn(true);
		when(cop.getGroup()).thenReturn(group);
		when(cop.getTargetPlayerId()).thenReturn(id);
		when(cop.distanceTo(suspect)).thenReturn(1.0);
		when(cop.hasLineOfSight(suspect)).thenReturn(true);

		when(detainment.carType(car)).thenReturn(Optional.of("sports_car"));
		when(detainment.takeOutOfVehicle(suspect, "cuffing")).thenAnswer(inv -> {
			seat = null;
			return true;
		});

		rig      = new RadioRig(world, suspect);
		behavior = new CuffingBehavior(3.0, 3, 10, AI_TICKS, new CuffLockRegistry(), detainment, player -> false, rig.radio);
		behavior.onEnter(cop);
	}

	@AfterEach
	void tearDown() {
		bukkit.close();
	}

	private void tick() {
		behavior.tick(cop);
		rig.pass(AI_TICKS);
	}

	@Test
	@DisplayName("out of the car, then the cuffs half a second later: both heard, once each, though the squad is talking")
	void takenOut_thenCuffing_bothHeard() {
		seat = car;
		tick();
		assertFalse(rig.heard("Cuffing"), "he still sits in his car");
		rig.busy(group, suspect);
		tick();
		assertTrue(rig.heard("Out_Of_Car"), rig.heard.toString());
		tick();
		tick();

		assertTrue(rig.heard("Cuffing"), rig.heard.toString());
		assertEquals(3, rig.heard.size(), "the line in the way and one each: " + rig.heard);
	}

	@Test
	@DisplayName("P1: seated again before every tick, both lines are said, and neither repeats")
	void seatedAgainEveryTick_saidOnce() {
		for (int i = 0; i < 10; i++) {
			seat = car;
			tick();
		}

		assertTrue(rig.heard("Out_Of_Car"), rig.heard.toString());
		assertTrue(rig.heard("Cuffing"), rig.heard.toString());
		assertEquals(2, rig.heard.size(), rig.heard.toString());
	}

	@Test
	@DisplayName("a suspect on foot hears only the cuffing line, once per wind-up")
	void onFoot_onlyCuffing() {
		rig.busy(group, suspect);
		tick();
		tick();

		assertTrue(rig.heard("Cuffing"), rig.heard.toString());
		assertFalse(rig.heard("Out_Of_Car"), rig.heard.toString());
		assertEquals(2, rig.heard.size(), rig.heard.toString());
	}

	@Test
	@DisplayName("the CUFFING behaviour every spawned cop gets from CopBehaviorFactory speaks on the patrol services' radio")
	void factoryBuiltBehaviour_isHeard() {
		CopConfigProvider provider = mock(CopConfigProvider.class);
		when(provider.getAiTickRate()).thenReturn(AI_TICKS);
		when(provider.getCuffCooldownTicks()).thenReturn(100);
		when(provider.getCuffRadius()).thenReturn(3.0);
		when(provider.getRetreatSettings()).thenReturn(RetreatSettings.DEFAULT);
		PatrolServices services = mock(PatrolServices.class);
		when(services.radio()).thenReturn(rig.radio);
		CopBehavior cuffing = new CopBehaviorFactory(provider, () -> mock(CopSpawnManager.class), detainment,
		                                             new CuffLockRegistry(), player -> false, new CopPerception(), services)
				.createBehaviors().get(CopState.CUFFING);
		cuffing.onEnter(cop);

		seat = car;
		for (int i = 0; i < 3; i++) {
			cuffing.tick(cop);
			rig.pass(AI_TICKS);
		}

		assertTrue(rig.heard("Out_Of_Car"), rig.heard.toString());
		assertTrue(rig.heard("Cuffing"), rig.heard.toString());
	}

	@Test
	@DisplayName("taken off a horse is not out of a car")
	void takenOffAHorse_noCarLine() {
		seat = mock(Entity.class);
		when(detainment.carType(seat)).thenReturn(Optional.empty());
		tick();
		tick();
		tick();

		assertFalse(rig.heard("Out_Of_Car"), rig.heard.toString());
		assertTrue(rig.heard("Cuffing"), rig.heard.toString());
	}

	@Test
	@DisplayName("a beat cop, who has no squad, is heard too")
	void copWithoutAGroup_isHeard() {
		when(cop.getGroup()).thenReturn(null);
		seat = car;
		tick();
		tick();
		tick();

		assertTrue(rig.heard("Out_Of_Car"), rig.heard.toString());
		assertTrue(rig.heard("Cuffing"), rig.heard.toString());
	}
}
