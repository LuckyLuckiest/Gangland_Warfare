package org.luckyraven.gangland.copsncrooks.detainment.settings;

/**
 * {@code Detainment.Bail.Friend} of {@code copsncrooks/detainment.yml}.
 *
 * @param enabled        players may pay a jailed player's bail
 * @param cooldownSeconds how long a payer waits between friend bails
 * @param targetCap      most friend bails one player can receive per {@code targetCapHours}
 * @param targetCapHours window of {@code targetCap}
 *
 * @since 0.22.0
 */
public record FriendBailSettings(boolean enabled, int cooldownSeconds, int targetCap, int targetCapHours) {

	/** The in-code defaults, equal to the shipped detainment.yml. */
	public static final FriendBailSettings DEFAULT = new FriendBailSettings(true, 300, 2, 24);
}
