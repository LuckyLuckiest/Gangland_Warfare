package org.luckyraven.gangland.copsncrooks.npc.police.roadblock;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.radio.ChaseCalls;
import org.luckyraven.gangland.copsncrooks.npc.police.radio.RadioRig;
import org.luckyraven.gangland.data.region.PlaceNames;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** 0.24.0: a barrier is announced on the radio and the suspect hears it; a spike strip is not given away. */
@DisplayName("RoadblockService - Roadblock_Set is heard")
class RoadblockRadioTest {

	private RoadblockFixture fx;
	private Player           suspect;
	private CopGroup         group;
	private RadioRig         rig;

	@BeforeEach
	void setUp() {
		fx      = new RoadblockFixture();
		suspect = fx.suspect();
		group   = new CopGroup(suspect.getUniqueId());
		rig     = new RadioRig(fx.world, suspect);

		PlaceNames places = mock(PlaceNames.class);
		when(places.locate(any())).thenAnswer(inv -> Optional.ofNullable(inv.<Location>getArgument(0)).map(at -> "X" + at.getBlockX()));
		rig.radio.setPlaceNames(places);
		fx.service.setOnBarrier(new ChaseCalls(rig.radio, id -> group, p -> "vehicle", (cop, p) -> true)::roadblock);
	}

	@AfterEach
	void tearDown() {
		fx.close();
	}

	@Test
	@DisplayName("%place% is where the barrier stands, not where he is, and a line said in the same tick does not swallow it")
	void barrier_isHeard() {
		rig.busy(group, suspect);
		assertEquals(RoadblockService.Decision.BARRIER, fx.drive(suspect));
		rig.pass(30);

		assertTrue(rig.heard("Roadblock_Set"), rig.heard.toString());
		assertEquals(1, rig.count("near X140."), rig.heard.toString());
	}

	@Test
	@DisplayName("a spike strip is laid without a word")
	void spikeStrip_silent() {
		fx.stars = 4;
		assertEquals(RoadblockService.Decision.SPIKE, fx.drive(suspect));
		rig.pass(30);

		assertFalse(rig.heard("Roadblock_Set"), rig.heard.toString());
	}
}
