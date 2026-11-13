package org.luckyraven.gangland.copsncrooks.hunter.license;

import lombok.CustomLog;
import org.bukkit.entity.Player;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentEconomyContract;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentEconomyContract.ChargeResult;
import org.luckyraven.gangland.copsncrooks.hunter.HunterSettings;
import org.luckyraven.keystone.bean.BeanLifecycle;
import org.luckyraven.keystone.persistence.repository.IRepository;

import java.util.HashMap;
import java.util.Map;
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

	private static final long DAY_MILLIS = 86_400_000L;

	private final Supplier<HunterSettings.License> settings;
	private final IRepository<HunterLicense>       repository;
	private final DetainmentEconomyContract        economy;
	private final LongSupplier                     clock;
	private final Map<UUID, HunterLicense>         memory = new HashMap<>();

	public LicenseService(Supplier<HunterSettings.License> settings, IRepository<HunterLicense> repository,
	                      DetainmentEconomyContract economy, LongSupplier clock) {
		this.settings = settings;
		this.repository = repository;
		this.economy = economy;
		this.clock = clock;
	}

	/** {@code Hunters.License.Enabled}. */
	public boolean enabled() {
		return settings.get().enabled();
	}

	/**
	 * Charges {@code Price} from the wallet and licenses the player for {@code Days} days; an already licensed player is
	 * told the expiry and charged nothing.
	 */
	public Receipt buy(Player player) {
		HunterSettings.License license = settings.get();
		if (!license.enabled()) {
			return new Receipt(Result.DISABLED, 0);
		}

		UUID playerId = player.getUniqueId();
		long now = clock.getAsLong();
		HunterLicense existing = memory.get(playerId);
		if (existing != null && now < existing.expiresAt()) {
			return new Receipt(Result.ALREADY_LICENSED, existing.expiresAt());
		}

		if (license.price() > 0) {
			ChargeResult charge = economy.tryCharge(player, license.price());
			if (charge == ChargeResult.INSUFFICIENT_FUNDS) {
				return new Receipt(Result.INSUFFICIENT_FUNDS, 0);
			}
			if (charge == ChargeResult.ECONOMY_ERROR) {
				return new Receipt(Result.ECONOMY_ERROR, 0);
			}
		}

		long expiresAt = now + license.days() * DAY_MILLIS;
		HunterLicense row = new HunterLicense(playerId, expiresAt);
		memory.put(playerId, row);
		repository.save(row);
		log.debug("LICENSE buy {} until={}", player.getName(), expiresAt);
		return new Receipt(Result.BOUGHT, expiresAt);
	}

	/** Whether {@code playerId} holds a licence that has not run out. */
	public boolean isLicensed(UUID playerId) {
		HunterLicense row = memory.get(playerId);
		return row != null && clock.getAsLong() < row.expiresAt();
	}

	/** The expiry (epoch ms) of the player's licence; 0 when he has none or it ran out. */
	public long expiresAt(UUID playerId) {
		return isLicensed(playerId) ? memory.get(playerId).expiresAt() : 0;
	}

	@Override
	public void onInitialize(boolean firstLoad) {
		memory.clear();
		for (HunterLicense license : repository.loadAll()) {
			memory.put(license.playerId(), license);
		}
		repository.setDataSupplier(memory::values);
	}

	@Override
	public void onClear() {
		memory.clear();
	}
}
