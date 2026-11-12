package org.luckyraven.gangland.copsncrooks.record.recognize;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.record.RecordFixture;
import org.luckyraven.gangland.copsncrooks.record.RecordSettings;
import org.luckyraven.gangland.core.wanted.WantedCause;
import org.luckyraven.gangland.core.wanted.WantedStars;

import java.util.List;
import java.util.function.Consumer;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * P-RECOG-3 (0.22.0 lane recognized): thresholds at or below 0, or {@code Record.Enabled: false}, switch both ticks off;
 * the settings are read on every tick, so a reload switches them back on.
 */
@DisplayName("Recognized / Dead or Alive - the off switches (P-RECOG-3)")
class RecognizeOffSwitchTest {

	private RecognizeFixture f;
	private WantedStars      stars;
	private CopManager       copManager;
	private CopNpc           chaser;
	private RecognitionTick  recognition;
	private DeadOrAlive      deadOrAlive;

	@BeforeEach
	void setUp() {
		f          = new RecognizeFixture();
		stars      = mock(WantedStars.class);
		copManager = mock(CopManager.class);
		when(stars.raise(any(), anyInt(), any())).thenReturn(1);

		recognition = new RecognitionTick(f.plugin, () -> f.online, f.users, stars, f.fx.record, () -> f.fx.settings,
		                                  f.messages, f.places, () -> f.cops, id -> false, f.clock::get);
		deadOrAlive = new DeadOrAlive(f.plugin, () -> f.online, f.users, f.fx.record, () -> f.fx.settings, f.messages,
		                              f.places, copManager, () -> 5_000L);

		chaser = f.cop("Officer Bob", 10.0, f.world);
		f.cops.add(chaser);
		when(copManager.getCopsForPlayer(RecognizeFixture.STEVE)).thenReturn(List.of(chaser));
		f.crime("Market", 2000);
	}

	private void ticksAreInert() {
		RecognizeFixture.setLevel(f.wanted, 0);
		recognition.tick();
		RecognizeFixture.setLevel(f.wanted, 3);
		deadOrAlive.tick();

		verifyNoInteractions(stars);
		verify(chaser, never()).setCombatForced(anyBoolean());
		verify(f.player, never()).sendMessage(anyString());
		verify(f.player, never()).sendTitle(anyString(), anyString(), anyInt(), anyInt(), anyInt());
	}

	@Test
	@DisplayName("Recognized 0 and Dead_Or_Alive 0 -> both ticks inert, even with a record and a cop in sight")
	void zeroThresholdsSwitchOff() {
		f.fx.settings = RecordFixture.with(true, 10.0, 0, 0, 0.25, 1.0);

		ticksAreInert();
	}

	@Test
	@DisplayName("negative thresholds switch both off")
	void negativeThresholdsSwitchOff() {
		f.fx.settings = RecordFixture.with(true, 10.0, -1, -1, 0.25, 1.0);

		ticksAreInert();
	}

	@Test
	@DisplayName("Record.Enabled false -> both ticks inert")
	void disabledRecordSwitchesOff() {
		f.fx.settings = RecordFixture.with(false, 10.0, 1000, 10000, 0.25, 1.0);

		ticksAreInert();
	}

	@Test
	@DisplayName("a player with no record at all is not recognized when the threshold is 0 (0 >= 0 must not fire)")
	void zeroThreshold_noRecord_notRecognized() {
		f.fx.record.serve(RecognizeFixture.STEVE);
		f.fx.settings = RecordFixture.with(true, 10.0, 0, 10000, 0.25, 1.0);

		recognition.tick();

		verifyNoInteractions(stars);
	}

	@Test
	@DisplayName("a reload that restores the thresholds switches both ticks back on (settings read every tick)")
	void settingsAreReadEveryTick() {
		Consumer<RecordSettings> set = settings -> f.fx.settings = settings;
		set.accept(RecordFixture.with(true, 10.0, 0, 0, 0.25, 1.0));
		recognition.tick();
		deadOrAlive.tick();
		verifyNoInteractions(stars);

		set.accept(RecordFixture.spec());
		f.crime("Market", 1000);
		RecognizeFixture.setLevel(f.wanted, 0);
		recognition.tick();
		RecognizeFixture.setLevel(f.wanted, 3);
		deadOrAlive.tick();

		verify(stars).raise(f.user, 1, WantedCause.RECOGNIZED);
		verify(chaser).setCombatForced(true);
	}
}
