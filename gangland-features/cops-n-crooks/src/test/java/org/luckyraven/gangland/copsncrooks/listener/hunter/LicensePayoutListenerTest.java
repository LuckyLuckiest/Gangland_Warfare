package org.luckyraven.gangland.copsncrooks.listener.hunter;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.ArrestOrigin;
import org.luckyraven.gangland.copsncrooks.events.police.ArrestedEvent;
import org.luckyraven.gangland.copsncrooks.hunter.HunterMessages;
import org.luckyraven.gangland.copsncrooks.hunter.HunterSettings;
import org.luckyraven.gangland.copsncrooks.hunter.license.Contracts;
import org.luckyraven.gangland.core.bounty.Bounty;
import org.luckyraven.gangland.core.user.User;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.data.gang.GangMembership;
import org.luckyraven.keystone.economy.EconomyHandler;
import org.luckyraven.keystone.testkit.BukkitStatics;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.22.0 P-LIC-5 and P-LIC-6 (lane licence): {@link LicensePayoutListener}. An alive delivery pays the captor the escrow
 * OTHERS posted (claimPosted, once) plus Fine_Share of the fine paid, at most Fine_Share_Cap; the NPC capture (no
 * captor) was burned by the hunters lane; allies and gang mates get nothing and nothing is claimed. Every arrest, a
 * death and either side quitting end the contract.
 */
@DisplayName("LicensePayoutListener (P-LIC-5, P-LIC-6)")
class LicensePayoutListenerTest {

	private final UUID hunterId = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
	private final UUID targetId = UUID.fromString("00000000-0000-0000-0000-0000000000b2");

	private final Contracts           contracts = mock(Contracts.class);
	private final HunterSettings.Loader loader  = mock(HunterSettings.Loader.class);
	private final GangMembership      gangs     = mock(GangMembership.class);
	private final HunterMessages      messages  = mock(HunterMessages.class);
	private final Player              hunter    = mock(Player.class);
	private final Player              target    = mock(Player.class);
	private final Player              poster    = mock(Player.class);
	private final EconomyHandler      purse     = new EconomyHandler(null);
	private final BigDecimal          before    = purse.getAmount();
	private final Bounty              bounty    = spy(new Bounty(BigDecimal.valueOf(5), 1.0));
	@SuppressWarnings("unchecked")
	private final UserManager<Player> users     = mock(UserManager.class);
	private BukkitStatics             bukkit;
	private LicensePayoutListener     listener;
	private Contracts.Contract        contract;

	@BeforeEach
	@SuppressWarnings("unchecked")
	void setUp() {
		bukkit = BukkitStatics.install();
		when(hunter.getUniqueId()).thenReturn(hunterId);
		when(hunter.getName()).thenReturn("Rex");
		when(target.getUniqueId()).thenReturn(targetId);
		when(target.getName()).thenReturn("Steve");
		when(poster.getUniqueId()).thenReturn(UUID.randomUUID());
		bukkit.statics().when(() -> Bukkit.getPlayer(hunterId)).thenReturn(hunter);

		User<Player> hunterUser = mock(User.class);
		when(hunterUser.getEconomy()).thenReturn(purse);
		User<Player> targetUser = mock(User.class);
		when(targetUser.getBounty()).thenReturn(bounty);
		when(users.getUser(hunter)).thenReturn(hunterUser);
		when(users.getUser(target)).thenReturn(targetUser);

		// the capture ended the hunter's contract (End.CAPTURED): at intake nobody holds one on the target
		contract = new Contracts.Contract(hunterId, targetId, 0L, 1_800_000L);
		when(contracts.endOnTarget(any(UUID.class), any(Contracts.End.class))).thenReturn(contract);

		HunterSettings.License license = new HunterSettings.License(true, 5000, 7, 1800, 30, 5, 3, 0.25, 2500);
		when(loader.get()).thenReturn(new HunterSettings(true, "bounty_hunter", List.of(),
		                                                 new HunterSettings.Spawn(60, 90, 70), 600, 180, 4.0, license));
		when(messages.format(any(HunterMessages.Key.class), anyMap())).thenAnswer(
				invocation -> invocation.getArgument(0, HunterMessages.Key.class).name());

		listener = new LicensePayoutListener(contracts, loader, gangs, users, messages);
	}

	@AfterEach
	void tearDown() {
		bukkit.close();
	}

	private ArrestedEvent aliveDelivery(double finePaid) {
		return new ArrestedEvent(target, ArrestOrigin.DEAD_OR_ALIVE, hunterId, finePaid);
	}

	/** What the captor's wallet gained. */
	private BigDecimal deposited() {
		return purse.getAmount().subtract(before);
	}

	@Test
	@DisplayName("posted 2000 by others, fine 20000 paid: the captor gets 2000 + 2500 (the cap), claimPosted ran once, no contract of the captor is touched")
	void aliveDeliveryPaysPostedPlusCappedShare() {
		bounty.addBounty(poster, BigDecimal.valueOf(2000));

		listener.onArrested(aliveDelivery(20_000));

		assertEquals(0, BigDecimal.valueOf(4500).compareTo(deposited()), "deposited " + deposited());
		verify(bounty, times(1)).claimPosted();
		assertEquals(0, BigDecimal.ZERO.compareTo(bounty.getPostedAmount()), "the escrow is gone from his head");
		verify(contracts, never()).end(any(UUID.class), any(Contracts.End.class));
		verify(contracts).endOnTarget(targetId, Contracts.End.ARRESTED); // a stray contract on the delivered target
		verify(hunter).sendMessage("CAPTURE_PAYOUT");
	}

	@Test
	@DisplayName("a share below the cap is Fine_Share of the fine: 25% of 4000 = 1000")
	void shareBelowTheCap() {
		bounty.addBounty(poster, BigDecimal.valueOf(2000));

		listener.onArrested(aliveDelivery(4000));

		assertEquals(0, BigDecimal.valueOf(3000).compareTo(deposited()), "deposited " + deposited());
	}

	@Test
	@DisplayName("the captor's own stake is not paid: posted 500 by himself + 2000 by others pays 2000 + the share")
	void ownStakeNotPaid() {
		bounty.addBounty(hunter, BigDecimal.valueOf(500));
		bounty.addBounty(poster, BigDecimal.valueOf(2000));

		listener.onArrested(aliveDelivery(4000));

		assertEquals(0, BigDecimal.valueOf(3000).compareTo(deposited()), "deposited " + deposited());
		verify(bounty, times(1)).claimPosted();
	}

	@Test
	@DisplayName("no fine was paid (a death-commit, a broke target): only the posted escrow is paid")
	void noFinePaidOnlyPosted() {
		bounty.addBounty(poster, BigDecimal.valueOf(2000));

		listener.onArrested(aliveDelivery(0));

		assertEquals(0, BigDecimal.valueOf(2000).compareTo(deposited()), "deposited " + deposited());
	}

	@Test
	@DisplayName("nothing posted by others: only the fine share is paid and nothing is claimed")
	void nothingPostedOnlyShare() {
		listener.onArrested(aliveDelivery(4000));

		assertEquals(0, BigDecimal.valueOf(1000).compareTo(deposited()), "deposited " + deposited());
		verify(bounty, never()).claimPosted();
	}

	@Test
	@DisplayName("origin DEAD_OR_ALIVE with no captor (the NPC posse, burned at capture): nothing is paid, the contract ends")
	void npcCaptureNoCaptor_noPayout() {
		bounty.addBounty(poster, BigDecimal.valueOf(2000));

		listener.onArrested(new ArrestedEvent(target, ArrestOrigin.DEAD_OR_ALIVE, null, 20_000));

		assertEquals(0, BigDecimal.ZERO.compareTo(deposited()));
		verify(bounty, never()).claimPosted();
		verify(contracts).endOnTarget(targetId, Contracts.End.ARRESTED);
	}

	@Test
	@DisplayName("a cop arrest (CUFFED, no captor): nothing is paid and a contract on him ends")
	void copArrestNoPayout() {
		bounty.addBounty(poster, BigDecimal.valueOf(2000));

		listener.onArrested(new ArrestedEvent(target));

		assertEquals(0, BigDecimal.ZERO.compareTo(deposited()));
		verify(bounty, never()).claimPosted();
		verify(contracts).endOnTarget(targetId, Contracts.End.ARRESTED);
	}

	@Test
	@DisplayName("a captor allied to or in the gang of the target gets nothing and nothing is claimed")
	void allyCaptorPaidNothing() {
		bounty.addBounty(poster, BigDecimal.valueOf(2000));
		when(gangs.alliedOrSame(hunterId, targetId)).thenReturn(true);

		listener.onArrested(aliveDelivery(20_000));

		assertEquals(0, BigDecimal.ZERO.compareTo(deposited()));
		verify(bounty, never()).claimPosted();
		verify(contracts).endOnTarget(targetId, Contracts.End.ARRESTED);
	}

	@Test
	@DisplayName("the contract is already gone (ended CAPTURED, expired, the hunter quit or the server restarted during transit): the captor is still paid, and his new contract is left alone")
	void contractAlreadyGone_stillPaid() {
		bounty.addBounty(poster, BigDecimal.valueOf(2000));
		when(contracts.onTarget(targetId)).thenReturn(null);
		when(contracts.endOnTarget(any(UUID.class), any(Contracts.End.class))).thenReturn(null);
		when(contracts.active(hunterId)).thenReturn(
				new Contracts.Contract(hunterId, UUID.randomUUID(), 0L, 1_800_000L));

		listener.onArrested(aliveDelivery(4000));

		assertEquals(0, BigDecimal.valueOf(3000).compareTo(deposited()), "deposited " + deposited());
		verify(bounty, times(1)).claimPosted();
		verify(contracts, never()).end(any(UUID.class), any(Contracts.End.class));
		verify(hunter).sendMessage("CAPTURE_PAYOUT");
	}

	@Test
	@DisplayName("a captor who logged off before intake is not paid, the escrow stays, the contract ends")
	void offlineCaptor() {
		bounty.addBounty(poster, BigDecimal.valueOf(2000));
		bukkit.statics().when(() -> Bukkit.getPlayer(hunterId)).thenReturn(null);

		listener.onArrested(aliveDelivery(20_000));

		assertEquals(0, BigDecimal.ZERO.compareTo(deposited()));
		verify(bounty, never()).claimPosted();
		verify(contracts).endOnTarget(targetId, Contracts.End.ARRESTED);
	}

	@Test
	@DisplayName("a contract target's death ends the contract as KILLED; the existing kill claim pays, not this listener")
	void deathEndsTheContract() {
		PlayerDeathEvent event = mock(PlayerDeathEvent.class);
		when(event.getEntity()).thenReturn(target);

		listener.onDeath(event);

		verify(contracts).endOnTarget(targetId, Contracts.End.KILLED);
		assertEquals(0, BigDecimal.ZERO.compareTo(deposited()));
		verify(bounty, never()).claimPosted();
	}

	@Test
	@DisplayName("the target quitting ends the contract as QUIT, and so does the hunter quitting")
	void quitEndsTheContract() {
		PlayerQuitEvent targetQuits = mock(PlayerQuitEvent.class);
		when(targetQuits.getPlayer()).thenReturn(target);
		listener.onQuit(targetQuits);
		verify(contracts).endOnTarget(targetId, Contracts.End.QUIT);

		PlayerQuitEvent hunterQuits = mock(PlayerQuitEvent.class);
		when(hunterQuits.getPlayer()).thenReturn(hunter);
		when(contracts.active(hunterId)).thenReturn(contract);
		listener.onQuit(hunterQuits);
		verify(contracts).end(hunterId, Contracts.End.QUIT);
	}

	@Test
	@DisplayName("a quit by someone with no contract on either side touches nothing")
	void unrelatedQuitTouchesNothing() {
		Player bystander = mock(Player.class);
		when(bystander.getUniqueId()).thenReturn(UUID.randomUUID());
		when(contracts.endOnTarget(any(UUID.class), any(Contracts.End.class))).thenReturn(null);
		PlayerQuitEvent quit = mock(PlayerQuitEvent.class);
		when(quit.getPlayer()).thenReturn(bystander);

		listener.onQuit(quit);

		verify(contracts, never()).end(any(UUID.class), any(Contracts.End.class));
	}

	@Test
	@DisplayName("judge-fix r1 B2: the payout line is filled with the captured player's name as 'player' (the line says %player%)")
	@SuppressWarnings("unchecked")
	void payoutNamesThePlayer() {
		bounty.addBounty(poster, BigDecimal.valueOf(2000));

		listener.onArrested(aliveDelivery(20_000));

		org.mockito.ArgumentCaptor<java.util.Map<String, String>> values = org.mockito.ArgumentCaptor.forClass(java.util.Map.class);
		verify(messages).format(org.mockito.ArgumentMatchers.eq(HunterMessages.Key.CAPTURE_PAYOUT), values.capture());
		assertEquals("Steve", values.getValue().get("player"));
	}
}
