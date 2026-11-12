package org.luckyraven.gangland.copsncrooks.wanted.gangheat;

import org.luckyraven.gangland.file.configuration.LocalizedModuleYaml;
import org.luckyraven.keystone.persistence.FileManager;

import java.util.Map;

/**
 * The gang chat lines of {@code copsncrooks/gang_heat_messages.yml} (and {@code _es}); {@code %turf%} is the turf name.
 *
 * @since 0.22.0
 */
public class GangHeatMessages extends LocalizedModuleYaml {

	private static final String BASE_NAME = "gang_heat_messages";

	/** One line of the file: its path and the text used when the file lacks it. */
	public enum Key {
		HEAT_WARNING("Heat_Warning", ""),
		RAID_START("Raid_Start", ""),
		RAID_LOST("Raid_Lost", ""),
		RAID_SURVIVED("Raid_Survived", ""),
		RAID_LAPSED("Raid_Lapsed", "");

		public final String path;
		public final String fallback;

		Key(String path, String fallback) {
			this.path     = path;
			this.fallback = fallback;
		}
	}

	public GangHeatMessages(FileManager fileManager) {
		super(fileManager, BASE_NAME);
	}

	/** The line for {@code key} with every {@code %name%} of {@code values} replaced. */
	public String format(Key key, Map<String, String> values) {
		throw new UnsupportedOperationException("TDD stub");
	}
}
