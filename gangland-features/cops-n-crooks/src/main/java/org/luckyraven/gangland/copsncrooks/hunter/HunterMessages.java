package org.luckyraven.gangland.copsncrooks.hunter;

import org.luckyraven.gangland.file.configuration.LocalizedModuleYaml;
import org.luckyraven.keystone.persistence.FileManager;

import java.util.Map;

/**
 * The text of the module's own {@code copsncrooks/hunter_messages.yml} ({@code hunter_messages_es.yml} is the Spanish
 * variant, picked by {@code Settings.getLanguagePicked()}). Every key has an in-code fallback equal to the shipped line,
 * so a file that predates a key still reads.
 *
 * @since 0.22.0
 */
public class HunterMessages extends LocalizedModuleYaml {

	private static final String BASE_NAME = "hunter_messages";

	/** One line of {@code hunter_messages.yml}: its path and the text used when the file lacks it. */
	public enum Key {
		POSSE_OUT("Posse_Out", "&c&lBOUNTY HUNTERS &7are riding out after you"),
		POSSE_GAVE_UP("Posse_Gave_Up", "&7The bounty hunters lost your trail and rode off"),
		POSSE_STOOD_DOWN("Posse_Stood_Down", "&7The bounty hunters stood down"),
		CAPTURED_TITLE("Captured_Title", "&c&lCAPTURED"),
		CAPTURED_SUBTITLE("Captured_Subtitle", "&7A bounty hunter brought you in alive"),
		SEND_NO_PERMISSION("Send_No_Permission", "&cYou do not have permission to send bounty hunters."),
		SEND_SENT("Send_Sent", "&aBounty hunters are riding out after %player%."),
		SEND_FAILED("Send_Failed", "&cNo bounty hunters could ride out after %player%."),
		SEND_PLAYER_NOT_FOUND("Send_Player_Not_Found", "&cNo player named %player% is online."),
		SEND_USAGE("Send_Usage", "&cUsage: /glw hunter send <player>"),
		// 0.22.0 licence (lane licence); the fallbacks are TDD stubs until the messages chunk fills them
		LICENSE_BOUGHT("License_Bought", ""),
		LICENSE_ACTIVE("License_Active", ""),
		LICENSE_NO_FUNDS("License_No_Funds", ""),
		LICENSE_DISABLED("License_Disabled", ""),
		LICENSE_REQUIRED("License_Required", ""),
		LICENSE_PLAYERS_ONLY("License_Players_Only", ""),
		CONTRACT_TITLE("Contract_Title", ""),
		CONTRACT_NONE("Contract_None_Available", ""),
		CONTRACT_ENTRY_NAME("Contract_Entry_Name", ""),
		CONTRACT_ENTRY_LORE("Contract_Entry_Lore", ""),
		CONTRACT_TAKEN("Contract_Taken", ""),
		CONTRACT_HAVE_ONE("Contract_Already_Have_One", ""),
		CONTRACT_NOT_ELIGIBLE("Contract_Not_Eligible", ""),
		CONTRACT_COOLDOWN("Contract_On_Cooldown", ""),
		CONTRACT_EXPIRED("Contract_Expired", ""),
		CONTRACT_ENDED("Contract_Ended", ""),
		CONTRACT_COMPASS_NAME("Contract_Compass_Name", ""),
		CAPTURE_PROGRESS("Capture_Progress", ""),
		CAPTURE_DONE("Capture_Done", ""),
		CAPTURE_FAILED("Capture_Failed", ""),
		CAPTURE_PAYOUT("Capture_Payout", "");

		public final String path;
		public final String fallback;

		Key(String name, String fallback) {
			this.path     = "Hunters.Messages." + name;
			this.fallback = fallback;
		}
	}

	public HunterMessages(FileManager fileManager) {
		super(fileManager, BASE_NAME);
	}

	/** The line for {@code key}, colour-coded, with every {@code %name%} in {@code values} replaced. */
	public String format(Key key, Map<String, String> values) {
		String line = color(key.path, key.fallback);
		for (Map.Entry<String, String> entry : values.entrySet()) {
			line = line.replace("%" + entry.getKey() + "%", entry.getValue());
		}
		return line;
	}
}
