package org.luckyraven.gangland.copsncrooks.detainment.bail;

import org.bukkit.entity.Player;
import org.luckyraven.gangland.copsncrooks.detainment.ArrestOrigin;
import org.luckyraven.gangland.copsncrooks.detainment.DetainedPlayer;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentRegistry;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentCostsContract;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentEconomyContract;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentEconomyContract.ChargeResult;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleasePipeline;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleaseReason;
import org.luckyraven.gangland.copsncrooks.detainment.settings.FriendBailSettings;
import org.luckyraven.gangland.copsncrooks.detainment.sound.DetainmentSoundContract;
import org.luckyraven.keystone.cooldown.CooldownService;
import org.luckyraven.keystone.cooldown.InMemoryCooldownService;

import java.time.Clock;
import java.util.function.Supplier;

/**
 * Bail payment service. Charges the player's balance and routes successful releases through the {@link ReleasePipeline}
 * so seized items are restored.
 */
public class BailService {

	private final DetainmentService         detainmentService;
	private final DetainmentRegistry        detainmentRegistry;
	private final DetainmentCostsContract   costs;
	private final DetainmentEconomyContract economy;
	private final ReleasePipeline           releasePipeline;
	private final DetainmentSoundContract   sounds;
	// 0.22.0 bail: friend bail collaborators; settings is a supplier so a detainment.yml reload is honoured
	private final Supplier<FriendBailSettings> friendSettings;
	private final CooldownService           cooldowns;
	private final Clock                     clock;

	public BailService(DetainmentService detainmentService, DetainmentRegistry detainmentRegistry,
	                   DetainmentCostsContract costs, DetainmentEconomyContract economy,
	                   ReleasePipeline releasePipeline, DetainmentSoundContract sounds) {
		this(detainmentService, detainmentRegistry, costs, economy, releasePipeline, sounds,
		     () -> FriendBailSettings.DEFAULT, new InMemoryCooldownService(), Clock.systemUTC());
	}

	public BailService(DetainmentService detainmentService, DetainmentRegistry detainmentRegistry,
	                   DetainmentCostsContract costs, DetainmentEconomyContract economy,
	                   ReleasePipeline releasePipeline, DetainmentSoundContract sounds,
	                   Supplier<FriendBailSettings> friendSettings, CooldownService cooldowns, Clock clock) {
		this.detainmentService  = detainmentService;
		this.detainmentRegistry = detainmentRegistry;
		this.costs              = costs;
		this.economy            = economy;
		this.releasePipeline    = releasePipeline;
		this.sounds             = sounds;
		this.friendSettings     = friendSettings;
		this.cooldowns          = cooldowns;
		this.clock              = clock;
	}

	public double computeCost(Player player) {
		DetainedPlayer detained = detainmentRegistry.getDetainedPlayers().get(player.getUniqueId());
		int wanted = DetainedPlayer.wantedAtArrestOf(detained);
		// 0.21.0: no row -> CUFFED -> unscaled
		ArrestOrigin origin = detained == null ? ArrestOrigin.CUFFED : detained.originOrDefault();
		return costs.computeBailCost(wanted) * costs.getBailMultiplier(origin);
	}

	public BailResult tryPayBail(Player player) {
		if (!detainmentService.isJailed(player)) return BailResult.NOT_JAILED;

		double cost = computeCost(player);

		ChargeResult result = economy.tryCharge(player, cost);
		switch (result) {
			case INSUFFICIENT_FUNDS:
				return BailResult.INSUFFICIENT_FUNDS;
			case ECONOMY_ERROR:
				return BailResult.ECONOMY_ERROR;
			case SUCCESS:
			default:
				break;
		}

		sounds.playBailSuccess(player);
		releasePipeline.release(player, ReleaseReason.BAIL);
		return BailResult.SUCCESS;
	}

	/**
	 * 0.22.0: {@code payer} pays the bail of the jailed {@code target} from his own wallet. TDD stub.
	 *
	 * @since 0.22.0
	 */
	public BailResult tryPayBailFor(Player payer, Player target) {
		throw new UnsupportedOperationException("TDD stub");
	}
}
