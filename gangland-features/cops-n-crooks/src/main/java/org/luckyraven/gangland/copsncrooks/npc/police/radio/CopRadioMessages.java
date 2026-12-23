package org.luckyraven.gangland.copsncrooks.npc.police.radio;

import org.luckyraven.gangland.file.configuration.LocalizedModuleYaml;
import org.luckyraven.gangland.npc.radio.RadioLines;
import org.luckyraven.keystone.persistence.FileManager;

import java.util.List;
import java.util.Map;

/**
 * Police-radio lines, backed by the module's own {@code copsncrooks/cop_radio_messages.yml} (English, always shipped) /
 * {@code copsncrooks/cop_radio_messages_es.yml} (Spanish, optional — picked by {@code Settings.getLanguagePicked()} via
 * {@link LocalizedModuleYaml}). {@code Lines.<key>} holds the candidate lines for one radio signal; {@code Format},
 * {@code Dispatch_Format}, {@code Compass}, {@code Sides}, {@code Unknown_Place}, {@code Speaker_Name} and
 * {@code Lookout_Format} live at the document root, not under {@code Lines}, and are read straight from there.
 *
 * @since 1.13.0
 */
public class CopRadioMessages extends LocalizedModuleYaml implements RadioLines {

	private static final String BASE_NAME = "cop_radio_messages";

	private static final List<String> DEFAULT_FORMAT          = List.of("&9&l[RADIO] &b%unit%&8: &7%line%");
	private static final List<String> DEFAULT_DISPATCH_FORMAT = List.of("&9&l[DISPATCH] &7%line%");
	private static final List<String> DEFAULT_COMPASS         = List.of("north", "north-east", "east", "south-east",
	                                                                    "south", "south-west", "west", "north-west");
	private static final List<String> DEFAULT_SIDES           = List.of("front", "left", "right", "back");
	private static final List<String> DEFAULT_UNKNOWN_PLACE   = List.of("the area");
	private static final List<String> DEFAULT_SPEAKER_NAME    = List.of("{rank} {role} &f{name} &7#{number}");
	private static final List<String> DEFAULT_LOOKOUT_FORMAT  = List.of("&8[Lookout %name%] &r%line%");

	private static final Map<String, List<String>> DEFAULT_LINES = Map.ofEntries(
			Map.entry("Contact", List.of("Contact! Suspect %distance% blocks %direction%!",
			                             "Eyes on %target%, %direction%!")),
			Map.entry("Contact_Lost", List.of("Lost visual near %place%. Searching the last known position.")),
			Map.entry("Engage", List.of("Suspect in sight, engaging!", "Shots fired, engaging!")),
			Map.entry("Push", List.of("%member%, move in on him!", "%member%, close the distance!")),
			Map.entry("Flank_Left", List.of("%member%, take his %side%!",
			                                "%member%, swing round and cover his %side%!")),
			Map.entry("Flank_Right", List.of("%member%, take his %side%!",
			                                 "%member%, cut him off on his %side%!")),
			Map.entry("Reposition", List.of("Moving, cover me!", "Changing position!")),
			Map.entry("Search", List.of("Spread out, find him!", "Sweep the area!")),
			Map.entry("Route", List.of("Going round, finding a way to him.", "Cutting round to him!")),
			Map.entry("Route_High", List.of("He's up high, finding a way up.")),
			Map.entry("Route_Search", List.of("Going round, checking his last position.", "Taking the long way, searching the area.")),
			Map.entry("Climb", List.of("Taking the ladder!", "Going up!")),
			Map.entry("No_Route", List.of("Can't reach him, surround the building!", "Hold the exits!")),
			Map.entry("Check_Fire", List.of("Check your fire, friendly in the line!")),
			Map.entry("Reloading", List.of("Reloading, cover me!", "Changing mags!")),
			Map.entry("Man_Down", List.of("Officer down! %member% is down!", "Man down!")),
			Map.entry("Leader_Down", List.of("%member% is down! %unit% taking point!")),
			Map.entry("Commander_Down", List.of("Commander down! Fall back, fall back!",
			                                    "We lost %member%! Pull back to cover!")),
			Map.entry("Ack", List.of("Copy.", "Moving.", "On it.")),
			Map.entry("Responding", List.of("%unit% responding, en route!", "Copy, moving to assist!")),
			Map.entry("Fall_Back", List.of("Taking fire, falling back to cover!", "Pulling back, cover me!")),
			Map.entry("In_Cover", List.of("In cover!", "I'm behind cover, keep him busy!")),
			Map.entry("Hit", List.of("I'm hit! I'm at %health%%, need a medic!", "Taking hits, I'm bleeding - %health%% left, need a medic!", "Hit, I'm at %health%%, somebody cover me!")),
			Map.entry("Medic_Moving", List.of("Medic en route to %member%, %distance% blocks out, ETA %eta% seconds!", "%member%, hold on, %distance% blocks out, I'm coming to you!", "Moving up to %member%, %distance% blocks, stay down!")),
			Map.entry("Covering_Fire", List.of("Cover the medic, lay it down!", "Covering fire!")),
			Map.entry("Medic_Pinned", List.of("Pinned down, can't reach %member%!")),
			Map.entry("Patched_Up", List.of("%member% is stable at %health%%, back in it!", "Patient stable, %health%% health. You're good, get back in there!", "%member% patched up - %health%%. Back in the fight!")),
			Map.entry("Overwatch_Set", List.of("Overwatch in position, %distance% blocks %direction%, I have eyes on the suspect.", "%role% set, %distance% blocks %direction%. Eyes on %target%.", "In the nest, %distance% blocks %direction%. Clear line on the suspect.")),
			Map.entry("Marksman_Spotted", List.of("Target spotted, %distance% blocks %direction%! Holding for the shot.", "I have eyes on %target%, %distance% blocks %direction%!", "Visual on the suspect, %direction%, range %distance%.")),
			Map.entry("Marksman_Lost", List.of("Lost the target! Scanning %direction%.", "Target's out of my scope, last seen %direction%.", "No visual from overwatch, check %direction%!")),
			Map.entry("Marksman_Reloading", List.of("Overwatch reloading, I'm blind for a few seconds!", "Changing mags, someone watch my sector!", "Reloading the rifle, keep his head down!")),
			Map.entry("Shield_Up", List.of("Shield up, holding the line!", "%role% up front, nobody gets past me!", "Covering the squad, shields up!")),
			Map.entry("Flanking", List.of("Moving to flank, %direction%!", "Going wide %direction%, I'll get behind him!", "Flanking %direction%, keep him busy!")),
			Map.entry("Commander_Orders", List.of("Defender, hold the line! Assault, flank %direction%! Marksman, overwatch!", "All units, engage! Defender up front, Assault go wide %direction%!", "Squad, positions! Defender hold, Assault flank, Marksman take the high ground!")),
			Map.entry("Commander_Orders_Undirected", List.of("All units, engage! Stay together and cover each other!", "Squad, positions! Watch your sectors!", "Contact ahead! Spread out and keep him pinned!")),
			Map.entry("Flanking_Undirected", List.of("Moving to flank!", "Going wide, I'll get behind him!", "Flanking, keep him busy!")),
			Map.entry("Commander_Orders_Basic", List.of("All units, engage! Stay together and cover each other!", "Squad, positions! Watch your sectors, %direction% first!", "Contact ahead, %direction%! Spread out and keep him pinned!")),
			Map.entry("Status_Check", List.of("Lost him! All units, sound off - report your status.", "Contact broken, check in, who's hurt?", "Regroup on me and report your status.")),
			Map.entry("Pull_Back", List.of("%member% is down! Everyone fall back to cover and regroup on me!", "Man down, %member%! Pull back to cover, medic on him!", "We lost %member%! Don't bunch up, fall back and cover each other!")),
			Map.entry("Medic_Treating", List.of("Applying field dressing, %member%, stay with me.", "Hold still %member%, patching you up. You're at %health%%.", "%role% here, applying pressure, hold still, %member%!")),
			Map.entry("Resisting", List.of("Suspect is resisting! Take him down!")),
			Map.entry("Backup", List.of("Requesting backup at my location!", "Need more units here, now!")),
			Map.entry("Dispatch_Wanted", List.of("All units, be advised: %target% is wanted in %place%, level %level%.")),
			Map.entry("Dispatch_En_Route", List.of("%count% units en route from %station%, ETA %eta% s.")),
			Map.entry("Wipe_Refill", List.of("Squad down. Backup inbound in %eta% s.")),
			Map.entry("Handoff", List.of("Lost him heading %direction%. Units ahead, pick him up.")),
			Map.entry("Post_Up", List.of("Holding the corner.")),
			Map.entry("Eyes_On", List.of("Eyes on suspect near %place%, moving %direction%.")),
			Map.entry("Returning_To_Patrol", List.of("Units returning to patrol.")),
			Map.entry("Escalate", List.of("%tier% units en route to %target%.")),
			Map.entry("Stand_Down", List.of("Suspect cleared. Returning to patrol.")),
			Map.entry("Regroup", List.of("Two down! Pull back to cover, backup is coming!", "We're losing men, fall back and wait for backup!")),
			Map.entry("Regroup_Push", List.of("Backup's here! All units, push together!", "Everyone move in, now!")),
			Map.entry("Shots_Fired", List.of("Shots fired! Converge on the sound!", "Gunfire, he's close! Move in!")),
			// 0.21.0
			Map.entry("Surrender_Accepted", List.of("He's giving up! Hold your fire, cuff him!", "Hands are up, he's surrendering!")),
			Map.entry("Standoff", List.of("Barricade! Perimeter up, everyone to cover!", "He's holed up, set the perimeter!")),
			Map.entry("Negotiate", List.of("Suspect, come out with your hands where I can see them! %seconds% seconds!", "Talk to me! Step out in %seconds% seconds or we come in!")),
			Map.entry("Standoff_Over", List.of("Time's up, we're going in style!", "Barricade's down, all units moving in with style!")),
			Map.entry("Stack_Up", List.of("Stack up on the door! Shield, you're first!", "Stacking up, hold the door!")),
			Map.entry("Breach", List.of("Breach! Breach! Go, go, go!", "Breaching now, move in!")),
			Map.entry("Flashbang", List.of("Flashbang out! Eyes closed!", "Flash out, going in!")),
			Map.entry("Most_Wanted", List.of("All units, be advised: %target% is the city's Most Wanted, last seen near %place%.")),
			// 0.20.0
			Map.entry("Caller_911", List.of("911 caller reports %crime% near %place%. Suspect: %suspect%.")),
			Map.entry("Suspect_Description", List.of("Suspect is %suspect%.")),
			Map.entry("Tracker_Tagged", List.of("Tracker's on the car. Dispatch has his position.")),
			Map.entry("Tracker_Ping", List.of("Tracker ping, he's at %place%.")),
			Map.entry("Overwatch_Spotted", List.of("Overwatch, eyes on. He's %distance% blocks out, %direction%.")),
			Map.entry("Patrol_Sighting", List.of("Patrol here, I see the suspect at %place%.")),
			// 0.21.2
			Map.entry("Officer_Report", List.of("%reporter% reports %crime% near %place%. All units respond.")),
			Map.entry("Radio_Check", List.of("Unit %unit%, status check.")),
			Map.entry("Officer_Missing",
			          List.of("Unit %unit% is not answering. Units, check his last position near %place%.")),
			Map.entry("Scene_Found", List.of("On scene near %place%. Officer down, no sign of the shooter.")),
			Map.entry("Scene_Suspect", List.of("Suspect spotted near the scene, moving in!")),
			Map.entry("Scene_Clear", List.of("Scene near %place% is clear. Suspect is gone.")),
			// 0.23.0
			Map.entry("K9_Attack", List.of("Release the dog! Get him, boy!", "K9 going in!")),
			Map.entry("K9_Track", List.of("Dog's got the scent. Find him, boy!")),
			Map.entry("K9_Found", List.of("Dog's barking, %distance% blocks %direction%! He's there!")),
			Map.entry("K9_Recall", List.of("Here, boy! Come back!")),
			Map.entry("K9_Back", List.of("Dog's back with me.")),
			Map.entry("K9_Overdue", List.of("My dog's not answering! Fan out, find him!")),
			Map.entry("K9_Down", List.of("They got the dog! K9 down!")),
			Map.entry("Chopper_Up", List.of("%callsign% on station over %place%.")),
			Map.entry("Chopper_Spotted", List.of("%callsign%: spotlight on the suspect near %place%!")),
			Map.entry("Chopper_Lost", List.of("%callsign%: lost him under cover.")),
			Map.entry("Chopper_Down", List.of("%callsign% is going down! %callsign% is down!")),
			// 0.24.0: a chase with a car, and the arrest
			Map.entry("Vehicle_Pursuit", List.of("In pursuit of a %vehicle%, heading %direction%.",
			          "He's running in a %vehicle%, heading %direction%!")),
			Map.entry("Suspect_Bailed", List.of("He's out of the car, on foot!",
			          "He left the car, he's on foot now!")),
			Map.entry("Roadblock_Set", List.of("Roadblock is up near %place%.",
			          "We have the road closed near %place%.")),
			Map.entry("Spikes_Hit", List.of("Spikes got him, his tyres are gone!",
			          "He hit the spikes, he won't get far!")),
			Map.entry("Pull_Over_Fled", List.of("He ran the stop, %vehicle%, heading %direction%.",
			          "Driver failed to stop, %vehicle%, heading %direction%.")),
			Map.entry("Out_Of_Car", List.of("Out of the car, hands where I can see them!",
			          "Get out of the car, now!")),
			Map.entry("Cuffing", List.of("Cuffing him, cover me.",
			          "Putting the cuffs on, watch my back.")),
			Map.entry("In_Custody", List.of("Suspect in custody.",
			          "Cuffs are on, we have him.")));

	public CopRadioMessages(FileManager fileManager) {
		super(fileManager, BASE_NAME);
	}

	/**
	 * {@code Format}/{@code Dispatch_Format}/{@code Compass}/{@code Sides} are read at the document root; every other
	 * key is a signal's line pool, read under {@code Lines.<key>}. An unrecognised key falls back to the empty list
	 * (silent), same as an explicit {@code key: []} in YAML.
	 */
	@Override
	public List<String> lines(String key) {
		return switch (key) {
			case "Format" -> list("Format", DEFAULT_FORMAT);
			case "Dispatch_Format" -> list("Dispatch_Format", DEFAULT_DISPATCH_FORMAT);
			case "Compass" -> list("Compass", DEFAULT_COMPASS);
			case "Sides" -> list("Sides", DEFAULT_SIDES);
			case "Unknown_Place" -> list("Unknown_Place", DEFAULT_UNKNOWN_PLACE);
			case "Speaker_Name" -> list("Speaker_Name", DEFAULT_SPEAKER_NAME);
			case "Lookout_Format" -> list("Lookout_Format", DEFAULT_LOOKOUT_FORMAT);
			default -> list("Lines." + key, DEFAULT_LINES.getOrDefault(key, List.of()));
		};
	}
}
