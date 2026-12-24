package org.luckyraven.gangland;

import org.luckyraven.gangland.core.user.UserLookupContract;
import org.luckyraven.gangland.data.economy.BankTiers;
import org.luckyraven.gangland.data.gang.GangMembership;
import org.luckyraven.gangland.data.teleportation.WaypointLookupContract;

/**
 * Constants a runtime module compiles against without reaching into the host plugin class, plus (WS6 G1) the
 * {@code ServicesManager} facade an <b>external plugin</b> (not a runtime module — modules already have constructor
 * injection, see {@code documentation/module-loader.md}) resolves to reach the four always-present pieces of
 * Gangland state: {@code Bukkit.getServicesManager().getRegistration(GanglandApi.class)}. Resolve fresh on every
 * call — never cache the reference — the same rule Bartizan's own facade documents, since Gangland may disable,
 * reload or not be installed at all.
 *
 * <p>Exactly four accessors (final ruling R7, {@code plans/WS6-api.md} §0c): {@link #gangs()} returns the
 * core-owned {@link GangMembership} holder directly, never {@code null} and never an {@code Optional} — it is
 * <em>inert</em> (every query answers its documented absent-default) until the {@code gangland-gang} module's
 * {@code GangMembershipInstaller} calls {@code GangMembership.install(...)}. There is no {@code ranks()} accessor:
 * {@code GangLookupContract}/{@code RankLookupContract} live inside {@code gangland-gang}, not in this api, so the
 * facade can never name them.
 */
public interface GanglandApi {

	/**
	 * The module API line a {@code module.yml} {@code Host_Api} is matched against. Bump the minor when the host adds
	 * API a module may rely on, the major only on a breaking change; it is independent of the plugin version, so a
	 * patch or feature release of Gangland does not invalidate every module jar on the server.
	 * <p>2.1 adds the crime event bus ({@code CrimeService}, {@code CrimeCommittedEvent}) and {@code WantedEvasionStateEvent}.
	 * <p>2.2 adds {@code MovedSetting} (the one-release settings.yml fallback for module-owned settings) and
	 * {@code WantedKillTracker.readsComboSettings()}.
	 * <p>2.3 adds {@code RegionProvider}, {@code PlaceRegion}, {@code RegionShape}, {@code PlaceNames},
	 * {@code Waypoint.WaypointType.HOSPITAL}, {@code WantedCause.CONTACT} and the self-defence, contacts and hospital
	 * settings (the hospital respawn shield included).
	 * <p>2.4 adds {@code Messages.USER_DATA_LOAD_FAILED} (the "your data could not be loaded, please rejoin" kick text). It also adds the offline-cache API: {@code UserManager.loadStored}, {@code setStoredLoader}, {@code pruneIdle} and {@code Settings.getOfflineCacheMinutes}.
	 * <p>2.5 is reserved for another release line and never used on this branch. 2.6 (Gang & Turf II) adds the
	 * members listed in documentation/gangland-api.md, section Api 2.6.
	 * <p>2.7 (0.20.0) adds the five vehicle events ({@code events.vehicle}), six Crimes ids and {@code RadioVoice.overhears};
	 * see documentation/gangland-api.md, section Api 2.7. Its wave-2 additions are {@code data.economy.HotCash},
	 * {@code HotCashRouter}, {@code RadioVoice.relaysTo} and {@code MoneyDepositService.depositPickup}.
	 * <p>3.0 (0.22.0, cnc22) is a <b>major bump</b>: the sign types moved out of {@code gangland-api} into
	 * {@code keystone-sign} (DESIGN-sign D1), a breaking change for any module that compiled against the old sign
	 * types. A {@code Host_Api: 2.x} module is refused by a 3.0 host ({@code module.host.incompatible}); every
	 * official module re-declares {@code Host_Api: 3.0} in the same release.
	 * <p>3.1 (0.23.1) adds vehicle.NpcCars (police cars, documentation/gangland-api.md section Api 3.1).
	 * <p>3.2 (0.24.0) adds the host's {@code ModelService} bean (keystone-model), which the gadget and cops-n-crooks
	 * modules inject, {@code NpcCars.factsOf} with {@code vehicle.CarFacts}, and
	 * {@code npc.GanglandNpcMetadata} (documentation/gangland-api.md section Api 3.2).
	 * <p>3.3 (0.24.1) adds {@code sign.extension.SignSaleCheck}: a module can refuse an item at the core's sell signs
	 * (documentation/gangland-api.md section Api 3.3).
	 * <p>4.0 (0.25.0) is a <b>major bump</b> with no type change: item tags are Keystone 2.0.0's native ones instead of
	 * NBTAPI's, so a module built for 3.x is refused (documentation/gangland-api.md section Api 4.0).
	 * <p>5.0 (0.26.0) is a <b>major bump</b>: the host asks a player for text through Keystone 2.1.0's
	 * {@code TextPrompts} bean, which modules inject, and no longer carries the AnvilGUI classes. A module built for 4.x
	 * would fail at its first prompt, so it is refused. It also adds {@code Settings.getTextPromptMode} and the
	 * {@code Messages.PROMPT_*} constants.
	 */
	String VERSION = "5.0";

	/**
	 * The permission namespace and long command alias ({@code /gangland}).
	 */
	String FULL_PREFIX = "gangland";

	/**
	 * The primary command label ({@code /glw}).
	 */
	String SHORT_PREFIX = "glw";

	/**
	 * @return the identity/online-caching lookup — always core-mandatory, never absent.
	 */
	UserLookupContract users();

	/**
	 * @return the core-owned "is/which gang" fact holder — never {@code null}. Every query is inert (documented
	 * absent-default: {@code gangIdOf} → {@code -1}, {@code gangsAllied}/{@code alliedOrSame} → {@code false},
	 * {@code nameOf} → empty) until the {@code gangland-gang} module installs a live view. Check
	 * {@link GangMembership#isInstalled()} to tell "module absent" apart from "module answered no".
	 */
	GangMembership gangs();

	/**
	 * @return the waypoint lookup — always core-mandatory, never absent.
	 */
	WaypointLookupContract waypoints();

	/**
	 * @return the bank-tier holder — already the "optional module" pattern: {@code tierFor(...)} returns
	 * {@code null} until cops-n-crooks installs a lookup.
	 */
	BankTiers bankTiers();

}
