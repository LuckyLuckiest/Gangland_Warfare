package org.luckyraven.gangland.copsncrooks.detainment.bail;

import lombok.CustomLog;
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
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Bail payment service. Charges the player's balance and routes successful releases through the {@link ReleasePipeline}
 * so seized items are restored.
 */
@CustomLog
public class BailService {

	private static final String COOLDOWN_NAME = "bail_friend";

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
	// ponytail: memory only, a restart resets the cap window (documented in detainment.yml)
	private final Map<UUID, Deque<Instant>> friendBailsByTarget = new HashMap<>();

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
	 * 0.22.0: {@code payer} pays the bail of the jailed {@code target} from his own wallet. Refusals and failed charges
	 * stamp neither the payer's cooldown nor the target's cap.
	 *
	 * @since 0.22.0
	 */
	public BailResult tryPayBailFor(Player payer, Player target) {
		double cost = target == null ? 0 : computeCost(target);
		BailResult result = chargeFriendBail(payer, target, cost);
		String targetName = target == null ? "none" : target.getName();
		if (result == BailResult.SUCCESS || result == BailResult.INSUFFICIENT_FUNDS || result == BailResult.ECONOMY_ERROR) {
			log.info("BAIL friend {} -> {} cost={} result={}", payer.getName(), targetName, cost, result);
		} else {
			log.debug("BAIL friend {} -> {} result={}", payer.getName(), targetName, result);
		}
		return result;
	}

	private BailResult chargeFriendBail(Player payer, Player target, double cost) {
		FriendBailSettings cfg = friendSettings.get();
		if (!cfg.enabled()) return BailResult.DISABLED;
		if (target != null && payer.getUniqueId().equals(target.getUniqueId())) return BailResult.SELF;
		if (target == null || !target.isOnline()) return BailResult.TARGET_OFFLINE;
		// CJ-40: the jailed check sits right before the charge, so a payer who lost a race to a release is not billed
		if (!detainmentService.isJailed(target)) return BailResult.TARGET_NOT_JAILED;
		if (detainmentService.isRestrained(payer)) return BailResult.PAYER_RESTRAINED;
		if (cfg.cooldownSeconds() > 0 && cooldowns.isActive(payer.getUniqueId(), COOLDOWN_NAME)) {
			return BailResult.COOLDOWN;
		}

		Duration window = Duration.ofHours(cfg.targetCapHours());
		if (cfg.targetCap() > 0 && receivedWithin(target.getUniqueId(), window) >= cfg.targetCap()) {
			return BailResult.TARGET_CAP;
		}

		ChargeResult charge = economy.tryCharge(payer, cost);
		switch (charge) {
			case INSUFFICIENT_FUNDS:
				return BailResult.INSUFFICIENT_FUNDS;
			case ECONOMY_ERROR:
				return BailResult.ECONOMY_ERROR;
			case SUCCESS:
			default:
				break;
		}

		sounds.playBailSuccess(target);
		releasePipeline.release(target, ReleaseReason.BAIL);
		if (cfg.cooldownSeconds() > 0) {
			cooldowns.start(payer.getUniqueId(), COOLDOWN_NAME, Duration.ofSeconds(cfg.cooldownSeconds()));
		}
		synchronized (friendBailsByTarget) {
			friendBailsByTarget.computeIfAbsent(target.getUniqueId(), id -> new ArrayDeque<>()).addLast(clock.instant());
		}
		return BailResult.SUCCESS;
	}

	/** Friend bails the target received inside {@code window}; older stamps are dropped. */
	private int receivedWithin(UUID target, Duration window) {
		Instant cutoff = clock.instant().minus(window);
		synchronized (friendBailsByTarget) {
			Deque<Instant> stamps = friendBailsByTarget.get(target);
			if (stamps == null) return 0;
			stamps.removeIf(stamp -> !stamp.isAfter(cutoff));
			if (stamps.isEmpty()) {
				friendBailsByTarget.remove(target);
				return 0;
			}
			return stamps.size();
		}
	}
}
