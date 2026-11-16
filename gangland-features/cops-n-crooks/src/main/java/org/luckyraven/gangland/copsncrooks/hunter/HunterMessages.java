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
		// 0.22.0 licence (lane licence): the licence, contract and capture lines
		LICENSE_BOUGHT("License_Bought", "&a&lLICENSE &7You are a licensed bounty hunter until &f%date%&7."),
		LICENSE_ACTIVE("License_Active", "&7You are already licensed until &f%date%&7."),
		LICENSE_NO_FUNDS("License_No_Funds", "&cYou cannot afford a bounty hunter licence."),
		LICENSE_DISABLED("License_Disabled", "&cBounty hunter licences are not sold on this server."),
		LICENSE_REQUIRED("License_Required", "&cYou need a bounty hunter licence to do that. Buy one with /glw hunter license."),
		LICENSE_PLAYERS_ONLY("License_Players_Only", "&cOnly players can do that."),
		CONTRACT_TITLE("Contract_Title", "&6&lBOUNTY CONTRACTS"),
		CONTRACT_NONE("Contract_None_Available", "&7No targets are open for a contract right now."),
		CONTRACT_ENTRY_NAME("Contract_Entry_Name", "&e%player%"),
		CONTRACT_ENTRY_LORE("Contract_Entry_Lore", "&7Escrow: &6%money_symbol%%amount% &7(excluding yours)"),
		CONTRACT_TAKEN("Contract_Taken", "&aYou took the contract on %player%. Follow your compass."),
		CONTRACT_HAVE_ONE("Contract_Already_Have_One", "&cYou already have a contract. Finish it first."),
		CONTRACT_NOT_ELIGIBLE("Contract_Not_Eligible", "&cYou cannot take a contract on that target."),
		CONTRACT_COOLDOWN("Contract_On_Cooldown", "&cThat target was contracted too recently. Try again later."),
		CONTRACT_EXPIRED("Contract_Expired", "&7Your contract on %player% expired."),
		CONTRACT_ENDED("Contract_Ended", "&7Your contract on %player% ended."),
		CONTRACT_COMPASS_NAME("Contract_Compass_Name", "&6Contract compass"),
		CAPTURE_PROGRESS("Capture_Progress", "&7Capturing %player%... %seconds% seconds left"),
		CAPTURE_DONE("Capture_Done", "&a&lCAPTURED &7%player% is in custody."),
		CAPTURE_FAILED("Capture_Failed", "&cThe capture of %player% failed."),
		CAPTURE_PAYOUT("Capture_Payout", "&a+%amount% &7for bringing in %player%."),
		WINDOW_OPENED_HUNTER("Window_Opened_Hunter", "&e%player% is down. Hold right-click on him within %seconds% seconds to capture him."),
		WINDOW_OPENED_TARGET("Window_Opened_Target", "&c%player% has you down. You have %seconds% seconds."),
		WINDOW_ENDED_HUNTER("Window_Ended_Hunter", "&7The capture window on %player% closed."),
		WINDOW_ENDED_TARGET("Window_Ended_Target", "&7The capture window closed.");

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
