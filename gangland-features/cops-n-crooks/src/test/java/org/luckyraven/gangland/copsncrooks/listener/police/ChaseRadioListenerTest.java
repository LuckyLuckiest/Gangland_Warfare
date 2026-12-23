package org.luckyraven.gangland.copsncrooks.listener.police;

import net.citizensnpcs.api.npc.NPC;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.events.police.CuffedEvent;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.radio.ChaseCalls;
import org.luckyraven.gangland.copsncrooks.npc.police.radio.RadioRig;
import org.luckyraven.gangland.events.vehicle.CarExitEvent;
import org.luckyraven.gangland.events.vehicle.CarSpikedEvent;
import org.luckyraven.keystone.bean.listener.ListenerHandler;
import org.luckyraven.keystone.testkit.BukkitStatics;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** 0.24.0: Suspect_Bailed, Spikes_Hit and In_Custody reach the suspect's chat, whatever else is said in that tick. */
@DisplayName("ChaseRadioListener - the event-driven lines are heard")
class ChaseRadioListenerTest {

	private final World             world      = mock(World.class);
	private final Player            suspect    = mock(Player.class);
	private final UUID              id         = UUID.randomUUID();
	private final Entity            car        = mock(Entity.class);
	private final DetainmentService detainment = mock(DetainmentService.class);
	private final Set<CopNpc>       witnesses  = new HashSet<>();

	private CopGroup           group = new CopGroup(id);
	private BukkitStatics      bukkit;
	private RadioRig           rig;
	private ChaseRadioListener listener;

	@BeforeEach
	void setUp() {
		bukkit = BukkitStatics.install();
		bukkit.statics().when(() -> Bukkit.getPlayer(id)).thenReturn(suspect);
		when(suspect.getUniqueId()).thenReturn(id);
		when(suspect.getName()).thenReturn("Raven");
		when(suspect.isOnline()).thenReturn(true);
		when(suspect.getLocation()).thenReturn(at(0));
		rig      = new RadioRig(world, suspect);
		listener = new ChaseRadioListener(new ChaseCalls(rig.radio, player -> group, p -> "vehicle",
		                                                 (cop, p) -> witnesses.contains(cop)), detainment);
	}

	@AfterEach
	void tearDown() {
		bukkit.close();
	}

	private Location at(double x) {
		return new Location(world, x, 64, 0);
	}

	private CopNpc cop(double x) {
		CopNpc       cop  = mock(CopNpc.class);
		LivingEntity body = mock(LivingEntity.class);
		when(body.getLocation()).thenReturn(at(x));
		when(cop.getEntity()).thenReturn(body);
		when(cop.getNpc()).thenReturn(mock(NPC.class));
		when(cop.isValid()).thenReturn(true);
		return cop;
	}

	private void bails() {
		listener.onCarExit(new CarExitEvent(suspect, car, false));
	}

	private void hitsSpikes() {
		listener.onCarSpiked(new CarSpikedEvent(suspect, car, at(0), 0.5, 50));
	}

	@Test
	@DisplayName("he leaves his car: the cop who sees him says so a tick later, past the line said in that tick")
	void bailed_isHeard() {
		group.add(cop(5));
		CopNpc witness = cop(40);
		witnesses.add(witness);
		group.add(witness);

		rig.busy(group, suspect);
		bails();
		rig.pass(1);

		assertTrue(rig.heard("Suspect_Bailed"), rig.heard.toString());
	}

	@Test
	@DisplayName("nobody sees him, or no chase: silent")
	void bailedUnseen_silent() {
		group.add(cop(5));
		bails();
		rig.pass(1);
		assertFalse(rig.heard("Suspect_Bailed"), "a cop who does not see him: " + rig.heard);

		CopNpc witness = cop(5);
		witnesses.add(witness);
		group.add(witness);
		CopGroup chase = group;
		group = null;
		bails();
		rig.pass(1);
		assertFalse(rig.heard("Suspect_Bailed"), "no chase: " + rig.heard);

		group = chase;
		bails();
		rig.pass(1);
		assertTrue(rig.heard("Suspect_Bailed"), "the same scene with a chase: " + rig.heard);
	}

	@Test
	@DisplayName("a cop who takes him out, a death at the wheel and a car he got into again are no bail")
	void takenOutDeadOrSeatedAgain_silent() {
		CopNpc witness = cop(5);
		witnesses.add(witness);
		group.add(witness);

		when(detainment.isLeavingVehicle(suspect)).thenReturn(true);
		bails();
		rig.pass(1);
		when(detainment.isLeavingVehicle(suspect)).thenReturn(false);
		when(suspect.isDead()).thenReturn(true);
		bails();
		rig.pass(1);
		when(suspect.isDead()).thenReturn(false);
		when(suspect.getVehicle()).thenReturn(car);
		bails();
		rig.pass(1);

		assertFalse(rig.heard("Suspect_Bailed"), rig.heard.toString());
	}

	@Test
	@DisplayName("spikes: the squad's leader says it at once, heard around the driver however far the leader is")
	void spikes_isHeard() {
		group.add(cop(300));
		rig.busy(group, suspect);
		hitsSpikes();

		assertTrue(rig.heard("Spikes_Hit"), rig.heard.toString());
	}

	@Test
	@DisplayName("spikes with no cop left to say it: dispatch does; without a chase nobody")
	void spikesWithoutACop_dispatchSaysIt() {
		hitsSpikes();
		assertTrue(rig.heard("Spikes_Hit"), rig.heard.toString());
		assertEquals(1, rig.count("[DISPATCH]"), rig.heard.toString());

		group = null;
		hitsSpikes();
		assertEquals(1, rig.heard.size(), rig.heard.toString());
	}

	@Test
	@DisplayName("the cuffs are on: the cop says it at once, his squad's or on his own; cuffs that did not go on are silent")
	void custody_isHeard() {
		CopNpc cop = cop(1);
		listener.onCuffed(new CuffedEvent(cop, suspect, 2.0, 3));
		assertFalse(rig.heard("In_Custody"), "he is not cuffed: " + rig.heard);

		when(detainment.isRestrained(suspect)).thenReturn(true);
		listener.onCuffed(new CuffedEvent(cop, suspect, 2.0, 3));
		assertTrue(rig.heard("In_Custody"), "a cop without a squad: " + rig.heard);

		when(cop.getGroup()).thenReturn(group);
		rig.pass(30);
		rig.busy(group, suspect);
		listener.onCuffed(new CuffedEvent(cop, suspect, 2.0, 3));
		assertEquals(3, rig.heard.size(), rig.heard.toString());
	}

	@Test
	@DisplayName("a @ListenerHandler whose handlers run at MONITOR, after the cuffs go on")
	void handlersAtMonitor() throws NoSuchMethodException {
		assertTrue(ChaseRadioListener.class.isAnnotationPresent(ListenerHandler.class));
		assertEquals(EventPriority.MONITOR, ChaseRadioListener.class.getMethod("onCuffed", CuffedEvent.class)
		                                                            .getAnnotation(EventHandler.class).priority());
	}
}
