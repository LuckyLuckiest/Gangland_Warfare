package org.luckyraven.gangland.copsncrooks.npc.police.radio;

import lombok.CustomLog;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.config.BackupSettings;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopConfigProvider;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopLoader;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopNames;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopRole;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopTierConfig;
import org.luckyraven.gangland.copsncrooks.npc.police.config.RegroupSettings;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.data.region.PlaceNames;
import org.luckyraven.gangland.npc.radio.RadioLines;
import org.luckyraven.gangland.npc.radio.RadioSettings;
import org.luckyraven.gangland.npc.radio.RadioSides;
import org.luckyraven.gangland.npc.radio.RadioVoice;
import org.luckyraven.gangland.npc.radio.SquadRadio;
import org.luckyraven.gangland.util.GanglandChatUtil;
import org.luckyraven.keystone.npc.AbstractNpc;
import org.luckyraven.keystone.npc.NpcFanPlacement;
import org.luckyraven.keystone.npc.NpcSquad;
import org.luckyraven.keystone.npc.NpcSquadSignal;
import org.luckyraven.keystone.npc.spi.NpcSquadListener;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The police radio: one {@link SquadRadio} speaking for every {@link CopGroup}. It voices the squads' signals, lets
 * dispatch and group leaders speak lines of their own, and turns the calls other cops would hear (a contact, a man
 * down, a backup request) into {@link RadioCall}s the {@code CopManager} answers with nearby responders. That NPC
 * hearing never depends on a player being in range.
 */
@CustomLog
public class CopRadio {

	/** A call nearby cops answer: {@code squad} of {@code group} needs help at {@code origin}. */
	public record RadioCall(CopGroup group, NpcSquad squad, Location origin) { }

	/** How long a squad falls back to cover after its Commander goes down ({@link CopGroup#isFallingBack}). */
	// ponytail: code constant, a Commander role key when owners want to tune it
	public static final long COMMANDER_FALL_BACK_MS = 5_000;

	private final Supplier<CopConfigProvider> provider;
	private final SquadRadio                  radio;
	private final LongSupplier                clock;
	private final RadioLines                  lines;
	/** Inert until the module config hands over the core's holder bean ({@link #setPlaceNames}). */
	private       PlaceNames                  places = new PlaceNames();
	private       java.util.function.BiPredicate<Player, NpcSquad>          overhearing       = (p, s) -> false;
	private       java.util.function.Function<UUID, Map<String, String>> extraPlaceholders = id -> null;
	private       java.util.function.BiPredicate<Player, Player>              lookout           = (h, t) -> false;

	public CopRadio(JavaPlugin plugin, CopLoader copLoader, CopRadioMessages messages) {
		this(copLoader::getLoadedProvider, messages, System::currentTimeMillis,
		     (task, ticks) -> Bukkit.getScheduler().runTaskLater(plugin, task, ticks));
	}

	CopRadio(Supplier<CopConfigProvider> provider, RadioLines lines, LongSupplier clock,
	         BiConsumer<Runnable, Long> later) {
		this.provider = provider;
		this.clock    = clock;
		this.lines    = lines;
		this.radio    = new SquadRadio(this::settings, lines, clock, () -> ThreadLocalRandom.current().nextDouble(),
		                               later);
	}

	/** Where {@code %place%} gets its district, hideout, turf or waypoint name from. */
	public void setPlaceNames(PlaceNames places) {
		this.places = places;
	}

	/** The name of the place at {@code at} (smallest region wins), or the radio file's {@code Unknown_Place} word. */
	public String placeOf(@Nullable Location at) {
		return places.locate(at).orElseGet(this::unknownPlace);
	}

	/** The radio's clock, in milliseconds; backup timing runs on it too. */
	public long now() {
		return clock.getAsLong();
	}

	/**
	 * The listener for {@code group}'s squads: speaks their signals, queues a {@link RadioCall} on a contact or a
	 * casualty, and on a casualty requests backup, announcing it when granted. A Commander going down (leading or not)
	 * is {@code Commander_Down} rather than {@code Leader_Down} / {@code Man_Down}, and the group falls back to cover
	 * for {@link #COMMANDER_FALL_BACK_MS}.
	 */
	public NpcSquadListener listenerFor(CopGroup group, Consumer<RadioCall> onCall) {
		RadioVoice       voice = voice(group);
		NpcSquadListener speak = radio.listener(voice);
		return (squad, signal, member, where) -> {
			// T-433: a squad that stood down ("Suspect cleared") hunts nobody: no more orders, calls or role lines
			if (stoodDown(group, squad)) return;
			boolean down = signal == NpcSquadSignal.MAN_DOWN || signal == NpcSquadSignal.LEADER_DOWN;
			if (down && member instanceof CopNpc cop && cop.getRole() != null && cop.getRole().commander())
				commanderDown(group, squad, voice, member, where);
			else if (!searchRoute(squad, voice, signal, member, where) && !roleLine(group, squad, voice, signal, member, where) &&
			         !order(group, squad, voice, signal, member, where)) speak.onSignal(squad, signal, member, where);
			followUps(group, squad, voice, signal, member, where);
			if (down) regroupCheck(group);
			switch (signal) {
				case CONTACT, MAN_DOWN, LEADER_DOWN -> {
					Location origin = where != null ? where : locationOf(member);
					if (origin != null) onCall.accept(new RadioCall(group, squad, origin));
					if (signal != NpcSquadSignal.CONTACT) requestBackup(group, squad, voice, member, origin);
				}
				default -> { }
			}
		};
	}

	/** Dispatch speaking about {@code target}, heard around the target: wanted starts and escalations. */
	public boolean dispatch(CopGroup group, Player target, String key, int level, String tier) {
		return dispatch(group, target, key, level, tier, Map.of());
	}

	/** {@link #dispatch(CopGroup, Player, String, int, String)} with {@code extra} placeholders (%station%, %eta%, %count%, %place%). */
	public boolean dispatch(CopGroup group, Player target, String key, int level, String tier,
	                        Map<String, String> extra) {
		Map<String, String> merged = new HashMap<>(extra);
		merged.putIfAbsent("place", placeOf(target.getLocation()));
		merged.put("level", String.valueOf(level));
		merged.put("tier", tier);
		return radio.say(group.getSquad(), voice(group), null, "Dispatch", key, "Dispatch_Format", target.getLocation(),
		                 null, merged);
	}

	/**
	 * {@link #dispatch(CopGroup, Player, String, int, String, Map)} about a spot, not the addressee (0.21.2, T-543):
	 * {@code %place%} names {@code place} (a crime spot, a last report), never his live position (R4). The line is still
	 * heard around {@code addressee}: he must hear it, and hearing is no tip.
	 */
	public boolean dispatchAt(CopGroup group, Location place, Player addressee, String key, int level, String tier,
	                          Map<String, String> extra) {
		Map<String, String> merged = new HashMap<>(extra);
		merged.put("place", placeOf(place));
		return dispatch(group, addressee, key, level, tier, merged);
	}

	/**
	 * {@link #dispatch} {@code steps} ack delays later, past the squad and player gaps (key cooldowns still apply): for a
	 * line whose moment is also another line's, which would swallow it (0.24.0). {@code %place%} names {@code spot}, or
	 * with none where {@code addressee} is when it is said. Silent once he is offline, the group stood down or
	 * {@code stillRelevant} is {@code false}.
	 */
	public void dispatchLater(CopGroup group, @Nullable Location spot, Player addressee, String key,
	                          Map<String, String> extra, int steps, BooleanSupplier stillRelevant) {
		radio.sayLater(group.getSquad(), voice(group), "Dispatch", key, "Dispatch_Format", addressee::getLocation, () -> {
			Map<String, String> merged = new HashMap<>(extra);
			merged.put("place", placeOf(spot != null ? spot : addressee.getLocation()));
			return merged;
		}, steps, () -> addressee.isOnline() && !group.isStoodDown() && stillRelevant.getAsBoolean());
	}

	/** The group's leader (or, with the squad empty, any live cop of the group) speaks {@code key}. */
	public boolean sayFromLeader(CopGroup group, String key) {
		return sayFromLeader(group, key, Map.of());
	}

	/** {@link #sayFromLeader(CopGroup, String)} with {@code extra} placeholders (%direction%, %place%). */
	public boolean sayFromLeader(CopGroup group, String key, Map<String, String> extra) {
		return sayFromLeader(group, key, extra, null);
	}

	/**
	 * {@link #sayFromLeader(CopGroup, String, Map)}, also heard within {@code Radio.Range} of {@code addressee}: a
	 * line about a suspect the speaker is far from (the hand-off, said by a cop walking home) still reaches him.
	 */
	public boolean sayFromLeader(CopGroup group, String key, Map<String, String> extra,
	                             @Nullable LivingEntity addressee) {
		AbstractNpc speaker = leaderSpeaker(group);
		if (speaker == null) return false;
		return radio.say(group.getSquad(), voice(group), speaker.getEntity(), speakerName(speaker), key, "Format", null,
		                 addressee, extra);
	}

	private @Nullable AbstractNpc leaderSpeaker(CopGroup group) {
		AbstractNpc speaker = group.getSquad().leader();
		if (speaker == null) {
			synchronized (group.getCops()) {
				for (CopNpc cop : group.getCops())
					if (cop.getEntity() != null) {
						speaker = cop;
						break;
					}
			}
		}
		return speaker;
	}

	/**
	 * {@link #sayFromLeader}'s speaker, {@code steps} ack delays later, past the squad and player gaps
	 * ({@link SquadRadio#sayLater}; key cooldowns still apply); silent with no speaker or once {@code stillRelevant}
	 * is {@code false}.
	 */
	public void sayFromLeaderLater(CopGroup group, String key, int steps, BooleanSupplier stillRelevant) {
		AbstractNpc speaker = leaderSpeaker(group);
		if (speaker == null) return;
		later(group, group.getSquad(), voice(group), speaker, key, Map.of(), steps, stillRelevant);
	}

	/**
	 * {@link SquadRadio#sayLater} for {@code group}: a line queued before its squad stood down is dropped when due
	 * (T-433: a Flanking order heard 12 ms after "Suspect cleared").
	 */
	private void later(CopGroup group, NpcSquad squad, RadioVoice voice, AbstractNpc speaker, String key,
	                   Map<String, String> extra, int steps, BooleanSupplier stillRelevant) {
		radio.sayLater(squad, voice, speaker, key, extra, steps,
		               () -> !stoodDown(group, squad) && stillRelevant.getAsBoolean());
	}

	/** {@code squad} is {@code group}'s own and the group stood down (an attacker's squad answers for itself). */
	private static boolean stoodDown(CopGroup group, NpcSquad squad) {
		return squad == group.getSquad() && group.isStoodDown();
	}

	/** A casualty counts toward a regroup; the second one inside the window sends the squad to cover. */
	private void regroupCheck(CopGroup group) {
		CopConfigProvider cfg = provider.get();
		RegroupSettings   r   = cfg != null && cfg.getRegroupSettings() != null ? cfg.getRegroupSettings()
		                                                                       : RegroupSettings.DEFAULT;
		group.recordCasualty(now());
		if (!group.shouldRegroup(now(), r)) return;
		group.startRegroup(now(), r);
		BackupSettings backup = cfg != null && cfg.getBackupSettings() != null ? cfg.getBackupSettings()
		                                                                       : BackupSettings.DEFAULT;
		boolean        coming = group.grantRegroupBackup(now(), backup);
		if (!coming) return; // backup off: no radio line promising it
		sayFromLeaderLater(group, "Regroup", 2, group::isRegrouping);
	}

	/** {@code cop} answers a call from {@code squad}. */
	public boolean respond(CopGroup group, NpcSquad squad, CopNpc cop) {
		return radio.say(squad, voice(group), cop.getEntity(), speakerName(cop), "Responding", "Format", null, null,
		                 Map.of());
	}

	/**
	 * {@code cop} speaks {@code key} itself on its group's radio, {@code extra} filling the line (field care's
	 * {@code %member%}). Silent for a cop with no entity.
	 */
	public boolean sayAs(CopGroup group, CopNpc cop, String key, Map<String, String> extra) {
		LivingEntity self = cop.getEntity();
		if (self == null) return false;
		return radio.say(group.getSquad(), voice(group), self, speakerName(cop), key, "Format", null, null,
		                 withRole(cop, extra));
	}

	/** The group whose radio {@code cop} speaks on about {@code target}: his own, or one just for the line (a beat cop). */
	public static CopGroup groupFor(CopNpc cop, Player target) {
		CopGroup group = cop.getGroup();
		return group != null ? group : new CopGroup(target.getUniqueId());
	}

	/**
	 * {@link #sayAs}, {@code steps} ack delays later and past the squad gap ({@link SquadRadio#sayLater}); silent if
	 * {@code stillRelevant} is {@code false} by then.
	 */
	public void sayAsLater(CopGroup group, CopNpc cop, String key, Map<String, String> extra, int steps,
	                       BooleanSupplier stillRelevant) {
		later(group, group.getSquad(), voice(group), cop, key, withRole(cop, extra), steps, stillRelevant);
	}

	/** Who {@code squad} of {@code group} hunts: the wanted player, or the attacker the squad was opened for. */
	public @Nullable LivingEntity huntedOf(CopGroup group, NpcSquad squad) {
		return voice(group).hunted(squad);
	}

	/** The radio's default speaker name ({@code Speaker_Name} in {@code copsncrooks/cop_radio_messages.yml}). */
	static final String DEFAULT_SPEAKER_NAME = "{rank} {role} &f{name} &7#{number}";

	/** The colour codes at the end of a Format's text before its {@code %line%}. */
	private static final Pattern LINE_COLOUR = Pattern.compile("((?:&[0-9a-fk-orA-FK-OR])+)$");

	/**
	 * A {@code {name}} with no colour code right before it: it gets an {@code &r} plus the colour it should resume, so a
	 * bold or coloured rank cannot bleed into it and the name keeps the line's colour.
	 */
	private static final Pattern UNCOLOURED_NAME = Pattern.compile("(?<!&[0-9a-fk-orA-FK-OR])\\{name\\}");

	/** A {@code {rank}} with literal text right after it: a bold rank would run into that text, so it gets an {@code &r}. */
	private static final Pattern BLEEDING_RANK = Pattern.compile("\\{rank\\}(?=[^\\s&])");

	/**
	 * The cop's plain radio callsign: the default speaker name with its colours stripped ({@code "Officer Medic Bob
	 * #1592"}), or {@code "SWAT-17"} for a cop without one: the tier's display name without colours, then the Citizens
	 * id.
	 */
	public static String callsign(AbstractNpc npc) {
		return ChatColor.stripColor(ChatColor.translateAlternateColorCodes('&', render(npc, DEFAULT_SPEAKER_NAME, "", "")));
	}

	/**
	 * How {@code npc} is named in {@code %unit%}: the {@code Speaker_Name} template with its colours kept, the unit
	 * colour before the name, then the line's own colour ({@link #lineColour}) so the line resumes its colour after the
	 * name. A cop with no callsign is named as {@link #callsign} names it.
	 */
	public String speakerName(AbstractNpc npc) {
		return name(npc, unitColour());
	}

	/** How {@code npc} is named inside a line's text ({@code %member%}): the name resumes the line colour. */
	public String memberName(AbstractNpc npc) {
		return name(npc, lineColour());
	}

	private String name(AbstractNpc npc, String resume) {
		List<String> templates = lines.lines("Speaker_Name");
		return render(npc, templates.isEmpty() ? DEFAULT_SPEAKER_NAME : templates.get(0), resume, lineColour());
	}

	/**
	 * {@code template} filled with the cop's rank, role word, first name and badge, then {@code lineColour}. A cop with
	 * no callsign ({@code getCallsign()} null: tests, stray spawns) keeps the tier-and-id name, with no colour suffix.
	 */
	static String render(AbstractNpc npc, String template, String resume, String lineColour) {
		if (!(npc instanceof CopNpc cop) || cop.getCallsign() == null) return fallbackName(npc);

		CopTierConfig tier     = cop.getTierConfig();
		String        rank     = tier != null ? nullToEmpty(tier.displayName()) : "";
		CopRole       role     = cop.getRole();
		String        word     = role != null ? nullToEmpty(role.displayName()) : "";
		String        roleWord = word.isEmpty() ? "" : nullToEmpty(role.color()) + word;
		String        name     = nullToEmpty(cop.getFirstName());
		String        number   = cop.getNpc() != null ? String.valueOf(CopNames.badge(cop.getNpc().getId())) : "";

		String guarded   = UNCOLOURED_NAME.matcher(template).replaceAll("&r" + resume + "{name}");
		String rankValue = !rank.isEmpty() && BLEEDING_RANK.matcher(guarded).find() ? rank + "&r" : rank;
		String filled    = fill(fill(fill(fill(guarded, "rank", rankValue), "role", roleWord), "name", name), "number", number);
		return filled.replaceAll(" {2,}", " ").trim() + lineColour;
	}

	/** {@code {key}} replaced by {@code value}; an empty value takes the colour code before it and the doubled space goes. */
	private static String fill(String text, String key, String value) {
		if (!value.isEmpty()) return text.replace("{" + key + "}", value);
		return text.replaceAll("(&[0-9a-fk-orA-FK-OR])*\\{" + key + "\\}", "");
	}

	/** The tier-and-id name of a cop with no callsign: {@code "SWAT-17"}; {@code "Unit-17"} for a non-cop. */
	private static String fallbackName(AbstractNpc npc) {
		String tier = npc instanceof CopNpc cop && cop.getTierConfig() != null ? tierName(cop.getTierConfig()) : "Unit";
		return tier + "-" + npc.getNpc().getId();
	}

	/** The colour codes just before {@code %line%} in the Format, the colour a line resumes in; empty for none. */
	private String lineColour() {
		return colourBefore("%line%");
	}

	/** The colour codes just before {@code %unit%} in the Format, the colour the speaker's name is written in. */
	private String unitColour() {
		return colourBefore("%unit%");
	}

	private String colourBefore(String token) {
		List<String> formats = lines.lines("Format");
		String       format  = formats.isEmpty() ? "" : formats.get(0);
		int          at      = format.indexOf(token);
		if (at < 0) return "";
		Matcher trailing = LINE_COLOUR.matcher(format.substring(0, at));
		return trailing.find() ? trailing.group(1) : "";
	}

	private static String nullToEmpty(@Nullable String text) {
		return text != null ? text : "";
	}

	/** The tier's display name without colours; empty for no tier. */
	public static String tierName(@Nullable CopTierConfig tier) {
		if (tier == null || tier.displayName() == null) return "";
		String plain = ChatColor.stripColor(GanglandChatUtil.color(tier.displayName()));
		return plain != null ? plain : "";
	}

	/** A firing band starting this far out is a Marksman's: the shipped Marksman's is 14 to 22, an Assault's 5 to 9. */
	private static final double MARKSMAN_MIN_BAND = 12.0;

	/** The squad flavours a role's radio lines by: its own words for a few signals (see {@link #roleKey}). */
	enum RoleKind { COMMANDER, MEDIC, DEFENDER, MARKSMAN, ASSAULT }

	/** {@code extra} over the speaker's {@code %role%}, so any line a cop says itself may name its role. */
	private Map<String, String> withRole(AbstractNpc cop, Map<String, String> extra) {
		Map<String, String> merged = new HashMap<>(roleExtras(cop));
		merged.putAll(extra);
		return merged;
	}

	/**
	 * What a role does in the squad, for its radio lines: the {@code Medic}/{@code Commander} flags, a block cone
	 * (a Defender), a flank placement (an Assault) and a long firing band (a Marksman) read from the role itself, the
	 * role's name only as a last resort; {@code null} (generic lines)
	 * for any other role, so an owner's custom role still speaks the ordinary lines.
	 */
	static @Nullable RoleKind kindOf(@Nullable CopRole role) {
		if (role == null) return null;
		if (role.commander()) return RoleKind.COMMANDER;
		if (role.medic()) return RoleKind.MEDIC;
		if (role.blockFraction() > 0) return RoleKind.DEFENDER;
		// a renamed or custom role is read by what it does: the fan's ends flank, a long firing band overwatches
		if (role.placement() == NpcFanPlacement.FLANK) return RoleKind.ASSAULT;
		if (role.rangedMin() != null && role.rangedMin() >= MARKSMAN_MIN_BAND) return RoleKind.MARKSMAN;
		return switch (role.name().toLowerCase(Locale.ROOT)) {
			case "marksman" -> RoleKind.MARKSMAN;
			case "assault" -> RoleKind.ASSAULT;
			default -> null;
		};
	}

	/** The line kind a role says instead of the generic one for {@code signal}, or {@code null} for the generic. */
	static @Nullable String roleKey(@Nullable RoleKind kind, NpcSquadSignal signal) {
		if (kind == null) return null;
		return switch (kind) {
			case MARKSMAN -> switch (signal) {
				case ENGAGE -> "Overwatch_Set";
				case CONTACT -> "Marksman_Spotted";
				case CONTACT_LOST -> "Marksman_Lost";
				case RELOADING -> "Marksman_Reloading";
				default -> null;
			};
			case DEFENDER -> signal == NpcSquadSignal.ENGAGE ? "Shield_Up" : null;
			default -> null;
		};
	}

	/**
	 * A route started while no member sees him (no contact, no fresh sighting) is a search route: the member says
	 * {@code Route_Search}, never {@code Route}/{@code Route_High}, which speak of a way "to him"; silent with that pool
	 * muted. {@code true} when the signal was handled here.
	 */
	private boolean searchRoute(NpcSquad squad, RadioVoice voice, NpcSquadSignal signal, AbstractNpc member,
	                            @Nullable Location where) {
		if (signal != NpcSquadSignal.ROUTE || squad.isInContact() || squad.hasFreshSighting()) return false;
		if (!lines.lines("Route_Search").isEmpty())
			radio.say(squad, voice, member.getEntity(), speakerName(member), "Route_Search", "Format", where, null,
			          Map.of());
		return true;
	}

	/** The leader's orders to one member: SquadRadio's {@code orderFrom} signals. */
	private static final Set<NpcSquadSignal> ORDERS = EnumSet.of(NpcSquadSignal.FLANK_LEFT, NpcSquadSignal.FLANK_RIGHT,
	                                                             NpcSquadSignal.PUSH, NpcSquadSignal.SEARCH,
	                                                             NpcSquadSignal.NO_ROUTE);

	/**
	 * The leader's order to {@code member}, said here and not by SquadRadio so its {@code %side%} comes from the squad's
	 * last-known spot and facing ({@link #sideOf}), never the suspect's live facing; the member acks one ack delay
	 * later once the order was heard, as SquadRadio's own order does. {@code true} for an order signal.
	 */
	private boolean order(CopGroup group, NpcSquad squad, RadioVoice voice, NpcSquadSignal signal, AbstractNpc member,
	                      @Nullable Location where) {
		if (!ORDERS.contains(signal)) return false;
		AbstractNpc leader = squad.leader();
		if (leader == null || leader == member) return true; // a leader never orders itself; no bare "Ack" either
		boolean heard = radio.say(squad, voice, leader.getEntity(), speakerName(leader), SquadRadio.keyOf(signal),
		                          "Format", where, member.getEntity(),
		                          Map.of("member", speakerName(member), "side", sideOf(squad, where)));
		if (heard && !lines.lines("Ack").isEmpty()) later(group, squad, voice, member, "Ack", Map.of(), 1, () -> true);
		return true;
	}

	/**
	 * A Marksman or Defender speaks its own line for the signal. {@code true} when the role has a line pool for it
	 * (spoken or throttled), {@code false} to fall back to the generic line.
	 */
	private boolean roleLine(CopGroup group, NpcSquad squad, RadioVoice voice, NpcSquadSignal signal, AbstractNpc member,
	                         @Nullable Location where) {
		String key = member instanceof CopNpc cop ? roleKey(kindOf(cop.getRole()), signal) : null;
		// a role line names a spot (direction, distance): with none the generic line is said instead
		if (key == null || lines.lines(key).isEmpty() || directionTo(member, where).isEmpty()) return false;
		// Overwatch_Set claims eyes on the suspect: without line of sight neither it nor the generic Engage is said
		if ("Overwatch_Set".equals(key) && !hasSight(member, voice.hunted(squad))) return true;

		// the spot's distance and direction are said only when there is a spot: with none, SquadRadio would measure to
		// the speaker's own position ("0 blocks north")
		Map<String, String> extra = new HashMap<>(roleExtras(member));
		extra.put("direction", directionTo(member, where));
		extra.put("distance", distanceTo(member, where));
		extra.put("side", sideOf(squad, where));
		// a Defender's Shield_Up is a follow-up, three ack delays out: said at once it lands behind the Commander's
		// order and the Marksman's Overwatch_Set in the squad gap and is dropped (order: 1 Commander, 2 Flanking, 3 this)
		if (kindOf(((CopNpc) member).getRole()) == RoleKind.DEFENDER)
			later(group, squad, voice, member, key, extra, 3, () -> shieldRelevant(member, squad, voice));
		else radio.say(squad, voice, member.getEntity(), speakerName(member), key, "Format", where, null, extra);
		return true;
	}

	/**
	 * What the rest of the squad says in answer to a signal, one ack delay later and past the gaps: the Commander
	 * orders the squad on an engage, checks status when contact is lost and pulls the squad back on a man down; an
	 * Assault cop ordered to a flank calls its move. Each fires on the signal's edge once, and every kind has its own
	 * cooldown.
	 */
	private void followUps(CopGroup group, NpcSquad squad, RadioVoice voice, NpcSquadSignal signal,
	                       AbstractNpc member, @Nullable Location where) {
		switch (signal) {
			// orders addressed to roles go out only when the squad has them all; else the neutral variant
			// the first contact orders too: on open ground the squad's first orders are flanks, no member ever gets the
			// ENGAGE centre order, and a leader order or the Contact line takes the squad gap first
			case CONTACT, ENGAGE -> {
				if (signal == NpcSquadSignal.CONTACT) shieldUp(group, squad, voice, where);
				commanderSays(group, squad, voice,
			                             hasRoles(group, RoleKind.DEFENDER, RoleKind.ASSAULT, RoleKind.MARKSMAN)
			                             ? "Commander_Orders" : "Commander_Orders_Basic", where, Map.of());
			}
			case CONTACT_LOST -> commanderSays(group, squad, voice, "Status_Check", where, Map.of());
			case MAN_DOWN, LEADER_DOWN -> commanderSays(group, squad, voice, "Pull_Back", where,
			                                            Map.of("member", memberName(member)), member);
			case FLANK_LEFT, FLANK_RIGHT, PUSH -> {
				postLine(group, squad, voice, member);
				AbstractNpc leader = squad.leader();
				if (signal == NpcSquadSignal.PUSH || leader == null || leader == member ||
				    !(member instanceof CopNpc cop) || kindOf(cop.getRole()) != RoleKind.ASSAULT) return;
				// step 2: past the leader's order (step 0) and the member's own ack (step 1)
				Map<String, String> extra = new HashMap<>(roleExtras(member));
				extra.put("direction", directionTo(member, where));
				later(group, squad, voice, member, undirected("Flanking", extra.get("direction")), extra, 2,
				               member::isValid);
			}
			default -> { }
		}
	}

	/**
	 * A Marksman or Defender whose order puts it on a post other than the fan's centre ({@code ENGAGE} is
	 * {@link #roleLine}'s) calls it: {@code Overwatch_Set} / {@code Shield_Up}, measured to the hunted target when said
	 * (0.21.1), three ack delays out (past the leader's order, the member's ack and an Assault's {@code Flanking}). There is no
	 * arrival signal from the squad, so "reached its post" is approximated: the line goes out only if the cop is then
	 * within its band of the target ({@link #atPost}). Cooldowns keep it to once per engagement.
	 */
	private void postLine(CopGroup group, NpcSquad squad, RadioVoice voice, AbstractNpc member) {
		RoleKind kind = member instanceof CopNpc cop ? kindOf(cop.getRole()) : null;
		String   key  = kind == RoleKind.MARKSMAN ? "Overwatch_Set" : kind == RoleKind.DEFENDER ? "Shield_Up" : null;
		LivingEntity hunted = voice.hunted(squad);
		if (key == null || lines.lines(key).isEmpty() || hunted == null) return;

		if (directionTo(member, hunted.getLocation()).isEmpty()) return;
		Map<String, String> extra = new HashMap<>(roleExtras(member));
		// measured when said, three ack delays out, not at the order: the cop walked to its post meanwhile
		// ponytail: SquadRadio.sayLater (gangland-api) takes a fixed map and reads it after the relevance check, so the
		// check fills it; a Supplier<Map> overload there would be the clean seam (an api minor)
		later(group, squad, voice, member, key, extra, 3, () -> {
			LivingEntity now = voice.hunted(squad);
			if (!atPost((CopNpc) member, now)) return false;
			Location spot = now.getLocation();
			extra.put("direction", directionTo(member, spot));
			extra.put("distance", distanceTo(member, spot));
			extra.put("side", sideOf(squad, spot));
			return true;
		});
	}

	/** The Defender's front post is up close; a Marksman's is inside its own band (a little slack past the max). */
	private static final double DEFENDER_POST_BLOCKS = 12.0;
	private static final double MARKSMAN_POST_BLOCKS = 40.0;
	private static final double POST_SLACK_BLOCKS    = 2.0;

	/** At its post and, for a Marksman (whose line claims eyes on him), in line of sight of the suspect. */
	private static boolean atPost(CopNpc cop, @Nullable LivingEntity hunted) {
		LivingEntity self = cop.getEntity();
		if (self == null || hunted == null || !self.getWorld().equals(hunted.getWorld())) return false;
		if (kindOf(cop.getRole()) == RoleKind.MARKSMAN && !hasSight(cop, hunted)) return false;

		CopRole role = cop.getRole();
		double  max  = kindOf(role) == RoleKind.DEFENDER ? DEFENDER_POST_BLOCKS
		                                                 : role != null && role.rangedMax() != null
		                                                   ? role.rangedMax() + POST_SLACK_BLOCKS : MARKSMAN_POST_BLOCKS;
		return self.getLocation().distance(hunted.getLocation()) <= max;
	}

	/**
	 * The squad's first contact makes a living Defender call {@code Shield_Up}: a Defender holding the fan's centre
	 * post almost never gets {@code ENGAGE}, so the contact is the edge it can rely on. Same step as the post line,
	 * past the Commander's order and the Marksman's overwatch; the per-key cooldown keeps it to once per engagement.
	 */
	private void shieldUp(CopGroup group, NpcSquad squad, RadioVoice voice, @Nullable Location where) {
		CopNpc defender = null;
		synchronized (group.getCops()) {
			for (CopNpc cop : group.getCops())
				if (cop.isValid() && cop.getEntity() != null && kindOf(cop.getRole()) == RoleKind.DEFENDER) {
					defender = cop;
					break;
				}
		}
		LivingEntity hunted = voice.hunted(squad);
		Location     spot   = hunted != null ? hunted.getLocation() : where;
		if (defender == null || lines.lines("Shield_Up").isEmpty() || directionTo(defender, spot).isEmpty()) return;

		Map<String, String> extra = new HashMap<>(roleExtras(defender));
		extra.put("direction", directionTo(defender, spot));
		extra.put("distance", distanceTo(defender, spot));
		CopNpc speaker = defender;
		later(group, squad, voice, speaker, "Shield_Up", extra, 3, () -> shieldRelevant(speaker, squad, voice));
	}

	/** A Shield_Up is still worth saying while its Defender lives and the squad still hunts. */
	private static boolean shieldRelevant(AbstractNpc defender, NpcSquad squad, RadioVoice voice) {
		return defender.isValid() && voice.hunted(squad) != null;
	}

	private void commanderSays(CopGroup group, NpcSquad squad, RadioVoice voice, String key, @Nullable Location where,
	                           Map<String, String> extra, AbstractNpc... except) {
		CopNpc commander = liveCommander(group);
		if (commander == null || Arrays.asList(except).contains(commander)) return;

		Map<String, String> merged = new HashMap<>(roleExtras(commander));
		merged.putAll(extra);
		merged.put("direction", directionTo(commander, where));
		if (key.startsWith("Commander_Orders")) key = undirected("Commander_Orders", merged.get("direction"), key);
		later(group, squad, voice, commander, key, merged, 1, commander::isValid);
	}

	/** {@code key}, or its {@code _Undirected} pool when there is no direction to name (a signal without a spot). */
	private String undirected(String key, String direction) {
		return undirected(key, direction, key);
	}

	private String undirected(String pool, String direction, String otherwise) {
		return direction.isEmpty() && !lines.lines(pool + "_Undirected").isEmpty() ? pool + "_Undirected" : otherwise;
	}

	private static boolean hasRoles(CopGroup group, RoleKind... wanted) {
		Set<RoleKind> present = EnumSet.noneOf(RoleKind.class);
		synchronized (group.getCops()) {
			for (CopNpc cop : group.getCops())
				if (cop.isValid() && kindOf(cop.getRole()) != null) present.add(kindOf(cop.getRole()));
		}
		return present.containsAll(Arrays.asList(wanted));
	}

	private static @Nullable CopNpc liveCommander(CopGroup group) {
		synchronized (group.getCops()) {
			for (CopNpc cop : group.getCops())
				if (cop.isValid() && cop.getEntity() != null && kindOf(cop.getRole()) == RoleKind.COMMANDER) return cop;
		}
		return null;
	}

	/** {@code %role%}: the speaker's role key ({@code Medic}, {@code Marksman}), empty for a role-less cop. */
	private Map<String, String> roleExtras(AbstractNpc npc) {
		CopRole role = npc instanceof CopNpc cop ? cop.getRole() : null;
		if (role == null) return Map.of("role", "");
		// the language file may name the role (Lines.Role_<key>); the key itself otherwise
		List<String> named = lines.lines("Role_" + role.name());
		return Map.of("role", named.isEmpty() ? role.name() : named.get(0));
	}

	private static boolean hasSight(AbstractNpc cop, @Nullable LivingEntity hunted) {
		return hunted != null && cop.hasLineOfSight(hunted);
	}

	/**
	 * {@code %side%}: the {@code Sides} word for where {@code spot} lies from the suspect as the squad last knew him (his
	 * spot and facing then), never his live facing; empty with no last-known spot.
	 */
	private String sideOf(NpcSquad squad, @Nullable Location spot) {
		Location     seen  = squad.lastKnownLocation();
		List<String> sides = lines.lines("Sides");
		if (seen == null || spot == null || sides.isEmpty() || seen.getWorld() == null ||
		    !seen.getWorld().equals(spot.getWorld())) return "";
		return sides.get(RadioSides.sideOf(seen, spot).ordinal() % sides.size());
	}

	/** The compass word ({@code Compass} lines) from {@code from} to {@code where}; empty with either missing. */
	private String directionTo(AbstractNpc from, @Nullable Location where) {
		LivingEntity self = from.getEntity();
		if (self == null) return "";
		return compassWord(self.getLocation(), where);
	}

	/**
	 * The radio file's {@code Compass} word for the side of {@code from} that {@code to} lies on; empty with either
	 * missing, in another world, or no compass lines.
	 */
	public String compassWord(@Nullable Location from, @Nullable Location to) {
		List<String> compass = lines.lines("Compass");
		if (from == null || to == null || compass.isEmpty() || from.getWorld() == null ||
		    !from.getWorld().equals(to.getWorld())) return "";
		return compass.get(RadioSides.compass8(from, to) % compass.size());
	}

	/** The whole blocks from {@code from} to {@code where}; empty with either missing or in another world. */
	private static String distanceTo(AbstractNpc from, @Nullable Location where) {
		LivingEntity self = from.getEntity();
		if (self == null || where == null || where.getWorld() == null || !where.getWorld().equals(self.getWorld()))
			return "";
		return String.valueOf(Math.round(self.getLocation().distance(where)));
	}

	/** {@code body}'s health as a whole percent of its max, for {@code %health%}. */
	public static String percent(LivingEntity body) {
		double max = body.getMaxHealth();
		return String.valueOf(max <= 0 ? 0 : Math.round(body.getHealth() / max * 100));
	}

	/** The squad's new leader radios the Commander's fall; everyone falls back briefly ({@code CopRetreat}). */
	private void commanderDown(CopGroup group, NpcSquad squad, RadioVoice voice, AbstractNpc commander,
	                           @Nullable Location where) {
		group.setFallBackUntil(Math.max(group.getFallBackUntil(), now() + COMMANDER_FALL_BACK_MS));
		AbstractNpc speaker = squad.leader();
		if (speaker == null) return;
		radio.say(squad, voice, speaker.getEntity(), speakerName(speaker), "Commander_Down", "Format", where, null,
		          Map.of("member", memberName(commander)));
	}

	private void requestBackup(CopGroup group, NpcSquad squad, RadioVoice voice, AbstractNpc downed,
	                           @Nullable Location where) {
		CopConfigProvider cfg    = provider.get();
		BackupSettings    backup = cfg != null ? cfg.getBackupSettings() : BackupSettings.DEFAULT;
		if (!group.requestBackup(now(), backup)) return;

		AbstractNpc speaker = squad.leader() != null ? squad.leader() : downed;
		radio.say(squad, voice, speaker == downed ? null : speaker.getEntity(), speakerName(speaker), "Backup", "Format",
		          where, null, Map.of());
	}

	private RadioSettings settings() {
		CopConfigProvider cfg = provider.get();
		return cfg != null ? cfg.getRadioSettings() : CopConfigProvider.COP_RADIO_DEFAULTS;
	}

	/** The word a {@code %place%} no caller named falls back to ({@code Unknown_Place}, "the area"). */
	private String unknownPlace() {
		List<String> words = lines.lines("Unknown_Place");
		return words.isEmpty() ? "the area" : words.get(0);
	}

	/** Who overhears a squad's lines beyond the radio range; default nobody (0.20.0 seam). */
	public void setOverhearing(java.util.function.BiPredicate<Player, NpcSquad> overhearing) {
		this.overhearing = overhearing != null ? overhearing : (p, s) -> false;
	}

	/** Extra placeholders, keyed by the hunted player's id (null when none), merged under the voice's own ones (the voice's keys win); default none (0.20.0 seam). */
	public void setExtraPlaceholders(java.util.function.Function<UUID, Map<String, String>> extraPlaceholders) {
		this.extraPlaceholders = extraPlaceholders != null ? extraPlaceholders : id -> null;
	}

	/** Who relays a heard line to the hunted player (hearer, hunted); default nobody (0.20.0 lookout). */
	public void setLookout(java.util.function.BiPredicate<Player, Player> lookout) {
		this.lookout = lookout != null ? lookout : (h, t) -> false;
	}

	/** The overhearing hook; the voice delegates its {@code overhears} here once api 2.7 declares it. */
	boolean overhears(Player player, NpcSquad squad) {
		return overhearing.test(player, squad);
	}

	RadioVoice voice(CopGroup group) {
		return new RadioVoice() {
			@Override
			public String callsign(AbstractNpc npc) {
				return CopRadio.this.speakerName(npc);
			}

			private @Nullable UUID huntedId(NpcSquad squad) {
				return squad == group.getSquad() ? group.getTargetPlayerId() : group.attackerOf(squad);
			}

			@Override
			public @Nullable LivingEntity hunted(NpcSquad squad) {
				UUID id = huntedId(squad);
				if (id == null) return null;
				Player player = Bukkit.getPlayer(id);
				if (player != null) return player;
				Entity entity = Bukkit.getEntity(id);
				return entity instanceof LivingEntity living ? living : null;
			}

			public boolean overhears(Player player, NpcSquad squad) {
				return CopRadio.this.overhears(player, squad);
			}

			@Override
			public boolean relaysTo(Player hearer, NpcSquad squad) {
				LivingEntity target = hunted(squad);
				if (!(target instanceof Player hunter)) return false;

				boolean relayed = lookout.test(hearer, hunter);
				if (relayed) log.debug("LOOKOUT {} -> {}", hearer.getName(), hunter.getName());
				return relayed;
			}

			@Override
			public Map<String, String> extras(NpcSquad squad) {
				Map<String, String> merged = new HashMap<>();
				Map<String, String> hooked = extraPlaceholders.apply(huntedId(squad));
				if (hooked != null) merged.putAll(hooked);
				// last-known, never the live position of the suspect; the voice's own keys win
				merged.putAll(Map.of("tier", group.getTierName(), "level", String.valueOf(group.getLevel()), "place",
				                     placeOf(group.getSquad().lastKnownLocation())));
				return merged;
			}
		};
	}

	private static @Nullable Location locationOf(AbstractNpc npc) {
		LivingEntity entity = npc.getEntity();
		return entity != null ? entity.getLocation() : null;
	}
}
