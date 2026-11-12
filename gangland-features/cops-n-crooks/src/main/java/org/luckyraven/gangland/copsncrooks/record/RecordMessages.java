package org.luckyraven.gangland.copsncrooks.record;

import org.luckyraven.gangland.copsncrooks.command.CommandMessages;
import org.luckyraven.gangland.file.configuration.LocalizedModuleYaml;
import org.luckyraven.keystone.persistence.FileManager;

import java.util.Map;

/**
 * Text of the criminal record, from {@code copsncrooks/record_messages.yml} ({@code _es} picked by the language).
 * TDD skeleton: the fallbacks are blank and {@link #format} is a stub.
 *
 * @since 0.22.0
 */
public class RecordMessages extends LocalizedModuleYaml {

	private static final String BASE_NAME = "record_messages";

	/** One line: its path (dotted = nested block), its in-code fallback (equal to the shipped YAML) and its style. */
	public enum Key {
		SHEET_HEADER("Sheet.Header", "", CommandMessages.Style.NONE),
		SHEET_ROW("Sheet.Row", "", CommandMessages.Style.NONE),
		SHEET_EMPTY("Sheet.Empty", "", CommandMessages.Style.COMMAND),
		SHEET_RECOGNIZED("Sheet.Recognized", "", CommandMessages.Style.NONE),
		SHEET_DEAD_OR_ALIVE("Sheet.Dead_Or_Alive", "", CommandMessages.Style.NONE),
		SHEET_PAY_AT("Sheet.Pay_At", "", CommandMessages.Style.NONE),
		PAY_DONE("Pay.Done", "", CommandMessages.Style.COMMAND),
		PAY_INSUFFICIENT("Pay.Insufficient", "", CommandMessages.Style.ERROR),
		PAY_NOT_AT_STATION("Pay.Not_At_Station", "", CommandMessages.Style.ERROR),
		PAY_NOTHING("Pay.Nothing", "", CommandMessages.Style.COMMAND),
		PAY_ECONOMY_ERROR("Pay.Economy_Error", "", CommandMessages.Style.ERROR),
		RECOGNIZED_TITLE("Recognized_Title", "", CommandMessages.Style.NONE),
		DEAD_OR_ALIVE_MESSAGE("Dead_Or_Alive_Message", "", CommandMessages.Style.NONE),
		PLAYER_NOT_FOUND("Player_Not_Found", "", CommandMessages.Style.ERROR),
		NO_PERMISSION_OTHERS("No_Permission_Others", "", CommandMessages.Style.ERROR),
		NEEDS_PLAYER("Needs_Player", "", CommandMessages.Style.ERROR);

		public final String                path;
		public final String                fallback;
		public final CommandMessages.Style style;

		Key(String path, String fallback, CommandMessages.Style style) {
			this.path     = path;
			this.fallback = fallback;
			this.style    = style;
		}
	}

	public RecordMessages(FileManager fileManager) {
		super(fileManager, BASE_NAME);
	}

	/** The line for {@code key}, rendered in its style, with every {@code %name%} in {@code values} replaced. */
	public String format(Key key, Map<String, String> values) {
		throw new UnsupportedOperationException("TDD stub");
	}
}
