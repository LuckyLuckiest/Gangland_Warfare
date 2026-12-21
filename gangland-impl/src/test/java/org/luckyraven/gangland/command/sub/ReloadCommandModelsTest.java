package org.luckyraven.gangland.command.sub;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.Gangland;
import org.luckyraven.gangland.bootstrap.GanglandContext;
import org.luckyraven.gangland.command.Command;
import org.luckyraven.gangland.command.data.InformationManager;
import org.luckyraven.gangland.file.configuration.ModelsFile;
import org.luckyraven.gangland.util.GanglandChatUtil;
import org.luckyraven.keystone.command.argument.Argument;
import org.luckyraven.keystone.diagnostics.Fault;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.mockito.MockedStatic;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("/glw reload models: the argument reloads models.yml and prints the count and one line per fault")
class ReloadCommandModelsTest {

	private BukkitStatics                 bukkit;
	private MockedStatic<GanglandChatUtil> chat;
	private final List<String>            sent = new ArrayList<>();
	private ModelsFile                    modelsFile;
	private Argument                      models;

	@BeforeEach
	void setUp() {
		bukkit = BukkitStatics.install(); // the argument tree registers a Bukkit permission on construction
		Command.setInformationManager(new InformationManager());
		chat = mockStatic(GanglandChatUtil.class, CALLS_REAL_METHODS);
		chat.when(() -> GanglandChatUtil.sendToOperators(anyString(), anyString()))
		    .thenAnswer(invocation -> sent.add(invocation.getArgument(1)));

		modelsFile = mock(ModelsFile.class);
		GanglandContext context = mock(GanglandContext.class);
		when(context.get(ModelsFile.class)).thenReturn(modelsFile);
		Gangland gangland = mock(Gangland.class);
		when(gangland.getContext()).thenReturn(context);

		ReloadCommand command = new ReloadCommand(gangland);
		command.initializeArguments();
		models = command.getArgument()
		                .getNode()
		                .getChildren()
		                .stream()
		                .map(node -> node.getData())
		                .filter(argument -> List.of(argument.getArguments()).contains("models"))
		                .findFirst()
		                .orElseThrow();
	}

	@AfterEach
	void tearDown() {
		chat.close();
		bukkit.close();
	}

	private void run() {
		models.getAction().accept(models, mock(org.bukkit.command.CommandSender.class), new String[]{"reload", "models"});
	}

	@Test
	@DisplayName("SC-8: the models argument calls ModelsFile.reload, then the count line, then one line per fault")
	void modelsArgument_reloadsAndPrintsFaults() throws IOException {
		Fault fault = Fault.userError("config.invalid", "must be positive")
		                   .with("path", "Models.sports_car.Built.Body.Width")
		                   .with("severity", "ERROR")
		                   .source("models.yml:12:5")
		                   .build();
		when(modelsFile.reload()).thenReturn(List.of(fault));
		when(modelsFile.loadedCount()).thenReturn(2);

		run();

		verify(modelsFile).reload();
		assertTrue(sent.contains("&7Models loaded: &a2"), sent::toString);
		assertTrue(sent.contains(ReloadCommand.formatFault(fault)), sent::toString);
		assertTrue(sent.contains("&aReload has been completed."), sent::toString);
	}

	@Test
	@DisplayName("SC-3: a YAML syntax error prints one fault line with the parser's line and column, not only the generic failure")
	void yamlSyntaxError_printsOneFaultLine() throws IOException {
		IOException parse;
		try {
			new YamlConfiguration().loadFromString("Models:\n  sports_car:\n    Built:\n   Base: [\n");
			throw new AssertionError("the YAML should not parse");
		} catch (InvalidConfigurationException exception) {
			// what FileHandler.reload throws on a syntax error
			parse = new IOException("Failed to parse YAML file models.yml: " + exception.getMessage(), exception);
		}
		when(modelsFile.reload()).thenThrow(parse);

		run();

		assertFalse(sent.contains("&cThere was a problem reloading the plugin!"), sent::toString);
		assertFalse(sent.contains("&aReload has been completed."), "nothing was reloaded (W7F-6): " + sent);
		List<String> faultLines = sent.stream().filter(line -> line.startsWith("&c[ERROR]")).toList();
		assertEquals(1, faultLines.size(), sent::toString);
		String line = faultLines.get(0);
		assertFalse(line.contains("\n"), line);
		assertTrue(line.contains("line ") && line.contains("column "), line);
	}
}
