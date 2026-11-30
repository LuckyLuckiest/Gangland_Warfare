package org.luckyraven.gangland.copsncrooks.record;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.keystone.persistence.repository.IRepository;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.luckyraven.gangland.copsncrooks.record.RecordFixture.ALEX;
import static org.luckyraven.gangland.copsncrooks.record.RecordFixture.DAY;
import static org.luckyraven.gangland.copsncrooks.record.RecordFixture.STEVE;
import static org.luckyraven.gangland.copsncrooks.record.RecordFixture.T0;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/** {@link CriminalRecord} (0.22.0, P-REC-1..4, D-22-24..26): write, cooling, serve, pay, load. */
@DisplayName("CriminalRecord - district bounties from stored crimes")
class CriminalRecordTest {

	private final RecordFixture fx = new RecordFixture();

	@SuppressWarnings("unchecked")
	private static IRepository<RecordEntry> mockRepository() {
		return mock(IRepository.class);
	}

	@Test
	@DisplayName("write: Store_Robbery in Market is an OPEN entry with heat 200 and district Market, saved; bounty 2,000")
	void write_storesDistrictAndHeat() {
		RecordEntry entry = fx.record.write(STEVE, "Store_Robbery", 200, "Market");

		assertEquals(STEVE, entry.uuid());
		assertEquals("Store_Robbery", entry.crimeId());
		assertEquals(200, entry.heat());
		assertEquals("Market", entry.district());
		assertEquals(T0, entry.at());
		assertEquals(RecordStatus.OPEN, entry.status());
		assertEquals(List.of(entry), fx.repo.saved);
		assertEquals(2000L, fx.record.districtBounty(STEVE, "Market", T0));
	}

	@Test
	@DisplayName("write: ids are unique and rising")
	void write_idsRise() {
		RecordEntry first  = fx.record.write(STEVE, "Car_Theft", 60, "Docks");
		RecordEntry second = fx.record.write(ALEX, "Car_Theft", 60, "Docks");

		assertTrue(second.id() > first.id());
	}

	@Test
	@DisplayName("load (restart): saved rows come back, and the next id continues from the highest stored id + 1")
	void load_restoresAndContinuesIds() {
		fx.repo.seed(List.of(new RecordEntry(7, STEVE, "Kill_Cop", 150, "Market", T0, RecordStatus.OPEN),
		                     new RecordEntry(3, STEVE, "Car_Theft", 60, "Docks", T0, RecordStatus.SERVED)));

		fx.record.load();

		assertEquals(2, fx.record.sheet(STEVE).size());
		assertEquals(1500L, fx.record.districtBounty(STEVE, "Market", T0));
		assertEquals(0L, fx.record.districtBounty(STEVE, "Docks", T0));
		assertEquals(8L, fx.record.write(STEVE, "Kill_Cop", 150, "Market").id());
	}

	@Test
	@DisplayName("load twice (reload): rows are replaced, not doubled")
	void load_twiceDoesNotDouble() {
		fx.repo.seed(List.of(new RecordEntry(1, STEVE, "Kill_Cop", 150, "Market", T0, RecordStatus.OPEN)));

		fx.record.load();
		fx.record.load();

		assertEquals(1, fx.record.sheet(STEVE).size());
		assertEquals(1, fx.record.all().size());
	}

	@Test
	@DisplayName("all(): every player's entries (the repository data supplier)")
	void all_isEveryPlayersEntries() {
		fx.record.write(STEVE, "Kill_Cop", 150, "Market");
		fx.record.write(ALEX, "Car_Theft", 60, "Docks");

		Collection<RecordEntry> all = fx.record.all();

		assertEquals(2, all.size());
	}

	@Test
	@DisplayName("cooling: heat 300 -> 3,000; +1 day 2,250; +2 days 1,687 (floor); +23h59m still 3,000; clock behind = no cooling")
	void coolingPerFullDay() {
		fx.record.write(STEVE, "Kill_Cop", 300, "Market");

		assertEquals(3000L, fx.record.districtBounty(STEVE, "Market", T0));
		assertEquals(3000L, fx.record.districtBounty(STEVE, "Market", T0 + DAY - 1));
		assertEquals(2250L, fx.record.districtBounty(STEVE, "Market", T0 + DAY));
		assertEquals(1687L, fx.record.districtBounty(STEVE, "Market", T0 + 2 * DAY));
		assertEquals(3000L, fx.record.districtBounty(STEVE, "Market", T0 - 5 * DAY));
	}

	@Test
	@DisplayName("the two-argument bounty reads the record's clock")
	void districtBounty_usesClock() {
		fx.record.write(STEVE, "Kill_Cop", 300, "Market");
		fx.clock.addAndGet(DAY);

		assertEquals(2250L, fx.record.districtBounty(STEVE, "Market"));
	}

	@Test
	@DisplayName("each entry is floored on its own: two heat-300 crimes after 2 days are 3,374, not 3,375")
	void coolingFloorsPerEntry() {
		fx.record.write(STEVE, "Kill_Cop", 300, "Market");
		fx.record.write(STEVE, "Kill_Cop", 300, "Market");

		assertEquals(3374L, fx.record.districtBounty(STEVE, "Market", T0 + 2 * DAY));
	}

	@Test
	@DisplayName("an entry whose cooled value is below 1 counts 0")
	void entryBelowOneCountsZero() {
		fx.settings = RecordFixture.with(true, 1.0, 1000, 10000, 0.25, 1.0);
		fx.record.write(STEVE, "Car_Theft", 2, "Docks");

		assertEquals(1L, fx.record.districtBounty(STEVE, "Docks", T0 + 2 * DAY));
		assertEquals(0L, fx.record.districtBounty(STEVE, "Docks", T0 + 3 * DAY));
	}

	@Test
	@DisplayName("Bounty_Per_Heat and Cool_Share_Per_Day are read live: a reload changes the bounty at once")
	void settingsAreLive() {
		fx.record.write(STEVE, "Kill_Cop", 100, "Market");
		fx.settings = RecordFixture.with(true, 20.0, 1000, 10000, 0.5, 1.0);

		assertEquals(2000L, fx.record.districtBounty(STEVE, "Market", T0));
		assertEquals(1000L, fx.record.districtBounty(STEVE, "Market", T0 + DAY));
	}

	@Test
	@DisplayName("serve: every OPEN entry becomes SERVED in one save batch; worth 0 but kept on the sheet")
	void servedEntriesCountZero() {
		IRepository<RecordEntry> repo   = mockRepository();
		CriminalRecord           record = new CriminalRecord(repo, RecordFixture::spec, () -> T0);
		record.write(STEVE, "Kill_Cop", 150, "Market");
		record.write(STEVE, "Store_Robbery", 200, "Docks");

		int served = record.serve(STEVE);

		assertEquals(2, served);
		assertEquals(0L, record.districtBounty(STEVE, "Market", T0));
		assertEquals(0L, record.districtBounty(STEVE, "Docks", T0));
		assertEquals(2, record.sheet(STEVE).size());
		assertTrue(record.sheet(STEVE).stream().allMatch(e -> e.status() == RecordStatus.SERVED));
		verify(repo).saveAll(argThat(rows -> rows.size() == 2 &&
		                                     rows.stream().allMatch(e -> e.status() == RecordStatus.SERVED)));
	}

	@Test
	@DisplayName("serve touches only that player, and an arrest with nothing open saves nothing")
	void serve_onlyThatPlayer() {
		IRepository<RecordEntry> repo   = mockRepository();
		CriminalRecord           record = new CriminalRecord(repo, RecordFixture::spec, () -> T0);
		record.write(ALEX, "Kill_Cop", 150, "Market");

		assertEquals(0, record.serve(STEVE));

		assertEquals(1500L, record.districtBounty(ALEX, "Market", T0));
		verify(repo, never()).saveAll(any());
	}

	@Test
	@DisplayName("serve twice: the second finds nothing open")
	void serve_twice() {
		fx.record.write(STEVE, "Kill_Cop", 150, "Market");

		assertEquals(1, fx.record.serve(STEVE));
		assertEquals(0, fx.record.serve(STEVE));
	}

	@Test
	@DisplayName("a crime after an arrest is OPEN again (served ones are not reopened)")
	void crimeAfterArrestIsOpen() {
		fx.record.write(STEVE, "Kill_Cop", 150, "Market");
		fx.record.serve(STEVE);
		fx.record.write(STEVE, "Car_Theft", 60, "Market");

		assertEquals(600L, fx.record.districtBounty(STEVE, "Market", T0));
	}

	@Test
	@DisplayName("pay Market: Market is PAID (0), Docks is unchanged; one save batch")
	void paidOnlyThatDistrict() {
		IRepository<RecordEntry> repo   = mockRepository();
		CriminalRecord           record = new CriminalRecord(repo, RecordFixture::spec, () -> T0);
		record.write(STEVE, "Kill_Cop", 150, "Market");
		record.write(STEVE, "Kill_Cop", 150, "Market");
		record.write(STEVE, "Store_Robbery", 200, "Docks");

		int paid = record.pay(STEVE, "Market");

		assertEquals(2, paid);
		assertEquals(0L, record.districtBounty(STEVE, "Market", T0));
		assertEquals(2000L, record.districtBounty(STEVE, "Docks", T0));
		assertEquals(2, record.sheet(STEVE).stream().filter(e -> e.status() == RecordStatus.PAID).count());
		verify(repo).saveAll(argThat(rows -> rows.size() == 2 &&
		                                     rows.stream().allMatch(e -> e.status() == RecordStatus.PAID)));
	}

	@Test
	@DisplayName("pay: a district with nothing open pays 0 entries and saves nothing; another player's entries are safe")
	void pay_nothingOpen() {
		IRepository<RecordEntry> repo   = mockRepository();
		CriminalRecord           record = new CriminalRecord(repo, RecordFixture::spec, () -> T0);
		record.write(ALEX, "Kill_Cop", 150, "Market");

		assertEquals(0, record.pay(STEVE, "Market"));
		assertEquals(1500L, record.districtBounty(ALEX, "Market", T0));
		verify(repo, never()).saveAll(any());
	}

	@Test
	@DisplayName("a location without a district is written under Record.No_District ('City'); null and blank both")
	void noDistrictUsesCity() {
		assertEquals("City", fx.record.write(STEVE, "Car_Theft", 60, null).district());
		assertEquals("City", fx.record.write(STEVE, "Car_Theft", 60, "  ").district());
		fx.settings = new RecordSettings(true, 10.0, 1000, 10000, 0.25, "Wilds", 8.0, 1.0, 24.0, 120);
		assertEquals("Wilds", fx.record.write(STEVE, "Car_Theft", 60, null).district());
	}

	@Test
	@DisplayName("district names are matched ignoring case")
	void districtLookupIgnoresCase() {
		fx.record.write(STEVE, "Kill_Cop", 150, "Market");

		assertEquals(1500L, fx.record.districtBounty(STEVE, "market", T0));
		assertEquals(1, fx.record.pay(STEVE, "MARKET"));
	}

	@Test
	@DisplayName("a player with no crimes: empty sheet, bounty 0, no districts")
	void unknownPlayer() {
		assertTrue(fx.record.sheet(STEVE).isEmpty());
		assertEquals(0L, fx.record.districtBounty(STEVE, "Market", T0));
		assertTrue(fx.record.districts(STEVE).isEmpty());
		assertTrue(fx.record.openDistricts(STEVE).isEmpty());
	}

	@Test
	@DisplayName("districts: Market Kill_Cop x2 + Store_Robbery is heat 500 bounty 5,000; biggest bounty first; paid rows stay with 0")
	void districts_summary() {
		fx.record.write(STEVE, "Kill_Cop", 150, "Market");
		fx.record.write(STEVE, "Store_Robbery", 200, "Market");
		fx.record.write(STEVE, "Kill_Cop", 150, "Market");
		fx.record.write(STEVE, "Car_Theft", 60, "Northside");
		fx.record.write(STEVE, "Store_Robbery", 200, "Docks");
		fx.record.pay(STEVE, "Docks");

		List<CriminalRecord.District> districts = fx.record.districts(STEVE);

		assertEquals(List.of("Market", "Northside", "Docks"),
		             districts.stream().map(CriminalRecord.District::name).toList());
		CriminalRecord.District market = districts.get(0);
		assertEquals(500, market.heat());
		assertEquals(5000L, market.bounty());
		assertEquals(List.of("Kill_Cop", "Store_Robbery"), List.copyOf(market.crimes().keySet()));
		assertEquals(Map.of("Kill_Cop", 2, "Store_Robbery", 1), market.crimes());
		assertEquals(200, districts.get(2).heat());
		assertEquals(0L, districts.get(2).bounty());
	}

	@Test
	@DisplayName("openDistricts: only districts with a bounty above 0 now, biggest first (tab completion of pay)")
	void openDistricts_biggestFirstSkipsZero() {
		fx.settings = RecordFixture.with(true, 1.0, 1000, 10000, 0.25, 1.0);
		fx.record.write(STEVE, "Car_Theft", 2, "Docks");
		fx.record.write(STEVE, "Kill_Cop", 300, "Market");
		fx.record.write(STEVE, "Car_Theft", 60, "Northside");
		fx.record.serve(STEVE);
		fx.record.write(STEVE, "Car_Theft", 60, "Northside");

		assertEquals(List.of("Northside"), fx.record.openDistricts(STEVE));

		fx.clock.addAndGet(20 * DAY);

		assertTrue(fx.record.openDistricts(STEVE).isEmpty(), "everything cooled below 1");
	}

	@Test
	@DisplayName("an in-memory record (no repository) works, and load() keeps what it holds")
	void noRepository() {
		CriminalRecord record = new CriminalRecord(null, RecordFixture::spec, () -> T0);
		record.write(STEVE, "Kill_Cop", 150, "Market");

		record.load();

		assertEquals(1, record.serve(STEVE));
	}
}
