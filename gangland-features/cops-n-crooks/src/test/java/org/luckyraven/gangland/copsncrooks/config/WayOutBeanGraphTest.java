package org.luckyraven.gangland.copsncrooks.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.jail.JailMessages;
import org.luckyraven.gangland.copsncrooks.jail.volume.JailVolumes;
import org.luckyraven.gangland.copsncrooks.detainment.breakfree.BreakFreeService;
import org.luckyraven.gangland.copsncrooks.detainment.transit.TransitService;
import org.luckyraven.keystone.bean.Bean;
import org.luckyraven.keystone.bean.BeanDefinition;
import org.luckyraven.keystone.bean.BeanGraph;
import org.luckyraven.keystone.bean.Configuration;
import org.luckyraven.keystone.bean.Phase;
import org.luckyraven.keystone.bean.Qualifier;

import java.io.File;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 0.23.2 way-out: {@code sentenceService()} now takes TransitService, BreakFreeService and JailMessages and
 * {@code paperworkView()} takes JailMessages and JailVolumes. The live factory only orders beans at boot, so this runs
 * the real {@link BeanGraph#topologicalSort} over every {@code @Bean} method of the module's configurations (built
 * from reflection, no boot) and fails on any dependency cycle the new parameters would close.
 */
@DisplayName("Way-out bean graph - no dependency cycle from the new bean parameters")
class WayOutBeanGraphTest {

	private static List<Class<?>> configurations() throws URISyntaxException, ClassNotFoundException {
		File dir = new File(CopsNCrooksModuleConfig.class.getResource("CopsNCrooksModuleConfig.class").toURI())
				.getParentFile();
		List<Class<?>> result = new ArrayList<>();
		for (String name : dir.list()) {
			if (!name.endsWith(".class") || name.contains("$")) continue;
			Class<?> type = Class.forName(CopsNCrooksModuleConfig.class.getPackageName() + "."
					+ name.substring(0, name.length() - ".class".length()));
			if (type.isAnnotationPresent(Configuration.class)) result.add(type);
		}
		return result;
	}

	private static Map<Phase, List<BeanDefinition>> definitions() throws Exception {
		Map<Phase, List<BeanDefinition>> byPhase = new EnumMap<>(Phase.class);
		for (Class<?> config : configurations()) {
			Phase phase = config.getAnnotation(Configuration.class).phase();
			for (Method method : config.getDeclaredMethods()) {
				if (!method.isAnnotationPresent(Bean.class)) continue;
				List<BeanDefinition.ParameterRequirement> params = new ArrayList<>();
				for (Parameter parameter : method.getParameters()) {
					Qualifier qualifier = parameter.getAnnotation(Qualifier.class);
					params.add(new BeanDefinition.ParameterRequirement(parameter.getType(),
							qualifier == null ? null : qualifier.value()));
				}
				byPhase.computeIfAbsent(phase, key -> new ArrayList<>()).add(
						new BeanDefinition(method, null, method.getName(), method.getReturnType(), params, List.of(),
						                   List.of(), false, false, phase));
			}
		}
		return byPhase;
	}

	private static List<Class<?>> parameterTypes(String beanMethod) throws Exception {
		return definitions().values().stream().flatMap(List::stream).filter(d -> d.name().equals(beanMethod))
				.flatMap(d -> d.parameterRequirements().stream()).map(BeanDefinition.ParameterRequirement::type)
				.collect(Collectors.toList());
	}

	@Test
	@DisplayName("the new sentenceService/paperworkView parameters are in the graph being checked")
	void newParametersAreDeclared() throws Exception {
		List<Class<?>> sentence = parameterTypes("sentenceService");
		assertTrue(sentence.containsAll(Arrays.asList(TransitService.class, BreakFreeService.class,
		                                              JailMessages.class)), "sentenceService params: " + sentence);
		List<Class<?>> paperwork = parameterTypes("paperworkView");
		assertTrue(paperwork.containsAll(Arrays.asList(JailMessages.class, JailVolumes.class)),
		           "paperworkView params: " + paperwork);
	}

	@Test
	@DisplayName("BeanGraph.topologicalSort finds no cycle over the module's configurations")
	void noCycle() throws Exception {
		Map<Phase, List<BeanDefinition>> byPhase = definitions();
		assertTrue(byPhase.values().stream().mapToInt(List::size).sum() > 100, "scan found the module beans");
		for (Map.Entry<Phase, List<BeanDefinition>> entry : byPhase.entrySet()) {
			assertDoesNotThrow(() -> BeanGraph.topologicalSort(entry.getValue()),
			                   "bean cycle in phase " + entry.getKey());
		}
	}
}
