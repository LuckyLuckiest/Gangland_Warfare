package org.luckyraven.gangland.copsncrooks.npc.police.radio;

import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopConfigProvider;
import org.luckyraven.gangland.copsncrooks.npc.police.config.YamlCopConfigProvider;
import org.luckyraven.gangland.file.configuration.Settings;
import org.luckyraven.gangland.npc.radio.RadioSettings;
import org.luckyraven.keystone.persistence.config.ConfigParser;
import org.luckyraven.keystone.persistence.config.ConfigReport;
import org.luckyraven.keystone.persistence.config.NodeReader;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * A real {@link CopRadio} for the tests that ask whether a line REACHES the suspect's chat: the shipped
 * {@code cops.yml} (gaps, cooldowns, the forced priority kinds) and the shipped English lines, a clock of 50 ms a tick
 * and a queue for the lines said later. No sound: a real one needs a server.
 */
public final class RadioRig {

	private record Due(long at, Runnable task) {
	}

	public final CopRadio     radio;
	/** What the suspect read, without colours, in order. */
	public final List<String> heard = new ArrayList<>();

	private final List<Due> queue = new ArrayList<>();
	private       long      clock = 1_000_000L;

	/** {@code suspect} is the only player of {@code world}. */
	public RadioRig(World world, Player suspect) {
		this(world, suspect, resource("copsncrooks/cops.yml"));
	}

	/** With another {@code cops.yml}, for a server that kept an older one. */
	public RadioRig(World world, Player suspect, String copsYml) {
		primeMoneySymbol();
		when(world.getPlayers()).thenReturn(List.of(suspect));
		doAnswer(inv -> heard.add(inv.<String>getArgument(0).replaceAll("\u00A7.", ""))).when(suspect).sendMessage(anyString());

		RadioSettings read = parse(copsYml).getRadioSettings();
		RadioSettings mute = new RadioSettings(read.enabled(), read.range(), read.targetRange(), read.squadGapMs(),
		                                       read.playerGapMs(), read.ackDelayTicks(), read.responderMax(),
		                                       read.cooldownMs(), read.priority(), null, 1f, 1f);
		CopConfigProvider provider = mock(CopConfigProvider.class);
		when(provider.getRadioSettings()).thenReturn(mute);

		YamlConfiguration lines = YamlConfiguration.loadConfiguration(
				new StringReader(resource("copsncrooks/cop_radio_messages.yml")));
		radio = new CopRadio(() -> provider, key -> pool(lines, key), () -> clock,
		                     (task, ticks) -> queue.add(new Due(clock + ticks * 50L, task)));
	}

	/**
	 * Another, ordinary line in this very tick: it starts both the squad's gap and the suspect's, the two that swallow a
	 * line said next to it.
	 */
	public void busy(CopGroup group, Player suspect) {
		assertTrue(radio.dispatch(group, suspect, "Regroup", 3, "SWAT"), "the line in the way was not said");
	}

	/** Lets {@code ticks} server ticks go by: every line that falls due is said. */
	public void pass(int ticks) {
		for (int i = 0; i < ticks; i++) {
			clock += 50L;
			for (Due due : List.copyOf(queue)) {
				if (due.at() <= clock && queue.remove(due)) due.task().run();
			}
		}
	}

	/** How many lines the suspect read that contain {@code text}. */
	public long count(String text) {
		return heard.stream().filter(line -> line.contains(text)).count();
	}

	/** Whether the suspect read one of the shipped wordings of {@code key}, matched up to its first placeholder. */
	public boolean heard(String key) {
		return pool(YamlConfiguration.loadConfiguration(new StringReader(resource("copsncrooks/cop_radio_messages.yml"))), key)
				.stream().map(line -> line.split("%")[0]).anyMatch(start -> !start.isBlank() && count(start) > 0);
	}

	private static List<String> pool(YamlConfiguration lines, String key) {
		if (lines.isString(key)) return List.of(Objects.requireNonNull(lines.getString(key)));
		return lines.isList(key) ? lines.getStringList(key) : lines.getStringList("Lines." + key);
	}

	/** Its Radio block only: the tiers' items need a server version, which a mocked Bukkit has not. */
	private static CopConfigProvider parse(String yaml) {
		Matcher radio = Pattern.compile("(?ms)^ {3}Radio:.*?(?=^ {3}\\w)").matcher(yaml.replace("\r", "") + "\n   End:\n");
		String  block = "Cops:\n" + (radio.find() ? radio.group() : "   Enabled: true\n");

		ConfigReport report = new ConfigReport();
		return new YamlCopConfigProvider(NodeReader.of(new ConfigParser().parse(Path.of("cops.yml"), new StringReader(block),
		                                                                        report).root(), report), report, null, null);
	}

	private static String resource(String name) {
		try (InputStream in = Objects.requireNonNull(RadioRig.class.getClassLoader().getResourceAsStream(name), name)) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		} catch (IOException exception) {
			throw new UncheckedIOException(exception);
		}
	}

	/** Colouring a line reads {@code Settings.moneySymbol}, which only a loaded settings.yml sets. */
	private static void primeMoneySymbol() {
		try {
			Field field = Settings.class.getDeclaredField("moneySymbol");
			field.setAccessible(true);
			if (field.get(null) == null) field.set(null, "$");
		} catch (ReflectiveOperationException exception) {
			throw new IllegalStateException(exception);
		}
	}
}
