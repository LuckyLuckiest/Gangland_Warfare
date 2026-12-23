package org.luckyraven.gangland.copsncrooks.npc.police.chopper;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Configurator;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.config.ChopperSettings;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopConfigProvider;
import org.luckyraven.gangland.copsncrooks.npc.police.radio.RadioRig;
import org.luckyraven.gangland.copsncrooks.wanted.WantedMessages;
import org.luckyraven.gangland.copsncrooks.wanted.evasion.ChaseArcs;
import org.luckyraven.gangland.crime.CrimeService;
import org.luckyraven.gangland.npc.radio.SquadRadio;
import org.luckyraven.keystone.logging.Logger;
import org.luckyraven.keystone.testkit.BukkitStatics;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 0.24.0: a helicopter's arrival line reaches the suspect. It was sent in the tick of the wanted announcement, whose
 * line had just started his player gap, and the second helicopter's fell under the cooldown of the first one's.
 */
@DisplayName("ChopperController - the arrival lines are heard")
class ChopperArrivalRadioTest {

	private final World             world    = mock(World.class);
	private final Player            suspect  = mock(Player.class);
	private final UUID              id       = UUID.randomUUID();
	private final CopGroup          group    = new CopGroup(id);
	private final CopConfigProvider provider = mock(CopConfigProvider.class);
	private final AtomicInteger     level    = new AtomicInteger(5);
	private final List<ChopperControllerTest.FakeBody> bodies = new ArrayList<>();

	private BukkitStatics     bukkit;
	private RadioRig          rig;
	private ChopperController controller;

	@BeforeEach
	void setUp() {
		bukkit = BukkitStatics.install();
		bukkit.statics().when(() -> Bukkit.getPlayer(id)).thenReturn(suspect);
		when(suspect.getUniqueId()).thenReturn(id);
		when(suspect.getName()).thenReturn("Raven");
		when(suspect.isOnline()).thenReturn(true);
		when(suspect.getWorld()).thenReturn(world);
		when(suspect.getLocation()).thenReturn(new Location(world, 100, 64, 100));
		when(suspect.getEyeLocation()).thenReturn(new Location(world, 100, 65.62, 100));

		rig = new RadioRig(world, suspect);
		fly("patrol", "Air One", "heavy", "Air Two");
		controller = new ChopperController(mock(JavaPlugin.class), () -> provider, mock(CopManager.class), rig.radio,
		                                   mock(ChaseArcs.class), mock(CrimeService.class), mock(WantedMessages.class),
		                                   p -> level.get(), () -> 0L, (type, centre, anchor) -> {
			// far from him: the searchlight is another line
			ChopperControllerTest.FakeBody body = new ChopperControllerTest.FakeBody(new Location(world, 100, 90, 300));
			bodies.add(body);
			return Optional.of(body);
		});
	}

	@AfterEach
	void tearDown() {
		bukkit.close();
	}

	private void fly(String first, String firstCall, String second, String secondCall) {
		ChopperSettings d = ChopperSettings.DEFAULT;
		when(provider.getChopperSettings()).thenReturn(
				new ChopperSettings(true, 3, 5, d.above(), d.orbitRadius(), d.orbitSeconds(), d.spawnDistance(),
				                    d.beamRadius(), d.health(), d.gunRange(), d.searchTimeBought(), d.crashSeconds(),
				                    d.parts(), null, type(first, firstCall), type(second, secondCall)));
	}

	private static ChopperSettings.Type type(String id, String callsign) {
		return new ChopperSettings.Type(id, "police_chopper", 100.0, callsign, 12.0, 25.0, 12.0, 30.0, 24.0);
	}

	/** The wanted announcement and the first helicopter tick, in one server tick. */
	private void wantedAndLaunch() {
		rig.radio.dispatch(group, suspect, "Dispatch_Wanted", level.get(), "SWAT");
		controller.tick(suspect, group);
	}

	@Test
	@DisplayName("level 5, both launched in the tick of the wanted announcement: Air One and Air Two are both heard, once, in that order")
	void levelFive_bothArrivalsHeard() {
		wantedAndLaunch();
		rig.pass(60);

		assertEquals(1, rig.count("is wanted in"), rig.heard.toString());
		assertEquals(List.of("[DISPATCH] Air One on station over the area.", "[DISPATCH] Air Two on station over the area."),
		             rig.heard.stream().filter(line -> line.contains("on station")).toList());
	}

	@Test
	@DisplayName("each line that is heard leaves one debug line: its key, the hunted player, how many heard it, whether he did")
	void heardLine_isLogged() {
		List<String>                             logged  = new ArrayList<>();
		org.apache.logging.log4j.core.Logger     logger  =
				(org.apache.logging.log4j.core.Logger) Logger.getLogger(SquadRadio.class);
		Level                                    before  = logger.getLevel();
		AbstractAppender                         capture = new AbstractAppender("radio-capture", null, null, true) {
			@Override
			public void append(LogEvent event) {
				logged.add(event.getMessage().getFormattedMessage());
			}
		};
		capture.start();
		Configurator.setLevel(logger.getName(), Level.DEBUG);
		logger.addAppender(capture);
		try {
			wantedAndLaunch();
			rig.pass(60);
		} finally {
			logger.removeAppender(capture);
			Configurator.setLevel(logger.getName(), before);
		}

		assertEquals(List.of("RADIO Dispatch_Wanted hunted=Raven heard=1 suspect=true",
		                     "RADIO Chopper_Up hunted=Raven heard=1 suspect=true",
		                     "RADIO Chopper_Up hunted=Raven heard=1 suspect=true"), logged);
	}

	@Test
	@DisplayName("two helicopters of one callsign (a cops.yml without types): the arrival is said once, not twice")
	void sameCallsign_saidOnce() {
		fly("a", "Air One", "b", "Air One");

		wantedAndLaunch();
		rig.pass(60);

		assertEquals(1, rig.count("Air One on station"), rig.heard.toString());
	}

	@Test
	@DisplayName("a helicopter lost before its line is due never reports on station; the other one still does")
	void lostBeforeTheLine_silent() {
		wantedAndLaunch();
		bodies.get(0).alive = false;
		rig.pass(60);

		assertEquals(0, rig.count("Air One on station"), rig.heard.toString());
		assertEquals(1, rig.count("Air Two on station"), rig.heard.toString());
	}
}
