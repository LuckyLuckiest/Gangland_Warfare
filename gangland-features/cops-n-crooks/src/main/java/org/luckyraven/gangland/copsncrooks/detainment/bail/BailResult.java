package org.luckyraven.gangland.copsncrooks.detainment.bail;

public enum BailResult {
	SUCCESS,
	INSUFFICIENT_FUNDS,
	ECONOMY_ERROR,
	NOT_JAILED,
	// 0.22.0 bail: paying a friend's bail (BailService#tryPayBailFor)
	SELF,
	TARGET_NOT_JAILED,
	TARGET_OFFLINE,
	PAYER_RESTRAINED,
	COOLDOWN,
	TARGET_CAP,
	/** {@code Detainment.Bail.Friend.Enabled} is false. */
	DISABLED
}
