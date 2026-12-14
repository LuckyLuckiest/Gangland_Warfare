package org.luckyraven.gangland.copsncrooks.detainment.bribe;

import lombok.RequiredArgsConstructor;
import org.bukkit.entity.Player;
import org.luckyraven.gangland.copsncrooks.detainment.DetainedPlayer;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentRegistry;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentCostsContract;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentEconomyContract;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentEconomyContract.ChargeResult;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleasePipeline;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleaseReason;
import org.luckyraven.gangland.copsncrooks.detainment.sound.DetainmentSoundContract;
import org.luckyraven.gangland.copsncrooks.detainment.wanted.WantedClearContract;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CuffLockRegistry;
import org.luckyraven.gangland.core.wanted.WantedCause;

import org.luckyraven.gangland.copsncrooks.bag.BagFunding;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;

/**
 * Handles both bribe paths:
 * <ul>
 *   <li>{@link #tryHandcuffBribe} — while HANDCUFFED, right-click the cuffing cop and pay to walk free.</li>
 *   <li>{@link #tryJailBribe} — from the jail paperwork GUI; cheaper but rolls {@code Success_Chance}. On failure the
 *       money is still consumed and the sentence is extended.</li>
 * </ul>
 */
@RequiredArgsConstructor
public class BribeService {

	private final DetainmentService         detainmentService;
	private final DetainmentRegistry        detainmentRegistry;
	private final DetainmentCostsContract   costs;
	private final DetainmentEconomyContract economy;
	private final WantedClearContract       wantedClearContract;
	private final ReleasePipeline           releasePipeline;
	private final CuffLockRegistry          cuffLockRegistry;
	private final DetainmentSoundContract   sounds;

	/** 0.20.0: the bag a bribe draws from first (installed by BagModuleConfig); null = wallet only. */
	private BagFunding bagFunding;

	/** 0.23.2: prisoner id -> the id of the cop leading his transport leg, or null (set by TransportModuleConfig). */
	private Function<UUID, UUID> transportLead = prisoner -> null;

	/** @since 0.23.2 */
	public void setTransportLead(Function<UUID, UUID> transportLead) {
		this.transportLead = transportLead;
	}

	/** @since 0.23.2 */
	public boolean mayBribe(UUID prisonerId, CopNpc cop) {
		UUID copId = cop.getNpc().getUniqueId();
		UUID owner = cuffLockRegistry.getOwner(prisonerId);
		if (owner != null) return owner.equals(copId);
		return copId.equals(transportLead.apply(prisonerId));
	}

	/** @since 0.20.0 */
	public void setBagFunding(BagFunding bagFunding) {
		this.bagFunding = bagFunding;
	}

	/** Bag first, then the wallet for the rest; the bag is debited only once the wallet part succeeded. */
	private ChargeResult charge(Player player, double cost) {
		if (bagFunding == null) return economy.tryCharge(player, cost);

		BigDecimal price      = BigDecimal.valueOf(cost);
		BigDecimal fromBag    = bagFunding.available(player).min(price);
		BigDecimal fromWallet = price.subtract(fromBag);
		if (fromWallet.signum() > 0) {
			ChargeResult result = economy.tryCharge(player, fromWallet.doubleValue());
			if (result != ChargeResult.SUCCESS) return result;
		}
		if (fromBag.signum() > 0) {
			bagFunding.debit(player, fromBag);
			bagFunding.announceBribe(player, fromBag, fromWallet);
		}
		return ChargeResult.SUCCESS;
	}

	// ── Handcuff bribe ───────────────────────────────────────────────────────

	public double computeHandcuffBribeCost(Player player) {
		int wantedLevel = wantedClearContract.getWantedLevel(player.getUniqueId());
		return costs.computeHandcuffBribeCost(wantedLevel);
	}

	public BribeResult tryHandcuffBribe(Player player, CopNpc cop) {
		if (!detainmentService.isHandcuffed(player)) return BribeResult.NOT_HANDCUFFED;

		UUID copId    = cop.getNpc().getUniqueId();
		UUID playerId = player.getUniqueId();

		if (!mayBribe(playerId, cop)) return BribeResult.WRONG_COP;

		double cost = computeHandcuffBribeCost(player);

		ChargeResult result = charge(player, cost);
		switch (result) {
			case INSUFFICIENT_FUNDS:
				return BribeResult.INSUFFICIENT_FUNDS;
			case ECONOMY_ERROR:
				return BribeResult.ECONOMY_ERROR;
			case SUCCESS:
			default:
				break;
		}

		wantedClearContract.clearWanted(playerId, WantedCause.BRIBE);
		sounds.playBribeSuccess(player);
		releasePipeline.release(player, ReleaseReason.HANDCUFF_BRIBE);
		cop.transitionTo(CopState.RETURNING);
		return BribeResult.SUCCESS;
	}

	// ── Jail bribe ───────────────────────────────────────────────────────────

	public double computeJailBribeCost(Player player) {
		DetainedPlayer detained = detainmentRegistry.getDetainedPlayers().get(player.getUniqueId());
		int wanted = DetainedPlayer.wantedAtArrestOf(detained);
		return costs.computeJailBribeCost(wanted);
	}

	public BribeResult tryJailBribe(Player player) {
		if (!detainmentService.isJailed(player)) return BribeResult.NOT_JAILED;

		double cost = computeJailBribeCost(player);

		ChargeResult result = charge(player, cost);
		switch (result) {
			case INSUFFICIENT_FUNDS:
				return BribeResult.INSUFFICIENT_FUNDS;
			case ECONOMY_ERROR:
				return BribeResult.ECONOMY_ERROR;
			case SUCCESS:
			default:
				break;
		}

		double roll = ThreadLocalRandom.current().nextDouble();
		if (roll > costs.getJailBribeSuccessChance()) {
			extendSentence(player);
			sounds.playBribeFail(player);
			return BribeResult.FAIL;
		}

		sounds.playBribeSuccess(player);
		releasePipeline.release(player, ReleaseReason.JAIL_BRIBE);
		return BribeResult.SUCCESS;
	}

	private void extendSentence(Player player) {
		DetainedPlayer detained = detainmentRegistry.getDetainedPlayers().get(player.getUniqueId());
		if (detained == null) return;

		long penaltyMs = costs.getJailBribeFailPenaltySeconds() * 1000L;
		long currentExpiry = detained.getSentenceExpiresAt() == null
		                     ? System.currentTimeMillis()
		                     : detained.getSentenceExpiresAt();
		long newExpiry = Math.max(System.currentTimeMillis(), currentExpiry) + penaltyMs;
		detained.setSentenceExpiresAt(newExpiry);
		detainmentRegistry.save(detained);
	}
}
