package org.luckyraven.gangland.copsncrooks.record.recognize;

import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.record.CriminalRecord;
import org.luckyraven.gangland.copsncrooks.record.RecordMessages;
import org.luckyraven.gangland.copsncrooks.record.RecordSettings;
import org.luckyraven.gangland.core.user.UserManager;
import org.luckyraven.gangland.data.region.PlaceNames;
import org.luckyraven.keystone.bean.BeanLifecycle;

import java.util.Collection;
import java.util.UUID;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * 0.22.0 lane recognized (P-RECOG-2, D-22-30, D-22-70): while a player is wanted inside a district where his record
 * bounty is at least {@code Record.Dead_Or_Alive}, the cops chasing him are forced into combat once a second through
 * the existing {@code CopNpc.setCombatForced(true)}; no cop-AI file changes.
 *
 * @since 0.22.0
 */
public class DeadOrAlive implements BeanLifecycle {

	private final JavaPlugin                             plugin;
	private final Supplier<Collection<? extends Player>> players;
	private final UserManager<Player>                    users;
	private final CriminalRecord                         record;
	private final RecordSettings.Source                  settings;
	private final RecordMessages                         messages;
	private final PlaceNames                             places;
	private final CopManager                             copManager;
	private final LongSupplier                           radioClock;

	public DeadOrAlive(JavaPlugin plugin, Supplier<Collection<? extends Player>> players, UserManager<Player> users,
	                   CriminalRecord record, RecordSettings.Source settings, RecordMessages messages, PlaceNames places,
	                   CopManager copManager, LongSupplier radioClock) {
		this.plugin     = plugin;
		this.players    = players;
		this.users      = users;
		this.record     = record;
		this.settings   = settings;
		this.messages   = messages;
		this.places     = places;
		this.copManager = copManager;
		this.radioClock = radioClock;
	}

	/** The pure rule: wanted, in a district whose bounty reaches a positive threshold, with the record enabled. */
	public static boolean applies(RecordSettings settings, boolean wanted, long districtBounty) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** One pass over every online player (main thread). */
	public void tick() {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** The chase ended (wanted end, arrest): the next chase gets its message again. */
	public void endChase(UUID playerId) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** A player left: drop his chase state. */
	public void forget(UUID playerId) {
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
