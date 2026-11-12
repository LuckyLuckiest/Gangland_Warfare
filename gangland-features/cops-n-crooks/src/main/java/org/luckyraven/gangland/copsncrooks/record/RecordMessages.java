package org.luckyraven.gangland.copsncrooks.record;

import org.luckyraven.gangland.copsncrooks.command.CommandMessages;
import org.luckyraven.gangland.file.configuration.LocalizedModuleYaml;
import org.luckyraven.keystone.persistence.FileManager;

import java.util.Map;

/**
 * Text of the criminal record, from {@code copsncrooks/record_messages.yml} ({@code _es} picked by the language).
 *
 * @since 0.22.0
 */
public class RecordMessages extends LocalizedModuleYaml {

	private static final String BASE_NAME = "record_messages";

	/** One line: its path (dotted = nested block), its in-code fallback (equal to the shipped YAML) and its style. */
	public enum Key {
		SHEET_HEADER("Sheet.Header", "&7Criminal record of &f%player%&7:", CommandMessages.Style.NONE),
		SHEET_ROW("Sheet.Row", " &b- &f%district% &7(%crimes%) &7heat &c%heat%&7, bounty &a%bounty%",
		          CommandMessages.Style.NONE),
		SHEET_EMPTY("Sheet.Empty", "&7No criminal record for &f%player%&7.", CommandMessages.Style.COMMAND),
		SHEET_RECOGNIZED("Sheet.Recognized",
		                 " &e&lRecognized &r&7in &f%district%&7: the cops know your face here.",
		                 CommandMessages.Style.NONE),
		SHEET_DEAD_OR_ALIVE("Sheet.Dead_Or_Alive",
		                    " &4&lDEAD OR ALIVE &r&7in &f%district%&7: &c%bounty% &7on your head.",
		                    CommandMessages.Style.NONE),
		SHEET_PAY_AT("Sheet.Pay_At", "&7Pay your fines at &f%station%&7 with &f/glw record pay&7.",
		             CommandMessages.Style.NONE),
		PAY_DONE("Pay.Done", "&aPaid &f%amount%&a to the city for your record in &f%district%&a.",
		         CommandMessages.Style.COMMAND),
		PAY_INSUFFICIENT("Pay.Insufficient", "&cYou cannot afford the &f%amount%&c owed in &f%district%&c.",
		                 CommandMessages.Style.ERROR),
		PAY_NOT_AT_STATION("Pay.Not_At_Station",
		                   "&cYou must be within &f%radius% &cblocks of a police station to pay.",
		                   CommandMessages.Style.ERROR),
		PAY_NOTHING("Pay.Nothing", "&7You have nothing to pay.", CommandMessages.Style.COMMAND),
		PAY_ECONOMY_ERROR("Pay.Economy_Error", "&cThe payment could not be taken. Nothing was charged.",
		                  CommandMessages.Style.ERROR),
		RECOGNIZED_TITLE("Recognized_Title", "&eRecognized in &f%district%", CommandMessages.Style.NONE),
		DEAD_OR_ALIVE_MESSAGE("Dead_Or_Alive_Message", "&4Dead or alive &7in &f%district%",
		                      CommandMessages.Style.NONE),
		PLAYER_NOT_FOUND("Player_Not_Found", "&c%player% &7is not found!", CommandMessages.Style.ERROR),
		NO_PERMISSION_OTHERS("No_Permission_Others", "&cYou don't have permission to view other players' records.",
		                     CommandMessages.Style.ERROR),
		NEEDS_PLAYER("Needs_Player", "&cThe console must name a player.", CommandMessages.Style.ERROR);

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
		String line = render(key);

		for (Map.Entry<String, String> entry : values.entrySet()) {
			line = line.replace("%" + entry.getKey() + "%", entry.getValue());
		}

		return line;
	}

	private String render(Key key) {
		return switch (key.style) {
			case COMMAND -> command(key.path, key.fallback);
			case ERROR -> error(key.path, key.fallback);
			case NONE -> color(key.path, key.fallback);
		};
	}
}
