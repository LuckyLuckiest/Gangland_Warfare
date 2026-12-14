package org.luckyraven.gangland.turf.listener;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.CleanupMode;
import org.junit.jupiter.api.io.TempDir;
import org.luckyraven.gangland.file.configuration.Settings;
import org.luckyraven.gangland.turf.capture.CaptureEligibility;
import org.luckyraven.gangland.turf.capture.CaptureRules;
import org.luckyraven.gangland.turf.capture.CaptureSettings;
import org.luckyraven.gangland.turf.config.TurfMessages;
import org.luckyraven.gangland.turf.contract.TurfMessageContract;
import org.luckyraven.gangland.turf.data.CuboidRegion;
import org.luckyraven.gangland.turf.data.Turf;
import org.luckyraven.gangland.turf.events.TurfEnterEvent;
import org.luckyraven.gangland.turf.manager.TurfManager;
import org.luckyraven.gangland.turf.support.CaptureFixtures;
import org.luckyraven.gangland.turf.support.FakeGangLookup;
import org.luckyraven.gangland.turf.support.FakeUserLookup;
import org.luckyraven.gangland.turf.support.TurfTextFixture;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * TR-16 / D-18: the shipped enter warning for a gang at its turf cap. Pins what is already built; adds nothing.
 */
@DisplayName("TurfCaptureFeedbackListener - the shipped over-cap enter warning (TR-16, D-18)")
class TurfCaptureFeedbackListenerOverCapTest {

	@TempDir(cleanup = CleanupMode.NEVER)
	Path tempDir;

	private MockedStatic<Settings> staticSettings;
	private FakeGangLookup         gangs;
	private FakeUserLookup         users;
	private TurfMessages           text;
	private Player                player;
	private final CaptureSettings  capture = CaptureFixtures.settings(180, 15, 15, 10, new int[]{25}, 90, 90);

	@BeforeEach
	void setUp() throws IOException {
		staticSettings = TurfTextFixture.stubMoneySymbol();
		gangs          = new FakeGangLookup();
		users          = new FakeUserLookup();
		text           = TurfTextFixture.messages(tempDir, mock(TurfMessageContract.class));
		player         = CaptureFixtures.player();
		gangs.register(CaptureFixtures.gang(1));
		gangs.register(CaptureFixtures.gang(7));
		users.register(player, CaptureFixtures.userInGang(1));
	}

	@AfterEach
	void tearDown() {
		staticSettings.close();
	}

	private TurfCaptureFeedbackListener listener(int owned, int cap) {
		CaptureEligibility eligibility = new CaptureEligibility(gangs, capture, () -> CaptureRules.LEGACY, id -> 0L,
		                                                        id -> cap, id -> owned);
		return new TurfCaptureFeedbackListener(mock(TurfManager.class), gangs, users, eligibility, text);
	}

	private static Turf docks() {
		return new Turf(5, "Docks", new CuboidRegion("world", 0, 0, 10, 10), 7, BigDecimal.TEN, 0L, 0L);
	}

	@Test
	@DisplayName("overCapGang_toldOnEnter: a gang at its cap entering a rival turf gets one shielded line")
	void overCapGang_toldOnEnter() {
		listener(2, 2).onEnter(new TurfEnterEvent(player, docks()));

		ArgumentCaptor<String> line = ArgumentCaptor.forClass(String.class);
		verify(player, times(1)).sendMessage(line.capture());
		assertTrue(
				ChatColor.stripColor(line.getValue()).contains("shielded: your gang already holds its turf cap"),
				line.getValue());
	}

	@Test
	@DisplayName("a gang under its cap entering an attackable rival turf is told nothing (Presence_Seconds 0)")
	void underCapGang_silent() {
		listener(1, 2).onEnter(new TurfEnterEvent(player, docks()));

		verify(player, never()).sendMessage(anyString());
	}
}
