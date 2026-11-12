package org.luckyraven.gangland.copsncrooks.config;

import org.luckyraven.gangland.copsncrooks.database.CriminalRecordRepository;
import org.luckyraven.gangland.copsncrooks.record.CriminalRecord;
import org.luckyraven.gangland.copsncrooks.record.RecordMessages;
import org.luckyraven.gangland.copsncrooks.record.RecordSettings;
import org.luckyraven.keystone.bean.Configuration;
import org.luckyraven.keystone.bean.Phase;
import org.luckyraven.keystone.persistence.FileManager;

/**
 * 0.22.0 lane record (SPEC-0.22.0 section 3): the criminal record beans. TDD skeleton: the methods are stubs and not
 * yet {@code @Bean}. The recognized lane appends its own beans after these.
 */
@Configuration(phase = Phase.CONFIG)
public class RecordModuleConfig {

	/** Live {@code Record} settings read from {@code copsncrooks/record.yml}. */
	public RecordSettings.Source recordSettings(FileManager fileManager) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** The record's text, from {@code record_messages(_es).yml}. */
	public RecordMessages recordMessages(FileManager fileManager) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** The record: wires the repository data supplier and loads the saved rows. */
	public CriminalRecord criminalRecord(CriminalRecordRepository repository, RecordSettings.Source settings) {
		throw new UnsupportedOperationException("TDD stub");
	}
}
