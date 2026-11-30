package org.luckyraven.gangland.copsncrooks.hunter;

import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.civilians.npc.npc.CivilianNpc;
import org.luckyraven.gangland.copsncrooks.detainment.ArrestOrigin;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.transit.TransitService;
import org.luckyraven.gangland.copsncrooks.wanted.report.CopCrimeReports;
import org.luckyraven.gangland.core.bounty.Bounty;
import org.luckyraven.gangland.core.user.User;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.keystone.util.ChatUtil;
import org.mockito.InOrder;
import org.mockito.MockedStatic;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.22.0 P-HUNT-4: the effects of an alive capture by a posse member. A real {@link Bounty} proves the escrow is burned
 * and the notoriety kept.
 */
@DisplayName("HunterCapture - alive capture by a bounty hunter")
class HunterCaptureTest {

	private final UUID victimId = UUID.randomUUID();

	private MockedStatic<ChatUtil>   chat;
	private HunterDispatcher         hunters;
	private DetainmentService        detainment;
	private TransitService           transit;
	private CopCrimeReports          reports;
	private UserManager<Player>      users;
	private HunterMessages           messages;
	private Player                   player;
	private Bounty                   bounty;
	private HunterCapture            capture;

	@BeforeEach
	@SuppressWarnings("unchecked")
	void setUp() {
		chat       = mockStatic(ChatUtil.class);
		hunters    = mock(HunterDispatcher.class);
		detainment = mock(DetainmentService.class);
		transit    = mock(TransitService.class);
		reports    = mock(CopCrimeReports.class);
		users      = mock(UserManager.class);
		messages   = mock(HunterMessages.class);
		when(messages.format(eq(HunterMessages.Key.CAPTURED_TITLE), anyMap())).thenReturn("CT");
		when(messages.format(eq(HunterMessages.Key.CAPTURED_SUBTITLE), anyMap())).thenReturn("CS");

		player = mock(Player.class);
		when(player.getUniqueId()).thenReturn(victimId);
		bounty = new Bounty(BigDecimal.valueOf(5), 1.0);
		User<Player> user = mock(User.class);
		when(user.getBounty()).thenReturn(bounty);
		when(users.getUser(player)).thenReturn(user);

		capture = new HunterCapture(hunters, detainment, transit, reports, users, messages);
	}

	@AfterEach
	void tearDown() {
		chat.close();
	}

	@Test
	@DisplayName("hunterCaptureWritesDeadOrAliveAndBurnsEscrow: handcuff DEAD_OR_ALIVE, transit scheduled, cases dropped, escrow burned, notoriety kept, posse ends CAPTURE")
	void hunterCaptureWritesDeadOrAliveAndBurnsEscrow() {
		Player poster = mock(Player.class);
		when(poster.getUniqueId()).thenReturn(UUID.randomUUID());
		bounty.addBounty(poster, BigDecimal.valueOf(300));
		bounty.addNotoriety(BigDecimal.valueOf(40));

		capture.capture(player, mock(CivilianNpc.class));

		InOrder order = inOrder(detainment, transit, reports, hunters);
		order.verify(detainment).handcuff(player, ArrestOrigin.DEAD_OR_ALIVE);
		order.verify(transit).schedule(player);
		verify(reports).drop(eq(player), anyString());
		verify(hunters).end(victimId, HunterDispatcher.End.CAPTURE);
		assertEquals(0, bounty.getPostedAmount().signum(), "the posted escrow is burned, nobody is paid");
		assertEquals(0, BigDecimal.valueOf(40).compareTo(bounty.getNotoriety()), "notoriety stays");
	}

	@Test
	@DisplayName("the captured title and subtitle are shown to the player")
	void capturedTitleShown() {
		capture.capture(player, mock(CivilianNpc.class));

		chat.verify(() -> ChatUtil.sendTitle(player, "CT", "CS"));
	}

	@Test
	@DisplayName("a player whose user data is not loaded is still cuffed and scheduled; no NullPointerException")
	void captureWithoutLoadedUserStillCuffs() {
		when(users.getUser(player)).thenReturn(null);

		capture.capture(player, mock(CivilianNpc.class));

		verify(detainment).handcuff(player, ArrestOrigin.DEAD_OR_ALIVE);
		verify(transit).schedule(player);
		verify(hunters).end(victimId, HunterDispatcher.End.CAPTURE);
	}

	@Test
	@DisplayName("a capture with no escrow posted leaves the bounty untouched")
	void captureWithNoEscrowLeavesBounty() {
		bounty.addNotoriety(BigDecimal.valueOf(12));

		capture.capture(player, mock(CivilianNpc.class));

		assertEquals(0, BigDecimal.valueOf(12).compareTo(bounty.getNotoriety()));
		verify(detainment).handcuff(player, ArrestOrigin.DEAD_OR_ALIVE);
	}

	@Test
	@DisplayName("captorOf is the dispatcher's answer for that player")
	void captorOfDelegates() {
		CivilianNpc captor = mock(CivilianNpc.class);
		when(hunters.captor(player)).thenReturn(captor);

		assertSame(captor, capture.captorOf(player));
		assertEquals(null, capture.captorOf(mock(Player.class)));
		verify(hunters, org.mockito.Mockito.times(2)).captor(org.mockito.ArgumentMatchers.any());
		org.mockito.Mockito.verifyNoMoreInteractions(detainment);
	}
}
