package org.luckyraven.gangland.copsncrooks.jail;

import org.luckyraven.gangland.file.configuration.LocalizedModuleYaml;
import org.luckyraven.gangland.util.GanglandChatUtil;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.FileInitializer;
import org.luckyraven.keystone.persistence.FileManager;

import java.util.Map;

/**
 * The player-facing text of the playable jail, from {@code copsncrooks/jail_messages.yml} (and {@code _es}). Every key
 * has an in-code fallback equal to the shipped value, so a file that predates a key still reads (modelled on
 * {@code SetupMessages}).
 *
 * @since 0.22.0
 */
public class JailMessages implements FileInitializer {

	private static final String BASE_NAME = "jail_messages";

	private final FileManager fileManager;
	/** Built on first use, so a bare FileManager can construct this bean before the file is registered. */
	private       Source      source;

	/** How a line is rendered: {@code COMMAND} gets the GLW prefix, {@code ERROR} the error prefix, {@code NONE} none. */
	public enum Style {
		COMMAND,
		ERROR,
		NONE
	}

	/** One line of {@code jail_messages.yml}: its path under {@code Jail}, the text used when the file lacks it, and its style. */
	public enum Key {
		ARGUMENTS_MISSING("Arguments_Missing", "&4Missing Arguments&7: ", Style.COMMAND),
		NOT_PLAYER("Not_Player", "&cOnly a player can do that.", Style.ERROR),
		BAD_ID("Bad_Id", "&c%value% is not a number.", Style.ERROR),
		UNKNOWN_JAIL("Unknown_Jail", "&cNo jail with id %id%.", Style.ERROR),
		UNKNOWN_PART("Unknown_Part", "&cThe part must be cells, quarry or yard.", Style.ERROR),
		INCOMPLETE_SELECTION("Incomplete_Selection", "&cSelect both corners with the setup wand first.", Style.ERROR),
		VOLUME_SAVED("Volume_Saved", "&aSaved the %part% of jail %id%.", Style.COMMAND),
		INFO_VOLUMES("Info_Volumes", "&7Volumes: &f%volumes%", Style.NONE),
		INFO_NO_VOLUMES("Info_No_Volumes", "&7Volumes: &fnone", Style.NONE),
		QUARRY_CREDIT("Quarry_Credit", "&6-%seconds%s &7| &f%remaining%s left", Style.NONE),
		COMMISSARY_TITLE("Commissary_Title", "&8Commissary", Style.NONE),
		COMMISSARY_BUTTON_NAME("Commissary_Button_Name", "&6Commissary", Style.NONE),
		COMMISSARY_BUTTON_LORE("Commissary_Button_Lore", "&7Buy snacks with your wallet money.", Style.NONE),
		COMMISSARY_ITEM_LORE("Commissary_Item_Lore", "&7Price: &f%price%", Style.NONE),
		COMMISSARY_BOUGHT("Commissary_Bought", "&aBought %item% for %price%.", Style.COMMAND),
		COMMISSARY_INSUFFICIENT("Commissary_Insufficient", "&cYou cannot afford that.", Style.ERROR),
		COMMISSARY_NO_ECONOMY("Commissary_No_Economy", "&cThe commissary is closed.", Style.ERROR),
		JAILBREAK_PROGRESS("Jailbreak_Progress", "&6Working the loose wall... &f%seconds%s", Style.NONE),
		JAILBREAK_DONE("Jailbreak_Done", "&aYou are out. Run.", Style.COMMAND),
		JAILBREAK_CANCELLED("Jailbreak_Cancelled", "&cYou lost your grip on the wall.", Style.NONE),
		CUFFED_COUNTDOWN("Cuffed_Countdown",
		                 "&cCuffed &8| &7jail in &f%seconds%s &8| &7tap sneak to break free, right-click the officer to bribe, or wait for your crew",
		                 Style.NONE),
		CUFFED_ESCORTED("Cuffed_Escorted",
		                "&cCuffed &8| &7being taken in &8| &7tap sneak to break free, right-click the officer to bribe, or wait for your crew",
		                Style.NONE),
		PAPERWORK_HINT("Paperwork_Hint",
		               "&7Right-click your &fPaperwork&7: bail &f%money_symbol%%bail%&7, bribe &f%money_symbol%%bribe%&7, or the commissary.",
		               Style.NONE),
		PAPERWORK_HINT_NO_COMMISSARY("Paperwork_Hint_No_Commissary",
		                             "&7Right-click your &fPaperwork&7: bail &f%money_symbol%%bail%&7 or bribe &f%money_symbol%%bribe%&7.",
		                             Style.NONE),
		SERVE_RUNNING("Serve_Running", "&7Your sentence is already running: &f%time%&7 left.", Style.NONE),
		SERVE_OFFLINE("Serve_Offline", "&7The clock keeps running while you are offline.", Style.NONE),
		SERVE_QUARRY("Serve_Quarry", "&7Mine in the quarry to cut it.", Style.NONE),
		SERVE_CONFIRM("Serve_Confirm", "&7Your sentence runs: &f%time%&7 left. It keeps running while you are offline.",
		              Style.NONE);

		public final String path;
		public final String fallback;
		public final Style  style;

		Key(String path, String fallback, Style style) {
			this.path     = "Jail." + path;
			this.fallback = fallback;
			this.style    = style;
		}
	}

	public JailMessages(FileManager fileManager) {
		this.fileManager = fileManager;
	}

	@Override
	public FileHandler getFileHandler() {
		return source().getFileHandler();
	}

	/** Drops the cached file binding so the next read starts from the registered file again. */
	@Override
	public void initialize() {
		source = null;
	}

	/** The line for {@code key}, rendered in its style, with every {@code %name%} in {@code values} replaced. */
	public String format(Key key, Map<String, String> values) {
		String line = render(key);
		for (Map.Entry<String, String> entry : values.entrySet())
			line = line.replace("%" + entry.getKey() + "%", entry.getValue());
		return line;
	}

	/**
	 * The usage line for a missing or bad operand: {@code fullUsage} starts with {@code /glw}, so its command is coloured.
	 * ponytail: no GLW prefix here; command() needs Messages.init (unwired in JailMessagesTest), add it when usage goes
	 * through a wired context.
	 */
	public String usage(String fullUsage) {
		return GanglandChatUtil.setArguments(color(Key.ARGUMENTS_MISSING.path, Key.ARGUMENTS_MISSING.fallback), fullUsage);
	}

	private String render(Key key) {
		return switch (key.style) {
			case COMMAND -> command(key.path, key.fallback);
			case ERROR -> error(key.path, key.fallback);
			case NONE -> color(key.path, key.fallback);
		};
	}

	private String color(String key, String fallback) {
		return source().colorLine(key, fallback);
	}

	private String command(String key, String fallback) {
		return source().commandLine(key, fallback);
	}

	private String error(String key, String fallback) {
		return source().errorLine(key, fallback);
	}

	private Source source() {
		if (source == null) {
			source = new Source(fileManager);
		}
		return source;
	}

	/** The localized file reader; its protected base methods are reachable only from inside this subclass. */
	private static final class Source extends LocalizedModuleYaml {

		private Source(FileManager fileManager) {
			super(fileManager, BASE_NAME);
		}

		private String colorLine(String key, String fallback) {
			return color(key, fallback);
		}

		private String commandLine(String key, String fallback) {
			return command(key, fallback);
		}

		private String errorLine(String key, String fallback) {
			return error(key, fallback);
		}
	}
}
