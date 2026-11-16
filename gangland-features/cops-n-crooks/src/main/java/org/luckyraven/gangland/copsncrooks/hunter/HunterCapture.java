package org.luckyraven.gangland.copsncrooks.hunter;

import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.civilians.npc.npc.CivilianNpc;
import org.luckyraven.gangland.copsncrooks.detainment.ArrestOrigin;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.transit.TransitService;
import org.luckyraven.gangland.copsncrooks.wanted.report.CopCrimeReports;
import org.luckyraven.gangland.core.user.User;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.keystone.bean.Qualifier;
import org.luckyraven.keystone.util.ChatUtil;

import java.util.Map;

/**
 * 0.22.0 P-HUNT-4 (alive capture): what happens to a player whose lethal hit landed next to a posse member.
 * {@code BustedListener} asks {@link #captorOf} after its cop branch found nobody, cancels the hit, and calls
 * {@link #capture}.
 *
 * @since 0.22.0
 */
public class HunterCapture {

	private final HunterDispatcher      hunters;
	private final DetainmentService     detainment;
	private final TransitService        transit;
	private final CopCrimeReports       reports;
	private final UserManager<Player>   users;
	private final HunterMessages        messages;

	public HunterCapture(HunterDispatcher hunters, DetainmentService detainment, TransitService transit,
	                     CopCrimeReports reports, @Qualifier("online") UserManager<Player> users,
	                     HunterMessages messages) {
		this.hunters    = hunters;
		this.detainment = detainment;
		this.transit    = transit;
		this.reports    = reports;
		this.users      = users;
		this.messages   = messages;
	}

	/** The living posse member of the player's own posse within Capture_Radius; null when none. */
	@Nullable
	public CivilianNpc captorOf(Player player) {
		return hunters.captor(player);
	}

	/**
	 * Cuffs the player with origin DEAD_OR_ALIVE, schedules his transit, drops his open witness cases, burns the posted
	 * escrow (claimPosted, nobody paid; notoriety stays), shows the captured title and ends the posse CAPTURE.
	 */
	public void capture(Player player, CivilianNpc captor) {
		detainment.handcuff(player, ArrestOrigin.DEAD_OR_ALIVE);
		transit.schedule(player);
		reports.drop(player, "captured");

		User<Player> user = users.getUser(player);
		if (user != null) user.getBounty().claimPosted();

		ChatUtil.sendTitle(player, messages.format(HunterMessages.Key.CAPTURED_TITLE, Map.of()),
		                   messages.format(HunterMessages.Key.CAPTURED_SUBTITLE, Map.of()));
		hunters.end(player.getUniqueId(), HunterDispatcher.End.CAPTURE);
	}
}
