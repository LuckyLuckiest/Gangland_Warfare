package org.luckyraven.gangland.command.sub;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.keystone.diagnostics.Fault;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ReloadCommandFaultLineTest {

	@Test
	@DisplayName("an error line carries its severity, source line and path")
	void formatFault_error() {
		Fault fault = Fault.userError("config.invalid", "must be positive")
		                   .with("path", "Models.police_chopper.Built.Cabin.Width")
		                   .with("severity", "ERROR")
		                   .source("models.yml:12:5")
		                   .build();

		assertEquals("&c[ERROR] models.yml:12:5 Models.police_chopper.Built.Cabin.Width&7: must be positive",
		             ReloadCommand.formatFault(fault));
	}

	@Test
	@DisplayName("a warning is yellow and a fault without source or path falls back to its code")
	void formatFault_warning() {
		Fault fault = Fault.userError("config.unknown_key", "unknown key").with("severity", "WARNING").build();

		assertEquals("&e[WARNING] config.unknown_key&7: unknown key", ReloadCommand.formatFault(fault));
	}
}
