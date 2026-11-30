package org.luckyraven.gangland.copsncrooks.hunter.license;

import org.bukkit.entity.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentEconomyContract;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentEconomyContract.ChargeResult;
import org.luckyraven.gangland.copsncrooks.hunter.HunterSettings;
import org.luckyraven.gangland.copsncrooks.support.FakeRepository;
import org.luckyraven.keystone.persistence.repository.IRepository;
import org.mockito.ArgumentCaptor;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.22.0 P-LIC-1 (lane licence): {@link LicenseService}. The licence is bought from the wallet for {@code Price}, lasts
 * {@code Days} real days by an injected clock, survives a reload through its repository, and a second run only shows
 * the expiry. Every number is passed in, so these tests do not depend on the shipped defaults.
 */
@DisplayName("LicenseService (P-LIC-1)")
class LicenseServiceTest {

	private static final long DAY = 86_400_000L;
	private static final UUID STEVE = UUID.fromString("00000000-0000-0000-0000-0000000000a1");

	private static HunterSettings.License license(boolean enabled, double price, int days) {
		return new HunterSettings.License(enabled, price, days, 1800, 30, 5, 3, 0.25, 2500);
	}

	private final AtomicLong                now      = new AtomicLong(1_000_000_000L);
	private final FakeRepository<HunterLicense> repo = new FakeRepository<>();
	private final DetainmentEconomyContract economy  = mock(DetainmentEconomyContract.class);
	private final Player                    steve    = mock(Player.class);
	private HunterSettings.License          settings = license(true, 5000, 7);
	private LicenseService                  service;

	@BeforeEach
	void setUp() {
		when(steve.getUniqueId()).thenReturn(STEVE);
		when(steve.isOnline()).thenReturn(true);
		when(economy.tryCharge(any(Player.class), anyDouble())).thenReturn(ChargeResult.SUCCESS);
		service = new LicenseService(() -> settings, repo, economy, now::get);
		service.onInitialize(true);
	}

	@Test
	@DisplayName("buying charges the price once and licenses for Days real days by the clock")
	void buyChargesAndExpires() {
		long start = now.get();

		LicenseService.Receipt receipt = service.buy(steve);

		assertEquals(LicenseService.Result.BOUGHT, receipt.result());
		assertEquals(start + 7 * DAY, receipt.expiresAt());
		verify(economy).tryCharge(steve, 5000.0);
		assertTrue(service.isLicensed(STEVE));
		assertEquals(start + 7 * DAY, service.expiresAt(STEVE));

		now.set(start + 7 * DAY - 1);
		assertTrue(service.isLicensed(STEVE), "one millisecond before the expiry he is still licensed");

		now.set(start + 7 * DAY);
		assertFalse(service.isLicensed(STEVE), "at the expiry the licence has run out");
		assertEquals(0, service.expiresAt(STEVE), "an expired licence has no expiry to show");
	}

	@Test
	@DisplayName("a new licence is saved through the repository with its expiry")
	void buySavesTheRow() {
		service.buy(steve);

		assertEquals(List.of(new HunterLicense(STEVE, now.get() + 7 * DAY)), repo.saved);
	}

	@Test
	@DisplayName("a second run while licensed shows the same expiry and charges nothing")
	void secondRunShowsTheExpiry() {
		LicenseService.Receipt first = service.buy(steve);
		now.addAndGet(DAY);

		LicenseService.Receipt second = service.buy(steve);

		assertEquals(LicenseService.Result.ALREADY_LICENSED, second.result());
		assertEquals(first.expiresAt(), second.expiresAt());
		verify(economy, times(1)).tryCharge(any(Player.class), anyDouble());
		assertEquals(1, repo.saved.size(), "nothing new is saved");
	}

	@Test
	@DisplayName("an expired licence can be bought again and is charged again")
	void expiredCanBeBoughtAgain() {
		service.buy(steve);
		now.addAndGet(8 * DAY);

		LicenseService.Receipt again = service.buy(steve);

		assertEquals(LicenseService.Result.BOUGHT, again.result());
		assertEquals(now.get() + 7 * DAY, again.expiresAt());
		verify(economy, times(2)).tryCharge(steve, 5000.0);
	}

	@Test
	@DisplayName("a short wallet buys nothing: INSUFFICIENT_FUNDS, no licence, no row")
	void shortWallet() {
		when(economy.tryCharge(any(Player.class), anyDouble())).thenReturn(ChargeResult.INSUFFICIENT_FUNDS);

		LicenseService.Receipt receipt = service.buy(steve);

		assertEquals(LicenseService.Result.INSUFFICIENT_FUNDS, receipt.result());
		assertEquals(0, receipt.expiresAt());
		assertFalse(service.isLicensed(STEVE));
		assertTrue(repo.saved.isEmpty());
	}

	@Test
	@DisplayName("an economy error buys nothing either")
	void economyError() {
		when(economy.tryCharge(any(Player.class), anyDouble())).thenReturn(ChargeResult.ECONOMY_ERROR);

		assertEquals(LicenseService.Result.ECONOMY_ERROR, service.buy(steve).result());
		assertFalse(service.isLicensed(STEVE));
	}

	@Test
	@DisplayName("Enabled false: DISABLED, nothing is charged, enabled() is false")
	void disabled() {
		settings = license(false, 5000, 7);

		assertFalse(service.enabled());
		assertEquals(LicenseService.Result.DISABLED, service.buy(steve).result());
		verify(economy, never()).tryCharge(any(Player.class), anyDouble());
		assertFalse(service.isLicensed(STEVE));
	}

	@Test
	@DisplayName("the settings are read on every buy, so a reload of hunters.yml applies at once")
	void settingsAreLive() {
		settings = license(true, 250, 1);

		LicenseService.Receipt receipt = service.buy(steve);

		verify(economy).tryCharge(steve, 250.0);
		assertEquals(now.get() + DAY, receipt.expiresAt());
	}

	@Test
	@DisplayName("a persisted licence is loaded at initialize: licensed after a restart, an expired row is not")
	void persistedLicencesLoad() {
		UUID alex = UUID.fromString("00000000-0000-0000-0000-0000000000b2");
		repo.seed(List.of(new HunterLicense(STEVE, now.get() + DAY), new HunterLicense(alex, now.get() - 1)));
		LicenseService reloaded = new LicenseService(() -> settings, repo, economy, now::get);

		reloaded.onInitialize(true);

		assertTrue(reloaded.isLicensed(STEVE));
		assertFalse(reloaded.isLicensed(alex));
	}

	@Test
	@DisplayName("onClear forgets the memory (a reload), onInitialize reads the repository again")
	void clearAndReload() {
		service.buy(steve);
		service.onClear();
		assertFalse(service.isLicensed(STEVE));

		service.onInitialize(false);

		assertTrue(service.isLicensed(STEVE), "the saved row comes back");
	}

	@Test
	@DisplayName("the repository's data supplier is wired to the licences in memory (autosave/shutdown)")
	@SuppressWarnings("unchecked")
	void dataSupplierWired() {
		IRepository<HunterLicense> repository = mock(IRepository.class);
		LicenseService             fresh      = new LicenseService(() -> settings, repository, economy, now::get);
		fresh.onInitialize(true);
		fresh.buy(steve);

		ArgumentCaptor<Supplier<Collection<HunterLicense>>> supplier = ArgumentCaptor.forClass(Supplier.class);
		verify(repository).setDataSupplier(supplier.capture());

		assertEquals(List.of(new HunterLicense(STEVE, now.get() + 7 * DAY)), List.copyOf(supplier.getValue().get()));
	}
}
