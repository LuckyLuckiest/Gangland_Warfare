package org.luckyraven.gangland.copsncrooks.detainment.bail;

import org.bukkit.entity.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.ArrestOrigin;
import org.luckyraven.gangland.copsncrooks.detainment.DetainedPlayer;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentRegistry;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentState;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentCostsContract;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentEconomyContract;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentEconomyContract.ChargeResult;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleasePipeline;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleaseReason;
import org.luckyraven.gangland.copsncrooks.detainment.settings.FriendBailSettings;
import org.luckyraven.gangland.copsncrooks.detainment.sound.DetainmentSoundContract;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.support.FakeRepository;
import org.luckyraven.keystone.cooldown.CooldownService;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 0.22.0 bail (P-BAIL-1..3): {@link BailService#tryPayBailFor} lets any player pay a jailed player's bail from his own
 * wallet, with a per-payer cooldown and a per-target cap. The clock is injected, so no test sleeps.
 */
@DisplayName("BailService - paying a friend's bail")
class BailServiceFriendTest {

	private static final UUID TARGET_ID = UUID.fromString("00000000-0000-0000-0000-0000000000a1");

	/** A clock the test moves by hand. */
	private static final class MutableClock extends Clock {

		private Instant now = Instant.parse("2026-11-12T10:00:00Z");

		void advance(Duration duration) {
			now = now.plus(duration);
		}

		@Override
		public ZoneId getZone() {
			return ZoneOffset.UTC;
		}

		@Override
		public Clock withZone(ZoneId zone) {
			return this;
		}

		@Override
		public Instant instant() {
			return now;
		}
	}

	/** CooldownService on the test clock (the Keystone in-memory one reads the system clock). */
	private static final class ClockCooldowns implements CooldownService {

		private final Clock                clock;
		private final Map<String, Instant> ends = new HashMap<>();

		ClockCooldowns(Clock clock) {
			this.clock = clock;
		}

		private static String key(UUID id, String name) {
			return id + "/" + name;
		}

		@Override
		public boolean isActive(UUID id, String name) {
			Instant end = ends.get(key(id, name));
			return end != null && clock.instant().isBefore(end);
		}

		@Override
		public Duration remaining(UUID id, String name) {
			Instant end = ends.get(key(id, name));
			return end == null || !isActive(id, name) ? Duration.ZERO : Duration.between(clock.instant(), end);
		}

		@Override
		public void start(UUID id, String name, Duration duration) {
			ends.put(key(id, name), clock.instant().plus(duration));
		}

		@Override
		public void clear(UUID id, String name) {
			ends.remove(key(id, name));
		}
	}

	private DetainmentRegistry        registry;
	private DetainmentCostsContract   costs;
	private DetainmentEconomyContract economy;
	private DetainmentService         service;
	private ReleasePipeline           release;
	private MutableClock              clock;
	private FriendBailSettings        settings;
	private BailService               bail;
	private Player                    target;

	@BeforeEach
	void setUp() {
		registry = new DetainmentRegistry(new FakeRepository<>(), new JailRegistry());
		costs    = mock(DetainmentCostsContract.class);
		when(costs.computeBailCost(2)).thenReturn(4_500.0);
		when(costs.getBailMultiplier(ArrestOrigin.SURRENDERED)).thenReturn(0.75);
		economy  = mock(DetainmentEconomyContract.class);
		service  = mock(DetainmentService.class);
		release  = mock(ReleasePipeline.class);
		clock    = new MutableClock();
		settings = new FriendBailSettings(true, 300, 2, 24);
		Supplier<FriendBailSettings> supplier = () -> settings;
		bail     = new BailService(service, registry, costs, economy, release, mock(DetainmentSoundContract.class),
		                           supplier, new ClockCooldowns(clock), clock);

		target = jailed(TARGET_ID);
		when(economy.tryCharge(any(Player.class), anyDouble())).thenReturn(ChargeResult.SUCCESS);
	}

	/** An online player with a JAILED row: wanted 2, SURRENDERED. */
	private Player jailed(UUID id) {
		Player         player = player(id);
		DetainedPlayer row    = new DetainedPlayer(id, 1, DetainmentState.JAILED, null, null, 2);
		row.setOrigin(ArrestOrigin.SURRENDERED);
		registry.getDetainedPlayers().put(id, row);
		when(service.isJailed(player)).thenReturn(true);
		return player;
	}

	private Player player(UUID id) {
		Player player = mock(Player.class);
		when(player.getUniqueId()).thenReturn(id);
		when(player.isOnline()).thenReturn(true);
		return player;
	}

	private Player payer(int n) {
		return player(UUID.fromString("00000000-0000-0000-0000-00000000b0" + String.format("%02d", n)));
	}

	@Test
	@DisplayName("a friend pays computeCost(target) from his own wallet and the target is released with BAIL")
	void friendPaysTargetsPrice() {
		Player payer = payer(1);

		assertEquals(BailResult.SUCCESS, bail.tryPayBailFor(payer, target));

		verify(economy).tryCharge(payer, 4_500.0 * 0.75);
		verify(economy, never()).tryCharge(eq(target), anyDouble());
		verify(release).release(target, ReleaseReason.BAIL);
	}

	@Test
	@DisplayName("paying your own bail through the friend path is refused: SELF, nothing charged or released")
	void selfRefused() {
		assertEquals(BailResult.SELF, bail.tryPayBailFor(target, target));

		verifyNoInteractions(economy, release);
	}

	@Test
	@DisplayName("an offline or missing target is TARGET_OFFLINE")
	void targetOffline() {
		Player gone = jailed(UUID.randomUUID());
		when(gone.isOnline()).thenReturn(false);

		assertEquals(BailResult.TARGET_OFFLINE, bail.tryPayBailFor(payer(1), gone));
		assertEquals(BailResult.TARGET_OFFLINE, bail.tryPayBailFor(payer(1), null));

		verifyNoInteractions(economy, release);
	}

	@Test
	@DisplayName("a handcuffed or free target is TARGET_NOT_JAILED")
	void targetNotJailed() {
		when(service.isJailed(target)).thenReturn(false);

		assertEquals(BailResult.TARGET_NOT_JAILED, bail.tryPayBailFor(payer(1), target));

		verifyNoInteractions(economy, release);
	}

	@Test
	@DisplayName("a handcuffed or jailed payer cannot pay: PAYER_RESTRAINED")
	void payerRestrained() {
		Player payer = payer(1);
		when(service.isRestrained(payer)).thenReturn(true);

		assertEquals(BailResult.PAYER_RESTRAINED, bail.tryPayBailFor(payer, target));

		verifyNoInteractions(economy, release);
	}

	@Test
	@DisplayName("Enabled: false turns the friend bail off: DISABLED, nothing charged")
	void disabled() {
		settings = new FriendBailSettings(false, 300, 2, 24);

		assertEquals(BailResult.DISABLED, bail.tryPayBailFor(payer(1), target));

		verifyNoInteractions(economy, release);
	}

	@Test
	@DisplayName("one payer waits Cooldown_Seconds between friend bails (clock injected)")
	void cooldownPerPayer() {
		Player payer  = payer(1);
		Player second = jailed(UUID.randomUUID());

		assertEquals(BailResult.SUCCESS, bail.tryPayBailFor(payer, target));

		clock.advance(Duration.ofSeconds(100));
		assertEquals(BailResult.COOLDOWN, bail.tryPayBailFor(payer, second));
		verify(release, never()).release(second, ReleaseReason.BAIL);

		clock.advance(Duration.ofSeconds(201));
		assertEquals(BailResult.SUCCESS, bail.tryPayBailFor(payer, second));
	}

	@Test
	@DisplayName("the cooldown belongs to the payer: another payer is not held back")
	void cooldownIsPerPayer() {
		Player other = jailed(UUID.randomUUID());

		assertEquals(BailResult.SUCCESS, bail.tryPayBailFor(payer(1), target));
		assertEquals(BailResult.SUCCESS, bail.tryPayBailFor(payer(2), other));
	}

	@Test
	@DisplayName("a reload to Cooldown_Seconds: 0 lifts a cooldown that was started under the old value")
	void cooldownZero_liftsARunningCooldown() {
		Player payer  = payer(1);
		Player second = jailed(UUID.randomUUID());
		assertEquals(BailResult.SUCCESS, bail.tryPayBailFor(payer, target));

		settings = new FriendBailSettings(true, 0, 2, 24);

		assertEquals(BailResult.SUCCESS, bail.tryPayBailFor(payer, second));
	}

	@Test
	@DisplayName("a target receives at most Target_Cap friend bails per window: the third by another payer is TARGET_CAP")
	void targetCap() {
		// the mocked target stays JAILED, so the same target is bailed repeatedly
		assertEquals(BailResult.SUCCESS, bail.tryPayBailFor(payer(1), target));
		assertEquals(BailResult.SUCCESS, bail.tryPayBailFor(payer(2), target));

		Player third = payer(3);
		assertEquals(BailResult.TARGET_CAP, bail.tryPayBailFor(third, target));

		verify(economy, never()).tryCharge(eq(third), anyDouble());
		verify(release, times(2)).release(target, ReleaseReason.BAIL);
	}

	@Test
	@DisplayName("the cap is kept per target: capping one target does not refuse another")
	void targetCapIsPerTarget() {
		Player other = jailed(UUID.randomUUID());
		bail.tryPayBailFor(payer(1), target);
		bail.tryPayBailFor(payer(2), target);
		assertEquals(BailResult.TARGET_CAP, bail.tryPayBailFor(payer(3), target));

		assertEquals(BailResult.SUCCESS, bail.tryPayBailFor(payer(3), other));
	}

	@Test
	@DisplayName("a refused charge does not count toward the cap, even at Target_Cap 1")
	void refusedChargeDoesNotCountTowardCap() {
		settings = new FriendBailSettings(true, 300, 1, 24);
		Player broke = payer(1);
		Player glitch = payer(2);
		when(economy.tryCharge(eq(broke), anyDouble())).thenReturn(ChargeResult.INSUFFICIENT_FUNDS);
		when(economy.tryCharge(eq(glitch), anyDouble())).thenReturn(ChargeResult.ECONOMY_ERROR);

		assertEquals(BailResult.INSUFFICIENT_FUNDS, bail.tryPayBailFor(broke, target));
		assertEquals(BailResult.ECONOMY_ERROR, bail.tryPayBailFor(glitch, target));

		assertEquals(BailResult.SUCCESS, bail.tryPayBailFor(payer(3), target));
		assertEquals(BailResult.TARGET_CAP, bail.tryPayBailFor(payer(4), target));
	}

	@Test
	@DisplayName("the cap window expires after Target_Cap_Hours")
	void targetCapWindowExpires() {
		bail.tryPayBailFor(payer(1), target);
		bail.tryPayBailFor(payer(2), target);

		clock.advance(Duration.ofHours(24).plusSeconds(1));

		assertEquals(BailResult.SUCCESS, bail.tryPayBailFor(payer(3), target));
	}

	@Test
	@DisplayName("a refused attempt (cooldown) does not count toward the target's cap")
	void refusedAttemptDoesNotCountTowardCap() {
		Player payer = payer(1);
		bail.tryPayBailFor(payer, target);
		assertEquals(BailResult.COOLDOWN, bail.tryPayBailFor(payer, target));
		assertEquals(BailResult.COOLDOWN, bail.tryPayBailFor(payer, target));

		assertEquals(BailResult.SUCCESS, bail.tryPayBailFor(payer(2), target));
	}

	@Test
	@DisplayName("INSUFFICIENT_FUNDS passes through: nothing released, no cooldown, no cap count")
	void insufficientFunds_nothingReleased() {
		Player payer = payer(1);
		when(economy.tryCharge(eq(payer), anyDouble())).thenReturn(ChargeResult.INSUFFICIENT_FUNDS);

		assertEquals(BailResult.INSUFFICIENT_FUNDS, bail.tryPayBailFor(payer, target));
		verify(release, never()).release(any(Player.class), any(ReleaseReason.class));

		when(economy.tryCharge(eq(payer), anyDouble())).thenReturn(ChargeResult.SUCCESS);
		assertEquals(BailResult.SUCCESS, bail.tryPayBailFor(payer, target));
	}

	@Test
	@DisplayName("ECONOMY_ERROR passes through and releases nothing")
	void economyError_nothingReleased() {
		Player payer = payer(1);
		when(economy.tryCharge(eq(payer), anyDouble())).thenReturn(ChargeResult.ECONOMY_ERROR);

		assertEquals(BailResult.ECONOMY_ERROR, bail.tryPayBailFor(payer, target));

		verify(release, never()).release(any(Player.class), any(ReleaseReason.class));
	}

	@Test
	@DisplayName("CJ-40: two payers racing for one target - the second sees him already free and is not charged")
	void secondPayerAfterReleaseIsNotCharged() {
		Player first  = payer(1);
		Player second = payer(2);
		doAnswer(invocation -> {
			when(service.isJailed(target)).thenReturn(false);
			return null;
		}).when(release).release(target, ReleaseReason.BAIL);

		assertEquals(BailResult.SUCCESS, bail.tryPayBailFor(first, target));
		assertEquals(BailResult.TARGET_NOT_JAILED, bail.tryPayBailFor(second, target));

		verify(economy, never()).tryCharge(eq(second), anyDouble());
	}

	@Test
	@DisplayName("the self-bail path is untouched: tryPayBail still charges the player himself")
	void selfPathUntouched() {
		assertEquals(BailResult.SUCCESS, bail.tryPayBail(target));

		verify(economy).tryCharge(target, 4_500.0 * 0.75);
	}
}
