package org.luckyraven.gangland.copsncrooks.jail;

import org.luckyraven.gangland.file.configuration.LocalizedModuleYaml;
import org.luckyraven.keystone.persistence.FileManager;

import java.util.Map;

/**
 * The player-facing text of the playable jail, from {@code copsncrooks/jail_messages.yml} (and {@code _es}). Every key
 * has an in-code fallback equal to the shipped value (TDD skeleton, cnc22 jail: modelled on {@code SetupMessages}).
 *
 * @since 0.22.0
 */
public class JailMessages extends LocalizedModuleYaml {

	private static final String BASE_NAME = "jail_messages";

	/** How a line is rendered: {@code COMMAND} gets the GLW prefix, {@code ERROR} the error prefix, {@code NONE} none. */
	public enum Style {
		COMMAND,
		ERROR,
		NONE
	}

	/** One line of {@code jail_messages.yml}: its path under {@code Jail}, the text used when the file lacks it, and its style. */
	public enum Key {
		ARGUMENTS_MISSING("Arguments_Missing", Style.COMMAND),
		NOT_PLAYER("Not_Player", Style.ERROR),
		BAD_ID("Bad_Id", Style.ERROR),
		UNKNOWN_JAIL("Unknown_Jail", Style.ERROR),
		UNKNOWN_PART("Unknown_Part", Style.ERROR),
		INCOMPLETE_SELECTION("Incomplete_Selection", Style.ERROR),
		VOLUME_SAVED("Volume_Saved", Style.COMMAND),
		INFO_VOLUMES("Info_Volumes", Style.NONE),
		INFO_NO_VOLUMES("Info_No_Volumes", Style.NONE),
		QUARRY_CREDIT("Quarry_Credit", Style.NONE),
		COMMISSARY_TITLE("Commissary_Title", Style.NONE),
		COMMISSARY_BUTTON_NAME("Commissary_Button_Name", Style.NONE),
		COMMISSARY_BUTTON_LORE("Commissary_Button_Lore", Style.NONE),
		COMMISSARY_ITEM_LORE("Commissary_Item_Lore", Style.NONE),
		COMMISSARY_BOUGHT("Commissary_Bought", Style.COMMAND),
		COMMISSARY_INSUFFICIENT("Commissary_Insufficient", Style.ERROR),
		COMMISSARY_NO_ECONOMY("Commissary_No_Economy", Style.ERROR);

		public final String path;
		/** Skeleton: empty; the messages chunk sets the shipped English text. */
		public final String fallback;
		public final Style  style;

		Key(String path, Style style) {
			this.path     = "Jail." + path;
			this.fallback = "";
			this.style    = style;
		}
	}

	public JailMessages(FileManager fileManager) {
		super(fileManager, BASE_NAME);
	}

	/** The line for {@code key}, rendered in its style, with every {@code %name%} in {@code values} replaced. */
	public String format(Key key, Map<String, String> values) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** The usage line for a missing or bad operand: {@code fullUsage} starts with {@code /glw}. */
	public String usage(String fullUsage) {
		throw new UnsupportedOperationException("TDD stub");
	}
}
