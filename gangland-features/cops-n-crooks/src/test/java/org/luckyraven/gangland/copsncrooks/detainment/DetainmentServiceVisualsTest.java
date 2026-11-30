package org.luckyraven.gangland.copsncrooks.detainment;

import com.cryptomorin.xseries.XPotion;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitScheduler;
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
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * P-JAIL-2: Slowness and Blindness apply only while HANDCUFFED (cuffed or in transit). Once JAILED they are removed
 * and never re-applied, whichever path asks for them ({@code jail}, {@code setState}, {@code tickVisuals},
 * {@code handleJoin}, {@code handleRespawn}), unless {@code Jail.Visuals.Blind_In_Jail} is true (0.21.8 behaviour).
 * Docket T-1041: {@code tickVisuals} re-applied them on every restrained event, undoing any arrival-only clear.
 */
@DisplayName("DetainmentService - visuals only while handcuffed (P-JAIL-2)")
class DetainmentServiceVisualsTest {

	private static final UUID PLAYER_ID = UUID.fromString("00000000-0000-0000-0000-0000000000b1");

	private BukkitStatics                  bukkit;
	private MockedStatic<ActionBarManager> actionBar;
	private MockedStatic<ChatUtil>         chat;
	private MockedStatic<XPotion>          xpotion;
	private DetainmentRegistry             registry;
	private DetainmentService              service;
	private Player                         player;
	private PotionEffectType               slowness;
	private PotionEffectType               blindness;

	@BeforeEach
	void setUp() {
		bukkit    = BukkitStatics.install();
		actionBar = mockStatic(ActionBarManager.class);
		chat      = mockStatic(ChatUtil.class);
		BukkitScheduler scheduler = mock(BukkitScheduler.class);
		// run the task at once, so a handler that re-applies the visuals from its scheduled lambda is seen too
		when(scheduler.runTask(any(Plugin.class), any(Runnable.class))).thenAnswer(invocation -> {
			invocation.<Runnable>getArgument(1).run();
			return null;
		});
		bukkit.statics().when(Bukkit::getScheduler).thenReturn(scheduler);

		registry = new DetainmentRegistry(new FakeRepository<>(), new JailRegistry());
		service  = new DetainmentService(mock(JavaPlugin.class), registry, mock(JailService.class), new JailRegistry(),
		                                 mock(DetainmentMessageContract.class), "gangland");

		player = mock(Player.class);
		when(player.getUniqueId()).thenReturn(PLAYER_ID);
		when(player.isOnline()).thenReturn(true);
		when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);

		// XPotion resolves its PotionEffectType once, when the enum loads, and only a running server has registered
		// any: so the lookup the service uses, XPotion.of(name).map(XPotion::getPotionEffectType), is stubbed here.
		slowness  = mock(PotionEffectType.class);
		blindness = mock(PotionEffectType.class);
		xpotion   = mockStatic(XPotion.class);
		stubPotion("SLOWNESS", slowness);
		stubPotion("BLINDNESS", blindness);
	}

	private void stubPotion(String name, PotionEffectType type) {
		XPotion potion = mock(XPotion.class);
		when(potion.getPotionEffectType()).thenReturn(type);
		xpotion.when(() -> XPotion.of(name)).thenReturn(Optional.of(potion));
	}

	@AfterEach
	void tearDown() {
		xpotion.close();
		chat.close();
		actionBar.close();
		bukkit.close();
	}

	private static boolean is(PotionEffect effect, PotionEffectType type, int amplifier) {
		return effect.getType() == type && effect.getAmplifier() == amplifier;
	}

	private void verifyBothApplied() {
		verify(player, atLeastOnce()).addPotionEffect(argThat(effect -> is(effect, slowness, 4)));
		verify(player, atLeastOnce()).addPotionEffect(argThat(effect -> is(effect, blindness, 1)));
	}

	private void verifyNothingApplied() {
		verify(player, never()).addPotionEffect(any(PotionEffect.class));
	}

	@Test
	@DisplayName("jail() leaves the player with no Slowness and no Blindness, and never adds them")
	void jailedHasNoVisuals() {
		service.jail(player, 1);

		verifyNothingApplied();
		verify(player, atLeastOnce()).removePotionEffect(slowness);
		verify(player, atLeastOnce()).removePotionEffect(blindness);
		verify(player, atLeastOnce()).closeInventory(); // arriving closes whatever he had open, as in 0.21.8
	}

	@Test
	@DisplayName("arriving from the cuffs: the effects the cuffs put on are removed by jail()")
	void jailAfterHandcuffClearsTheCuffEffects() {
		service.handcuff(player);
		verifyBothApplied();

		service.jail(player, 1);

		verify(player, atLeastOnce()).removePotionEffect(slowness);
		verify(player, atLeastOnce()).removePotionEffect(blindness);
	}

	@Test
	@DisplayName("tickVisuals while JAILED applies none (T-1041: it used to re-apply on every restrained event)")
	void tickVisualsWhileJailedAppliesNone() {
		registry.setState(PLAYER_ID, DetainmentState.JAILED);

		service.tickVisuals(player);
		service.tickVisuals(player);

		verifyNothingApplied();
	}

	@Test
	@DisplayName("tickVisuals while JAILED still sends the jailed restraint action bar")
	void tickVisualsWhileJailedStillTicksTheActionBar() {
		registry.setState(PLAYER_ID, DetainmentState.JAILED);

		service.tickVisuals(player);

		actionBar.verify(() -> ActionBarManager.send(any(), any(Player.class), any(), anyLong()), atLeastOnce());
	}

	private static long anyLong() {
		return org.mockito.ArgumentMatchers.anyLong();
	}

	@Test
	@DisplayName("setState(JAILED) applies none")
	void setStateJailedAppliesNone() {
		service.setState(player, DetainmentState.JAILED);

		verifyNothingApplied();
	}

	@Test
	@DisplayName("handleJoin and handleRespawn of a jailed player apply none and remove the 0.21.8 effects he may still carry")
	void joinAndRespawnWhileJailedApplyNone() {
		registry.setState(PLAYER_ID, DetainmentState.JAILED);

		service.handleJoin(player);
		verify(player, atLeastOnce()).closeInventory(); // joining jailed still closes his inventory
		// an upgraded inmate may carry the 0.21.8 Integer.MAX_VALUE Slowness/Blindness: the join takes them off
		verify(player, atLeastOnce()).removePotionEffect(slowness);
		verify(player, atLeastOnce()).removePotionEffect(blindness);
		service.handleRespawn(player);
		verify(player, atLeast(2)).removePotionEffect(slowness); // and the respawn takes off whatever came back
		verify(player, atLeast(2)).removePotionEffect(blindness);

		verifyNothingApplied();
	}

	@Test
	@DisplayName("handcuffed keeps both: Slowness 4 and Blindness 1 as in 0.21.8")
	void handcuffedKeepsVisuals() {
		service.handcuff(player);

		verifyBothApplied();
	}

	@Test
	@DisplayName("tickVisuals and handleJoin while HANDCUFFED re-apply both")
	void handcuffedTickAndJoinApplyBoth() {
		registry.setState(PLAYER_ID, DetainmentState.HANDCUFFED);

		service.tickVisuals(player);
		verifyBothApplied();

		service.handleJoin(player);
		verifyBothApplied();
	}

	@Test
	@DisplayName("Blind_In_Jail true: JAILED keeps both, through jail(), tickVisuals and handleJoin")
	void blindInJailTrueRestoresOld() {
		service.setBlindInJail(() -> true);

		service.jail(player, 1);
		verifyBothApplied();

		service.tickVisuals(player);
		service.handleJoin(player);
		verifyBothApplied();
	}

	@Test
	@DisplayName("Blind_In_Jail is read live: switching it off stops the next tick")
	void blindInJailIsReadLive() {
		boolean[] blind = {true};
		service.setBlindInJail(() -> blind[0]);
		registry.setState(PLAYER_ID, DetainmentState.JAILED);

		service.tickVisuals(player);
		verifyBothApplied();

		blind[0] = false;
		org.mockito.Mockito.clearInvocations(player);
		service.tickVisuals(player);

		verifyNothingApplied();
		// the effects the switch-on put on are taken off by the next tick, not kept until release
		verify(player, atLeastOnce()).removePotionEffect(slowness);
		verify(player, atLeastOnce()).removePotionEffect(blindness);
	}

	@Test
	@DisplayName("release still clears both")
	void releaseStillClears() {
		registry.setState(PLAYER_ID, DetainmentState.JAILED);

		service.release(player);

		verify(player, atLeastOnce()).removePotionEffect(slowness);
		verify(player, atLeastOnce()).removePotionEffect(blindness);
		verifyNothingApplied();
	}

	@Test
	@DisplayName("a dead or downed or spectating player is left alone, as before")
	void deadPlayerIsLeftAlone() {
		registry.setState(PLAYER_ID, DetainmentState.HANDCUFFED);
		when(player.isDead()).thenReturn(true);

		service.tickVisuals(player);

		verifyNothingApplied();
	}
}
