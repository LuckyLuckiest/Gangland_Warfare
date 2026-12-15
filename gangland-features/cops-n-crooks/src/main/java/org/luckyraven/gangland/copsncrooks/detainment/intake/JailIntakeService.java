package org.luckyraven.gangland.copsncrooks.detainment.intake;

import lombok.CustomLog;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.luckyraven.gangland.copsncrooks.detainment.ArrestOrigin;
import org.luckyraven.gangland.copsncrooks.detainment.DetainedPlayer;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentRegistry;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentCostsContract;
import org.luckyraven.gangland.copsncrooks.detainment.inventory.SeizedInventoryService;
import org.luckyraven.gangland.copsncrooks.detainment.paperwork.PaperworkItemFactory;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleasePipeline;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleaseReason;
import org.luckyraven.gangland.copsncrooks.detainment.sound.DetainmentSoundContract;
import org.luckyraven.gangland.copsncrooks.detainment.transit.TransitService;
import org.luckyraven.gangland.copsncrooks.detainment.wanted.WantedClearContract;
import org.luckyraven.gangland.copsncrooks.events.police.ArrestedEvent;
import org.luckyraven.gangland.copsncrooks.jail.Jail;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.jail.JailService;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentEconomyContract;
import org.luckyraven.gangland.copsncrooks.setup.SetupSelections;
import org.luckyraven.gangland.copsncrooks.wanted.WantedMessages;
import org.luckyraven.gangland.copsncrooks.wanted.config.ChargeSheetSettings;
import org.luckyraven.gangland.copsncrooks.wanted.config.ChaseConfigLoader;
import org.luckyraven.gangland.copsncrooks.wanted.heat.CrimeRecord;
import org.luckyraven.gangland.copsncrooks.wanted.heat.HeatLedger;
import org.luckyraven.gangland.core.downed.DownedPlayerRegistry;
import org.luckyraven.gangland.core.wanted.WantedCause;
import org.luckyraven.gangland.file.configuration.Settings;
import org.luckyraven.keystone.util.ChatUtil;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.function.ToDoubleFunction;

/**
 * Orchestrates the transition from HANDCUFFED → JAILED: picks a jail, seizes the inventory, zeros wanted, gives
 * paperwork, teleports the player, and writes the sentence expiry. Called when {@link TransitService} commits (either
 * the timer fired or the player died).
 */
@CustomLog
public class JailIntakeService {

	private final DetainmentService       detainmentService;
	private final DetainmentRegistry      detainmentRegistry;
	private final JailService             jailService;
	private final JailRegistry            jailRegistry;
	private final SeizedInventoryService  seizedInventoryService;
	private final WantedClearContract     wantedClearContract;
	private final PaperworkItemFactory    paperworkItemFactory;
	private final DetainmentCostsContract costs;
	private final DetainmentSoundContract sounds;
	private final DetainmentEconomyContract economy;
	private final ChaseConfigLoader       chase;
	private final HeatLedger              ledger;
	private final WantedMessages          messages;
	private final ReleasePipeline         releasePipeline;
	/** Who is online, asked once per no-cell arrest to warn the staff; injectable for tests. */
	private final Supplier<Collection<? extends Player>> onlinePlayers;

	public JailIntakeService(DetainmentService detainmentService, DetainmentRegistry detainmentRegistry,
	                         JailService jailService, JailRegistry jailRegistry,
	                         SeizedInventoryService seizedInventoryService, WantedClearContract wantedClearContract,
	                         PaperworkItemFactory paperworkItemFactory, DetainmentCostsContract costs,
	                         DetainmentSoundContract sounds, DetainmentEconomyContract economy,
	                         ChaseConfigLoader chase, HeatLedger ledger, WantedMessages messages,
	                         ReleasePipeline releasePipeline) {
		this(detainmentService, detainmentRegistry, jailService, jailRegistry, seizedInventoryService,
		     wantedClearContract, paperworkItemFactory, costs, sounds, economy, chase, ledger, messages,
		     releasePipeline, Bukkit::getOnlinePlayers);
	}

	public JailIntakeService(DetainmentService detainmentService, DetainmentRegistry detainmentRegistry,
	                         JailService jailService, JailRegistry jailRegistry,
	                         SeizedInventoryService seizedInventoryService, WantedClearContract wantedClearContract,
	                         PaperworkItemFactory paperworkItemFactory, DetainmentCostsContract costs,
	                         DetainmentSoundContract sounds, DetainmentEconomyContract economy,
	                         ChaseConfigLoader chase, HeatLedger ledger, WantedMessages messages,
	                         ReleasePipeline releasePipeline,
	                         Supplier<Collection<? extends Player>> onlinePlayers) {
		this.detainmentService      = detainmentService;
		this.detainmentRegistry     = detainmentRegistry;
		this.jailService            = jailService;
		this.jailRegistry           = jailRegistry;
		this.seizedInventoryService = seizedInventoryService;
		this.wantedClearContract    = wantedClearContract;
		this.paperworkItemFactory   = paperworkItemFactory;
		this.costs                  = costs;
		this.sounds                 = sounds;
		this.economy                = economy;
		this.chase                  = chase;
		this.ledger                 = ledger;
		this.messages               = messages;
		this.releasePipeline        = releasePipeline;
		this.onlinePlayers          = onlinePlayers;
	}

	/** 0.20.0: takes the bag at intake (installed by BagModuleConfig); null = no bag. */
	private ToDoubleFunction<Player> bagSeizure;

	/** @since 0.20.0 */
	public void setBagSeizure(ToDoubleFunction<Player> bagSeizure) {
		this.bagSeizure = bagSeizure;
	}

	public boolean admit(Player player) {
		// a downed player (the transit timer fired mid-down) pays the ward bill on undown, so he gets no sheet either
		return admit(player, player != null &&
		                     (player.isDead() || DownedPlayerRegistry.isDowned(player.getUniqueId())));
	}

	/**
	 * @param deathCommit true when the hospital bill already is the one charge (a death, or a handcuffed player downed):
	 *                    the arrest then gets no charge sheet
	 */
	public boolean admit(Player player, boolean deathCommit) {
		if (player == null || !player.isOnline()) return false;

		Jail jail = pickJail(player);
		if (jail == null) {
			return admitWithoutCell(player, deathCommit);
		}

		int               wantedLevel = wantedClearContract.getWantedLevel(player.getUniqueId());
		List<CrimeRecord> crimes      = ledger.chaseCrimes(player.getUniqueId());
		// only a STORED snapshot may clear the inventory: a FAILED or HELD one keeps the player's gear
		if (seizedInventoryService.snapshot(player) == SeizedInventoryService.Result.STORED) {
			clearInventory(player);
		}
		// 0.20.0: the bag is taken before the wanted clear, so the seizure line prints even on a death-commit
		double seized = bagSeizure == null ? 0 : bagSeizure.applyAsDouble(player);
		if (seized > 0) player.sendMessage(messages.format(WantedMessages.Key.BAG_SEIZED, money(seized)));
		wantedClearContract.clearWanted(player.getUniqueId(), WantedCause.ARREST);

		jailService.detainPlayer(jail.getId(), player.getUniqueId());
		detainmentService.jail(player, jail.getId());
		// T-1284: after the jail teleport, so a full inventory drops the Paperwork at the cell, not at the feet
		placeOrDrop(player, paperworkItemFactory.create());

		DetainedPlayer detained = detainmentRegistry.getDetainedPlayers().get(player.getUniqueId());
		if (detained != null) {
			detained.setTransitExpiresAt(null);
			detained.setWantedAtArrest(wantedLevel);
			// 0.21.0: the arrest origin scales the sentence, the fine and the bail
			ArrestOrigin origin = detained.originOrDefault();
			double sentenceMult = costs.getSentenceMultiplier(origin);
			// a death-commit already paid the hospital bill, so it gets no sheet
			int extraSeconds = deathCommit ? 0 : chargeSheet(player, detained, wantedLevel, crimes, origin);
			long sentenceSeconds = Math.round(costs.computeSentenceSeconds(wantedLevel) * sentenceMult) + extraSeconds;
			long sentenceExpiresAt = System.currentTimeMillis() + sentenceSeconds * 1000L;
			detained.setSentenceExpiresAt(sentenceExpiresAt);
			detainmentRegistry.save(detained);
			log.debug("INTAKE {} origin={} wanted={} sentence={}s fine={} bail={}", player.getName(), origin,
			          wantedLevel, sentenceSeconds, detained.getFinePaid(),
			          costs.computeBailCost(wantedLevel) * costs.getBailMultiplier(origin));
		}

		// A searched player is at zero stars, so the clear above fires no wanted end: this event ends the chase (T-187)
		ArrestOrigin eventOrigin = detained == null ? ArrestOrigin.CUFFED : detained.originOrDefault();
		UUID eventCaptor = detained == null ? null : detained.getCaptor();
		double eventFine = detained == null || detained.getFinePaid() == null ? 0 : detained.getFinePaid();
		Bukkit.getPluginManager().callEvent(new ArrestedEvent(player, eventOrigin, eventCaptor, eventFine));
		sounds.playTransitCommit(player);

		return true;
	}

	/**
	 * No jail has a free cell: the fine is charged from the wallet, the stars are cleared (ARREST), the arrest event
	 * fires and the player is released through the pipeline. Nothing is seized and no cell is touched (D-02); the part
	 * of the fine the wallet could not cover is forgiven (D-05).
	 */
	private boolean admitWithoutCell(Player player, boolean deathCommit) {
		UUID              id          = player.getUniqueId();
		int               wantedLevel = wantedClearContract.getWantedLevel(id);
		List<CrimeRecord> crimes      = ledger.chaseCrimes(id);
		DetainedPlayer    row         = detainmentRegistry.getDetainedPlayers().get(id);
		ArrestOrigin      origin      = row == null ? ArrestOrigin.CUFFED : row.originOrDefault();
		UUID              captor      = row == null ? null : row.getCaptor();

		SheetResult result = deathCommit ? SheetResult.NONE : charge(player, wantedLevel, crimes, origin, false);
		if (row != null && result.charged()) row.setFinePaid(result.paid());

		wantedClearContract.clearWanted(id, WantedCause.ARREST);
		// the release first: the arrest listeners (the Paperwork hint) then see a released player, not a booked one
		String exit = releasePipeline.releaseWithExit(player, ReleaseReason.NO_CELL);
		Bukkit.getPluginManager().callEvent(new ArrestedEvent(player, origin, captor, result.paid()));
		// the arrest is already settled: a failing message must not turn a released player into an error
		try {
			ChatUtil.sendTitle(player, messages.format(WantedMessages.Key.NO_CELL_TITLE, Map.of()),
			                   messages.format(WantedMessages.Key.NO_CELL_SUBTITLE, Map.of()));
			player.sendMessage(messages.format(result.paid() > 0 ?
			                                   WantedMessages.Key.NO_CELL_CHAT : WantedMessages.Key.NO_CELL_CHAT_NO_FINE,
			                                   money(result.paid())));

			for (Player online : onlinePlayers.get()) {
				if (online.hasPermission(SetupSelections.PERMISSION)) {
					online.sendMessage(messages.format(WantedMessages.Key.NO_CELL_STAFF, Map.of("player", player.getName())));
				}
			}
		} catch (RuntimeException exception) {
			log.warn("No-cell messages for {} failed: {}", player.getName(), exception.toString());
		}

		log.warn("No jail has a free cell for {}: fined {} and released", player.getName(), result.paid());
		log.debug("NOCELL {} fine={} stars={} origin={} death={} exit={}", player.getName(), result.paid(), wantedLevel,
		          origin, deathCommit, exit);
		return false;
	}

	/**
	 * Charges the fine from the wallet (never the bank), records it on {@code detained} and prints the sheet.
	 *
	 * @return the extra jail seconds for the part the wallet could not cover
	 */
	private int chargeSheet(Player player, DetainedPlayer detained, int wantedLevel, List<CrimeRecord> crimes,
	                        ArrestOrigin origin) {
		SheetResult result = charge(player, wantedLevel, crimes, origin, true);
		if (result.charged()) {
			detained.setFinePaid(result.paid());
			detained.setFineExtraSeconds(result.extraSeconds());
		}
		return result.extraSeconds();
	}

	private record SheetResult(boolean charged, double paid, int extraSeconds) {

		static final SheetResult NONE = new SheetResult(false, 0, 0);
	}

	/**
	 * Charges the wallet and prints the sheet; touches no {@link DetainedPlayer}. The unpaid rest adds jail time only
	 * when {@code cell} is true: with no cell there is no jail time to add (B1).
	 */
	private SheetResult charge(Player player, int wantedLevel, List<CrimeRecord> crimes, ArrestOrigin origin,
	                           boolean cell) {
		ChargeSheetSettings sheet = chase.get().chargeSheet();
		// nothing to charge: an admin throw of a player with no stars and no crimes is not a bust
		if (!sheet.enabled() || (wantedLevel <= 0 && crimes.isEmpty())) return SheetResult.NONE;

		double fine = sheet.fineFor(wantedLevel) * costs.getFineMultiplier(origin);
		if (fine <= 0) return SheetResult.NONE;

		double pay  = Math.floor(Math.min(economy.getBalance(player), fine) * 100) / 100;
		double paid = pay > 0 && economy.tryCharge(player, pay) == DetainmentEconomyContract.ChargeResult.SUCCESS
		              ? pay : 0;
		int extra = cell ? sheet.extraSecondsFor(fine - paid) : 0;

		Map<String, Integer> counts = new LinkedHashMap<>();
		for (CrimeRecord crime : crimes) counts.merge(crime.crimeId(), 1, Integer::sum);

		player.sendMessage(messages.format(WantedMessages.Key.SHEET_HEADER, Map.of()));
		counts.forEach((id, count) -> player.sendMessage(messages.format(WantedMessages.Key.SHEET_CRIME,
		                                                                 Map.of("crime", messages.crimeName(id),
		                                                                        "count", String.valueOf(count)))));
		player.sendMessage(messages.format(WantedMessages.Key.SHEET_TOTAL, money(fine)));
		player.sendMessage(messages.format(WantedMessages.Key.SHEET_PAID, money(paid)));
		if (extra > 0) {
			Map<String, String> values = new LinkedHashMap<>(money(fine - paid));
			values.put("time", WantedMessages.duration(extra));
			player.sendMessage(messages.format(WantedMessages.Key.SHEET_EXTRA, values));
		}

		return new SheetResult(true, paid, extra);
	}

	private static Map<String, String> money(double amount) {
		return Map.of("money_symbol", Settings.getMoneySymbol(), "amount",
		              Settings.formatAmount(BigDecimal.valueOf(amount)));
	}

	private Jail pickJail(Player player) {
		Jail    best         = null;
		double  bestDistance = Double.MAX_VALUE;
		boolean sameWorld    = false;

		for (Jail jail : jailRegistry.getCells()) {
			if (jail.getJailedPlayersId().size() >= jail.getMaxCapacity()) continue;

			boolean isSameWorld = jail.getLocation().getWorld() != null &&
			                      jail.getLocation().getWorld().equals(player.getWorld());

			if (best == null) {
				best         = jail;
				bestDistance = isSameWorld ?
				               player.getLocation().distanceSquared(jail.getLocation()) :
				               Double.MAX_VALUE;
				sameWorld    = isSameWorld;
				continue;
			}

			// Prefer same-world jails; within same-world, pick the closest.
			if (!isSameWorld) continue;

			double distance = player.getLocation().distanceSquared(jail.getLocation());
			if (!sameWorld || distance < bestDistance) {
				best         = jail;
				bestDistance = distance;
				sameWorld    = true;
			}
		}

		return best;
	}

	private void clearInventory(Player player) {
		PlayerInventory inventory = player.getInventory();
		inventory.clear();
		inventory.setHelmet(null);
		inventory.setChestplate(null);
		inventory.setLeggings(null);
		inventory.setBoots(null);
		inventory.setItemInOffHand(null);
	}

	/** The first free storage slot, else the player's feet; a null world (no drop possible) only logs. */
	public static void placeOrDrop(Player player, ItemStack item) {
		if (item == null) return;

		PlayerInventory inventory = player.getInventory();
		int             slot      = inventory.firstEmpty();
		if (slot >= 0) {
			inventory.setItem(slot, item);
			return;
		}

		World world = player.getWorld();
		if (world == null) {
			log.warn("No room and no world to drop the Paperwork of {}", player.getName());
			return;
		}
		world.dropItemNaturally(player.getLocation(), item);
	}
}
