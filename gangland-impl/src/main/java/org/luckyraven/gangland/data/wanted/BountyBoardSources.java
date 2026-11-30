package org.luckyraven.gangland.data.wanted;

import org.bukkit.entity.Player;
import org.luckyraven.gangland.core.user.User;
import org.luckyraven.gangland.file.configuration.Settings;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Rows for the phone's bounty board pages ({@code phone_bounty_list}, {@code phone_wanted_list}): online players only,
 * the viewer never listed.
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
		return BOUNTIES.equals(source) || WANTED.equals(source);
	}

	/** Placeholder rows ({@code player}, {@code posted}, {@code stars}) for {@code source}, viewer excluded. */
	public List<Map<String, String>> entries(Player viewer, String source) {
		if (!supports(source)) {
			return List.of();
		}

		List<User<Player>> others = online.get().stream()
				.filter(user -> !user.getUser().getUniqueId().equals(viewer.getUniqueId()))
				.toList();

		if (BOUNTIES.equals(source)) {
			return others.stream()
					.filter(user -> user.getBounty().getPostedAmount().signum() > 0)
					.sorted(Comparator.comparing((User<Player> user) -> user.getBounty().getPostedAmount()).reversed())
					.map(BountyBoardSources::row)
					.toList();
		}

		return others.stream()
				.filter(user -> user.getWanted().getLevel() >= 1)
				.sorted(Comparator.comparingInt((User<Player> user) -> user.getWanted().getLevel()).reversed())
				.map(BountyBoardSources::row)
				.toList();
	}

	private static Map<String, String> row(User<Player> user) {
		BigDecimal posted = user.getBounty().getPostedAmount();
		return Map.of(
				"player", user.getUser().getName(),
				"posted", Settings.getMoneySymbol() + Settings.formatAmount(posted),
				"stars", user.getWanted().getLevelStars(),
				"level", String.valueOf(user.getWanted().getLevel()));
	}

}
