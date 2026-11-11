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
		// TDD stub: the shipped texts arrive with the green wave (the fallback must then equal the YAML line).
		POSSE_OUT("Posse_Out", ""),
		POSSE_GAVE_UP("Posse_Gave_Up", ""),
		POSSE_STOOD_DOWN("Posse_Stood_Down", ""),
		CAPTURED_TITLE("Captured_Title", ""),
		CAPTURED_SUBTITLE("Captured_Subtitle", ""),
		SEND_NO_PERMISSION("Send_No_Permission", ""),
		SEND_SENT("Send_Sent", ""),
		SEND_FAILED("Send_Failed", ""),
		SEND_PLAYER_NOT_FOUND("Send_Player_Not_Found", ""),
		SEND_USAGE("Send_Usage", "");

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
		throw new UnsupportedOperationException("TDD stub");
	}
}
