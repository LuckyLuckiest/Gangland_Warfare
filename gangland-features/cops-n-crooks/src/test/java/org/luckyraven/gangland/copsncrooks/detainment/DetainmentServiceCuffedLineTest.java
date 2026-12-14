package org.luckyraven.gangland.copsncrooks.detainment;

import com.cryptomorin.xseries.XPotion;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.message.DetainmentMessageContract;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.jail.JailService;
import org.luckyraven.gangland.copsncrooks.support.FakeRepository;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.luckyraven.keystone.util.ActionBarManager;
import org.luckyraven.keystone.util.ChatUtil;
import org.mockito.MockedStatic;

import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;

/** P-CR04-1: the restraint tick of a cuffed player sends the wired cuffed line; the old text stays the default. */
@DisplayName("DetainmentService.setCuffedLine - the line tickVisuals sends while cuffed")
class DetainmentServiceCuffedLineTest {

	private static final UUID PLAYER_ID = UUID.fromString("00000000-0000-0000-0000-0000000000e1");

	private BukkitStatics                  bukkit;
	private MockedStatic<ActionBarManager> actionBar;
	private MockedStatic<ChatUtil>         chat;
	private MockedStatic<XPotion>          xpotion;
	private DetainmentRegistry             registry;
	private DetainmentService              service;
	private Player                        player;

	@BeforeEach
	void setUp() {
		bukkit    = BukkitStatics.install();
		actionBar = mockStatic(ActionBarManager.class);
		chat      = mockStatic(ChatUtil.class);
		xpotion   = mockStatic(XPotion.class);
		xpotion.when(() -> XPotion.of(any(String.class))).thenReturn(Optional.empty());
		registry = new DetainmentRegistry(new FakeRepository<>(), new JailRegistry());
		DetainmentMessageContract messages = mock(DetainmentMessageContract.class);
		when(messages.handcuffedRestraintTick()).thenReturn("OLD-TICK");
		when(messages.jailedRestraintTick()).thenReturn("JAILED-TICK");
		service = new DetainmentService(mock(JavaPlugin.class), registry, mock(JailService.class), new JailRegistry(),
		                                messages, "gangland");
		player = mock(Player.class);
		when(player.getUniqueId()).thenReturn(PLAYER_ID);
		when(player.isOnline()).thenReturn(true);
		when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);
	}

	@AfterEach
	void tearDown() {
		xpotion.close();
		chat.close();
		actionBar.close();
		bukkit.close();
	}

	private void verifySent(String text) {
		actionBar.verify(() -> ActionBarManager.send(any(), eq(player), eq(text), eq(25L)), times(1));
	}

	@Test
	@DisplayName("a wired cuffed line replaces the bare restraint text while HANDCUFFED")
	void cuffedLine_isSentWhileHandcuffed() {
		registry.setState(PLAYER_ID, DetainmentState.HANDCUFFED);
		service.setCuffedLine(p -> "CUFFED-LINE");

		service.tickVisuals(player);

		verifySent("CUFFED-LINE");
	}

	@Test
	@DisplayName("a null line (he is mid break-free, the progress bar owns the slot) sends nothing at all")
	void nullLine_sendsNothing() {
		registry.setState(PLAYER_ID, DetainmentState.HANDCUFFED);
		service.setCuffedLine(p -> null);

		service.tickVisuals(player);

		actionBar.verify(() -> ActionBarManager.send(any(), eq(player), any(), eq(25L)), never());
	}

	@Test
	@DisplayName("with nothing wired the old handcuffedRestraintTick text is still sent")
	void defaultIsTheOldTick() {
		registry.setState(PLAYER_ID, DetainmentState.HANDCUFFED);

		service.tickVisuals(player);

		verifySent("OLD-TICK");
	}

	@Test
	@DisplayName("a JAILED player keeps the jailed restraint text; the cuffed line is for cuffs only")
	void jailedKeepsItsText() {
		registry.setState(PLAYER_ID, DetainmentState.JAILED);
		service.setCuffedLine(p -> "CUFFED-LINE");

		service.tickVisuals(player);

		verifySent("JAILED-TICK");
	}
}
