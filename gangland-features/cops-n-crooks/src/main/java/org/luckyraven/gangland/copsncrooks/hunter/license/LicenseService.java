package org.luckyraven.gangland.copsncrooks.hunter.license;

import lombok.CustomLog;
import org.bukkit.entity.Player;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentEconomyContract;
import org.luckyraven.gangland.copsncrooks.hunter.HunterSettings;
import org.luckyraven.keystone.bean.BeanLifecycle;
import org.luckyraven.keystone.persistence.repository.IRepository;

import java.util.UUID;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * The bounty hunter licence (0.22.0, P-LIC-1): bought once from the wallet, valid {@code Days} real days, persisted in
 * {@code hunter_license}. Main thread only.
 *
 * @since 0.22.0
 */
@CustomLog
public final class LicenseService implements BeanLifecycle {

	/** What {@link #buy} did. */
	public enum Result {
		BOUGHT,
		ALREADY_LICENSED,
		DISABLED,
		INSUFFICIENT_FUNDS,
		ECONOMY_ERROR
	}

	/** The outcome of one {@link #buy} and the licence's expiry (epoch ms) after it; 0 when there is none. */
	public record Receipt(Result result, long expiresAt) {
	}

	public LicenseService(Supplier<HunterSettings.License> settings, IRepository<HunterLicense> repository,
	                      DetainmentEconomyContract economy, LongSupplier clock) {
	}

	/** {@code Hunters.License.Enabled}. */
	public boolean enabled() {
		throw new UnsupportedOperationException("TDD stub");
	}

	/**
	 * Charges {@code Price} from the wallet and licenses the player for {@code Days} days; an already licensed player is
	 * told the expiry and charged nothing.
	 */
	public Receipt buy(Player player) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** Whether {@code playerId} holds a licence that has not run out. */
	public boolean isLicensed(UUID playerId) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** The expiry (epoch ms) of the player's licence; 0 when he has none or it ran out. */
	public long expiresAt(UUID playerId) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Override
	public void onInitialize(boolean firstLoad) {
		throw new UnsupportedOperationException("TDD stub");
	}

	@Override
	public void onClear() {
		throw new UnsupportedOperationException("TDD stub");
	}
}
