package org.luckyraven.gangland.copsncrooks.detainment.transport;

import org.luckyraven.gangland.file.configuration.LocalizedModuleYaml;
import org.luckyraven.keystone.persistence.FileManager;

import java.util.Map;

/**
 * The prisoner transport text, from the module's own {@code copsncrooks/transport_messages.yml} (0.22.0 lane transport).
 * Every key has an in-code fallback equal to the shipped line.
 *
 * @since 0.22.0
 */
public class TransportMessages extends LocalizedModuleYaml {

	private static final String BASE_NAME = "transport_messages";

	/** One line of {@code transport_messages.yml}: its path in the file and the text used when the file lacks it. */
	public enum Key {
		PRISONER_TITLE("Prisoner_Title", "&7You are being taken to &f%station%&7. Stay with the officer."),
		ALERT("Alert", "&c%player% &7is being taken to &f%station% &7- near &f%x%, %z%"),
		RESCUED("Rescued", "&aThe escort is down. You are free!"),
		ARRIVED("Arrived", "&cYou have arrived at &f%station%&c.");

		public final String path;
		public final String fallback;

		Key(String path, String fallback) {
			this.path     = path;
			this.fallback = fallback;
		}
	}

	public TransportMessages(FileManager fileManager) {
		super(fileManager, BASE_NAME);
	}

	/** The line for {@code key}, coloured, with every {@code %name%} in {@code values} replaced. */
	public String format(Key key, Map<String, String> values) {
		String line = color(key.path, key.fallback);
		for (Map.Entry<String, String> entry : values.entrySet()) {
			line = line.replace("%" + entry.getKey() + "%", entry.getValue());
		}
		return line;
	}
}
