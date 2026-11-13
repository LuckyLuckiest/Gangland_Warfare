package org.luckyraven.gangland.copsncrooks.hunter.license;

import org.bukkit.entity.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.hunter.HunterSettings;
import org.luckyraven.gangland.core.bounty.Bounty;
import org.luckyraven.gangland.core.user.User;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.data.gang.GangMembership;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 0.22.0 P-LIC-2 and P-LIC-6 (lane licence): {@link Contracts}. A target is listed when the escrow OTHERS posted on him
 * reaches Bounty.Takedown_Minimum (100); never the hunter, a gang mate or an ally; one active contract per hunter; a
 * target can be contracted again only Contract_Cooldown_Seconds after the last take; a contract runs Contract_Minutes.
 */
@DisplayName("Contracts (P-LIC-2, P-LIC-6)")
class ContractsTest {

	private static final long MINUTE = 60_000L;

	private final AtomicLong          now      = new AtomicLong(5_000_000_000L);
	private final List<Player>        online   = new ArrayList<>();
	private final List<String>        ended    = new ArrayList<>();
	@SuppressWarnings("unchecked")
	private final UserManager<Player> users    = mock(UserManager.class);
	private final GangMembership      gangs    = mock(GangMembership.class);
	private final LicenseService      licenses = mock(LicenseService.class);
	private Contracts                 contracts;
	private Player                    hunter;
	private Player                    poster;

	private HunterSettings.License settings = new HunterSettings.License(true, 5000, 7, 1800, 30, 5, 3, 0.25, 2500);

	@SuppressWarnings("unchecked")
	private Player player(String name, long postedByPoster) {
		Player player = mock(Player.class);
		when(player.getUniqueId()).thenReturn(UUID.nameUUIDFromBytes(name.getBytes()));
		when(player.getName()).thenReturn(name);
		when(player.isOnline()).thenReturn(true);
		Bounty bounty = new Bounty(BigDecimal.valueOf(5), 1.0);
		if (postedByPoster > 0 && poster != null) bounty.addBounty(poster, BigDecimal.valueOf(postedByPoster));
		User<Player> user = mock(User.class);
		when(user.getBounty()).thenReturn(bounty);
		when(users.getUser(player)).thenReturn(user);
		online.add(player);
		return player;
	}

	private Bounty bountyOf(Player player) {
		return users.getUser(player).getBounty();
	}

	@BeforeEach
	void setUp() {
		poster = mock(Player.class);
		when(poster.getUniqueId()).thenReturn(UUID.nameUUIDFromBytes("poster".getBytes()));
		hunter = player("Hunter", 0);
		when(licenses.isLicensed(hunter.getUniqueId())).thenReturn(true);
		when(licenses.enabled()).thenReturn(true);
		contracts = new Contracts(() -> settings, licenses, users, gangs, () -> BigDecimal.valueOf(100),
		                          () -> online, now::get);
		contracts.addEndListener((contract, reason) -> ended.add(contract.target() + ":" + reason));
	}

	@Test
	@DisplayName("only targets with >= the takedown minimum posted by OTHERS are listed, biggest first; never self, gang mates, allies")
	void eligibleTargetsOnly() {
		Player big      = player("Big", 2000);
		Player exact    = player("Exact", 100);
		Player low      = player("Low", 99);
		Player mate     = player("Mate", 5000);
		Player ally     = player("Ally", 5000);
		Player selfOnly = player("SelfOnly", 0);
		Player noLedger = player("NoLedger", 0);
		bountyOf(selfOnly).addBounty(hunter, BigDecimal.valueOf(5000));
		bountyOf(noLedger).addNotoriety(BigDecimal.valueOf(9000));
		bountyOf(hunter).addBounty(poster, BigDecimal.valueOf(7000));
		when(gangs.alliedOrSame(hunter.getUniqueId(), mate.getUniqueId())).thenReturn(true);
		when(gangs.alliedOrSame(hunter.getUniqueId(), ally.getUniqueId())).thenReturn(true);
		// the hunter's own stake on Big does not count towards what OTHERS posted
		bountyOf(big).addBounty(hunter, BigDecimal.valueOf(500));

		List<Contracts.Entry> entries = contracts.eligibleTargets(hunter);

		assertEquals(List.of(big.getUniqueId(), exact.getUniqueId()),
		             entries.stream().map(Contracts.Entry::target).toList());
		assertEquals(0, BigDecimal.valueOf(2000).compareTo(entries.get(0).posted()), "others' escrow only");
		assertEquals("Big", entries.get(0).name());
		assertFalse(entries.stream().anyMatch(e -> e.target().equals(low.getUniqueId())));
	}

	@Test
	@DisplayName("an offline player, or one with no user, is not listed")
	void offlineAndUnknownNotListed() {
		Player gone = player("Gone", 3000);
		when(gone.isOnline()).thenReturn(false);
		Player ghost = player("Ghost", 3000);
		when(users.getUser(ghost)).thenReturn(null);

		assertTrue(contracts.eligibleTargets(hunter).isEmpty());
	}

	@Test
	@DisplayName("taking records the contract with the clock and Contract_Minutes; the target's contract is findable")
	void takeRecordsTheContract() {
		Player target = player("Target", 2000);

		assertEquals(Contracts.Take.TAKEN, contracts.take(hunter, target.getUniqueId()));

		Contracts.Contract contract = contracts.active(hunter.getUniqueId());
		assertNotNull(contract);
		assertEquals(hunter.getUniqueId(), contract.hunter());
		assertEquals(target.getUniqueId(), contract.target());
		assertEquals(now.get(), contract.takenAt());
		assertEquals(now.get() + 30 * MINUTE, contract.expiresAt());
		assertEquals(contract, contracts.onTarget(target.getUniqueId()));
		assertEquals(1, contracts.all().size());
	}

	@Test
	@DisplayName("refusals: unlicensed, disabled, offline target, below the minimum, himself, a gang mate; nothing is recorded")
	void takeRefusals() {
		Player target = player("Target", 2000);
		Player low    = player("Low", 50);
		Player mate   = player("Mate", 2000);
		when(gangs.alliedOrSame(hunter.getUniqueId(), mate.getUniqueId())).thenReturn(true);

		assertEquals(Contracts.Take.NOT_ELIGIBLE, contracts.take(hunter, low.getUniqueId()));
		assertEquals(Contracts.Take.NOT_ELIGIBLE, contracts.take(hunter, mate.getUniqueId()));
		assertEquals(Contracts.Take.NOT_ELIGIBLE, contracts.take(hunter, hunter.getUniqueId()));
		assertEquals(Contracts.Take.NOT_ELIGIBLE, contracts.take(hunter, UUID.randomUUID()));

		when(licenses.isLicensed(hunter.getUniqueId())).thenReturn(false);
		assertEquals(Contracts.Take.NOT_LICENSED, contracts.take(hunter, target.getUniqueId()));

		when(licenses.isLicensed(hunter.getUniqueId())).thenReturn(true);
		settings = new HunterSettings.License(false, 5000, 7, 1800, 30, 5, 3, 0.25, 2500);
		assertEquals(Contracts.Take.DISABLED, contracts.take(hunter, target.getUniqueId()));

		assertTrue(contracts.all().isEmpty());
	}

	@Test
	@DisplayName("one active contract per hunter: a second take is refused and the first stays")
	void oneActivePerHunter() {
		Player first  = player("First", 2000);
		Player second = player("Second", 2000);
		contracts.take(hunter, first.getUniqueId());

		assertEquals(Contracts.Take.ALREADY_HAVE_ONE, contracts.take(hunter, second.getUniqueId()));

		assertEquals(first.getUniqueId(), contracts.active(hunter.getUniqueId()).target());
		assertEquals(1, contracts.all().size());
	}

	@Test
	@DisplayName("a target is contracted again only Contract_Cooldown_Seconds after the last take, by anyone, even after it ended")
	void targetCooldown() {
		Player rival = player("Rival", 0);
		when(licenses.isLicensed(rival.getUniqueId())).thenReturn(true);
		Player target = player("Target", 2000);
		contracts.take(hunter, target.getUniqueId());
		contracts.end(hunter.getUniqueId(), Contracts.End.QUIT);

		now.addAndGet(1000_000L);
		assertEquals(Contracts.Take.ON_COOLDOWN, contracts.take(rival, target.getUniqueId()), "1000 s later: refused");
		assertEquals(Contracts.Take.ON_COOLDOWN, contracts.take(hunter, target.getUniqueId()), "the same hunter too");

		now.addAndGet(800_000L);
		assertEquals(Contracts.Take.TAKEN, contracts.take(rival, target.getUniqueId()), "1800 s after the take: allowed");
	}

	@Test
	@DisplayName("while a contract is active nobody else can take the same target")
	void activeContractBlocksOthers() {
		Player rival = player("Rival", 0);
		when(licenses.isLicensed(rival.getUniqueId())).thenReturn(true);
		Player target = player("Target", 2000);
		contracts.take(hunter, target.getUniqueId());

		assertEquals(Contracts.Take.ON_COOLDOWN, contracts.take(rival, target.getUniqueId()));
	}

	@Test
	@DisplayName("a contract ends after Contract_Minutes: expire() before does nothing, at the minute it ends as EXPIRED")
	void expiresAfterContractMinutes() {
		Player target = player("Target", 2000);
		contracts.take(hunter, target.getUniqueId());

		now.addAndGet(30 * MINUTE - 1);
		contracts.expire();
		assertNotNull(contracts.active(hunter.getUniqueId()));
		assertTrue(ended.isEmpty());

		now.addAndGet(1);
		contracts.expire();
		assertNull(contracts.active(hunter.getUniqueId()));
		assertEquals(List.of(target.getUniqueId() + ":EXPIRED"), ended);
	}

	@Test
	@DisplayName("expire() ends a contract whose target or hunter went offline, as QUIT")
	void expireEndsOnQuit() {
		Player target = player("Target", 2000);
		contracts.take(hunter, target.getUniqueId());
		when(target.isOnline()).thenReturn(false);

		contracts.expire();

		assertNull(contracts.active(hunter.getUniqueId()));
		assertEquals(List.of(target.getUniqueId() + ":QUIT"), ended);

		Player other = player("Other", 2000);
		now.addAndGet(1800_000L);
		contracts.take(hunter, other.getUniqueId());
		when(hunter.isOnline()).thenReturn(false);
		contracts.expire();

		assertNull(contracts.active(hunter.getUniqueId()));
		assertEquals(2, ended.size());
	}

	@Test
	@DisplayName("end(hunter) drops the contract and tells the listeners; false when he had none")
	void endByHunter() {
		Player target = player("Target", 2000);
		contracts.take(hunter, target.getUniqueId());

		assertTrue(contracts.end(hunter.getUniqueId(), Contracts.End.CAPTURED));
		assertFalse(contracts.end(hunter.getUniqueId(), Contracts.End.CAPTURED));

		assertNull(contracts.onTarget(target.getUniqueId()));
		assertEquals(List.of(target.getUniqueId() + ":CAPTURED"), ended);
	}

	@Test
	@DisplayName("endOnTarget returns the contract it ended (null when none) and tells the listeners once")
	void endOnTarget() {
		Player target = player("Target", 2000);
		contracts.take(hunter, target.getUniqueId());

		Contracts.Contract gone = contracts.endOnTarget(target.getUniqueId(), Contracts.End.KILLED);

		assertEquals(hunter.getUniqueId(), gone.hunter());
		assertNull(contracts.endOnTarget(target.getUniqueId(), Contracts.End.KILLED));
		assertEquals(List.of(target.getUniqueId() + ":KILLED"), ended);
	}

	@Test
	@DisplayName("judge-fix r1 M1: a target already under contract, or still cooling after one, is not listed")
	void eligibleSkipsContractedAndCooling() {
		Player rival = player("Rival", 0);
		when(licenses.isLicensed(rival.getUniqueId())).thenReturn(true);
		Player held  = player("Held", 2000);
		Player fresh = player("Fresh", 1000);
		contracts.take(hunter, held.getUniqueId());

		assertEquals(List.of(fresh.getUniqueId()),
		             contracts.eligibleTargets(rival).stream().map(Contracts.Entry::target).toList(),
		             "a held target is not offered to a rival");

		contracts.end(hunter.getUniqueId(), Contracts.End.QUIT);
		assertEquals(List.of(fresh.getUniqueId()),
		             contracts.eligibleTargets(rival).stream().map(Contracts.Entry::target).toList(),
		             "a cooling target is not offered either");

		now.addAndGet(1_800_000L);
		assertEquals(2, contracts.eligibleTargets(rival).size(), "back on the list after the cooldown");
	}
}
