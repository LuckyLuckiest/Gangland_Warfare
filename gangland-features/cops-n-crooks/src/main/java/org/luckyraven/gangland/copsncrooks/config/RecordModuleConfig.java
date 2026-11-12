package org.luckyraven.gangland.copsncrooks.config;

import org.luckyraven.gangland.copsncrooks.database.CriminalRecordRepository;
import org.luckyraven.gangland.copsncrooks.record.CriminalRecord;
import org.luckyraven.gangland.copsncrooks.record.RecordMessages;
import org.luckyraven.gangland.copsncrooks.record.RecordSettings;
import org.luckyraven.keystone.bean.Bean;
import org.luckyraven.keystone.bean.Configuration;
import org.luckyraven.keystone.bean.Phase;
import org.luckyraven.keystone.exception.PluginException;
import org.luckyraven.keystone.persistence.FileHandler;
import org.luckyraven.keystone.persistence.FileManager;
import org.luckyraven.keystone.persistence.config.ConfigReport;
import org.luckyraven.keystone.persistence.config.FileHandlerReader;

import java.io.IOException;
import java.util.Objects;

/**
 * 0.22.0 lane record (SPEC-0.22.0 section 3): the criminal record beans. The recognized lane appends its own beans
 * after these.
 */
@Configuration(phase = Phase.CONFIG)
public class RecordModuleConfig {

	private static final String FILE_NAME = "record";

	/** Live {@code Record} settings read from {@code copsncrooks/record.yml}. */
	@Bean
	public RecordSettings.Source recordSettings(FileManager fileManager) {
		FileHandler handler;

		try {
			fileManager.checkFileLoaded(FILE_NAME);
			handler = Objects.requireNonNull(fileManager.getFile(FILE_NAME));
		} catch (IOException exception) {
			throw new PluginException(exception);
		}

		return RecordSettings.Source.reading(() -> FileHandlerReader.read(handler, new ConfigReport()));
	}

	/** The record's text, from {@code record_messages(_es).yml}. */
	@Bean
	public RecordMessages recordMessages(FileManager fileManager) {
		return new RecordMessages(fileManager);
	}

	/** The record: wires the repository data supplier and loads the saved rows. */
	@Bean
	public CriminalRecord criminalRecord(CriminalRecordRepository repository, RecordSettings.Source settings) {
		CriminalRecord record = new CriminalRecord(repository, settings, System::currentTimeMillis);
		repository.setDataSupplier(record::all);
		record.load();
		return record;
	}
}
