package org.luckyraven.gangland.data.wanted;

import org.bukkit.entity.Player;
import org.luckyraven.gangland.core.user.User;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Rows for the phone's bounty board pages ({@code phone_bounty_list}, {@code phone_wanted_list}): online players only,
 * the viewer never listed. TDD stub: behaviour lands in the green chunk.
 */
public final class BountyBoardSources {

	public static final String BOUNTIES = "bounties";
	public static final String WANTED   = "wanted";

	private final Supplier<Collection<User<Player>>> online;

	public BountyBoardSources(Supplier<Collection<User<Player>>> online) {
		this.online = online;
	}

	/** True for the source ids this class answers ({@link #BOUNTIES}, {@link #WANTED}). */
	public boolean supports(String source) {
		return false;
	}

	/** Placeholder rows ({@code player}, {@code posted}, {@code stars}) for {@code source}, viewer excluded. */
	public List<Map<String, String>> entries(Player viewer, String source) {
		throw new UnsupportedOperationException("TDD stub");
	}

}
