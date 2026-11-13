package org.luckyraven.gangland.copsncrooks.config;

import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleasePipeline;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleaseReason;
import org.luckyraven.gangland.copsncrooks.detainment.transit.TransitService;
import org.luckyraven.gangland.copsncrooks.detainment.transport.TransportAlerts;
import org.luckyraven.gangland.copsncrooks.detainment.transport.TransportMessages;
import org.luckyraven.gangland.copsncrooks.detainment.transport.TransportService;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.keystone.bean.Bean;
import org.luckyraven.keystone.bean.Configuration;
import org.luckyraven.keystone.bean.Phase;
import org.luckyraven.keystone.bean.PostConstruct;
import org.luckyraven.gangland.copsncrooks.detainment.rescue.RescueService;
import org.luckyraven.keystone.bean.autowire.DependencyContainer;
import org.mockito.ArgumentCaptor;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 0.22.0 lane transport: what {@link TransportModuleConfig} produces and wires. */
@DisplayName("TransportModuleConfig - the transport beans and their hooks")
class TransportModuleConfigTest {

	@Test
	@DisplayName("it stays a @Configuration(phase = CONFIG) (the fnd skeleton registration pins that)")
	void stillAConfigPhaseConfiguration() {
		Configuration annotation = TransportModuleConfig.class.getAnnotation(Configuration.class);

		assertNotNull(annotation);
		assertEquals(Phase.CONFIG, annotation.phase());
	}

	@Test
	@DisplayName("it produces the messages, the alerts and the service as beans; the transit bean is not one of them")
	void producesTheTransportBeans() {
		Set<Class<?>> produced = Arrays.stream(TransportModuleConfig.class.getDeclaredMethods())
		                               .filter(method -> method.isAnnotationPresent(Bean.class))
		                               .map(Method::getReturnType).collect(Collectors.toSet());

		assertEquals(Set.of(TransportMessages.class, TransportAlerts.class, TransportService.class), produced);
	}

	@Test
	@DisplayName("the service bean's exits are commit = transit.commitNow, release = the release pipeline, hand-back = transit.resumeOnJoin")
	void serviceBeanExitsAreWiredToTransitAndThePipeline() throws ReflectiveOperationException {
		Method factory = Arrays.stream(TransportModuleConfig.class.getDeclaredMethods())
		                       .filter(method -> method.isAnnotationPresent(Bean.class))
		                       .filter(method -> method.getReturnType() == TransportService.class).findFirst()
		                       .orElse(null);
		assertNotNull(factory, "no @Bean method producing the TransportService");
		factory.setAccessible(true);

		TransitService  transit  = mock(TransitService.class);
		ReleasePipeline pipeline = mock(ReleasePipeline.class);
		Object[]        args     = new Object[factory.getParameterCount()];
		for (int i = 0; i < args.length; i++) {
			Class<?> type = factory.getParameterTypes()[i];
			args[i] = type == TransitService.class ? transit : type == ReleasePipeline.class ? pipeline : mock(type);
		}

		TransportService service = (TransportService) factory.invoke(
				new TransportModuleConfig(mock(JavaPlugin.class), mock(DependencyContainer.class)), args);

		Field exitsField = Arrays.stream(TransportService.class.getDeclaredFields())
		                         .filter(field -> field.getType() == TransportService.Exits.class).findFirst()
		                         .orElse(null);
		assertNotNull(exitsField, "the service keeps no Exits");
		exitsField.setAccessible(true);
		TransportService.Exits exits = (TransportService.Exits) exitsField.get(service);
		Player player = mock(Player.class);

		exits.commit().accept(player);
		exits.release().accept(player, ReleaseReason.RESCUED);
		exits.handBack().accept(player);

		verify(transit).commitNow(player);
		verify(pipeline).release(player, ReleaseReason.RESCUED);
		verify(transit).resumeOnJoin(player);
	}

	@Test
	@DisplayName("installTransport is a @PostConstruct and hands the service to transit and the leg resolver to the cops")
	void installTransportWiresHooks() {
		Method install = Arrays.stream(TransportModuleConfig.class.getDeclaredMethods())
		                       .filter(method -> method.isAnnotationPresent(PostConstruct.class)).findFirst()
		                       .orElse(null);
		assertNotNull(install, "no @PostConstruct method");

		DependencyContainer container = mock(DependencyContainer.class);
		CopManager          cops      = mock(CopManager.class);
		TransitService      transit   = mock(TransitService.class);
		TransportService    service   = mock(TransportService.class);
		when(container.getInstance(CopManager.class)).thenReturn(cops);
		when(container.getInstance(TransitService.class)).thenReturn(transit);
		when(container.getInstance(TransportService.class)).thenReturn(service);

		new TransportModuleConfig(mock(JavaPlugin.class), container).installTransport();

		verify(transit).setTransport(service);
		@SuppressWarnings("unchecked") ArgumentCaptor<Function<Entity, CopNpc>> resolver =
				ArgumentCaptor.forClass(Function.class);
		verify(cops).addCopResolver(resolver.capture());
		Entity body = mock(Entity.class);
		CopNpc cop  = mock(CopNpc.class);
		when(service.legCopOf(body)).thenReturn(cop);
		assertSame(cop, resolver.getValue().apply(body), "the resolver is the service's legCopOf");
		verify(service).legCopOf(any());
	}

	@Test
	@DisplayName("installTransport hands the group lookup and the attacker-release hook over (M16)")
	void installTransportWiresGroupLookupAndRelease() {
		DependencyContainer container = mock(DependencyContainer.class);
		CopManager          cops      = mock(CopManager.class);
		TransportService    service   = mock(TransportService.class);
		when(container.getInstance(CopManager.class)).thenReturn(cops);
		when(container.getInstance(TransitService.class)).thenReturn(mock(TransitService.class));
		when(container.getInstance(TransportService.class)).thenReturn(service);

		new TransportModuleConfig(mock(JavaPlugin.class), container).installTransport();

		verify(service).setGroupLookup(any());
		verify(cops).addCopAttackerReleaseHook(any());
	}

	@Test
	@DisplayName("the service bean gives the rescue service an end hook (M16)")
	void serviceBeanWiresRescueTransportEnd() throws ReflectiveOperationException {
		Method factory = Arrays.stream(TransportModuleConfig.class.getDeclaredMethods())
		                       .filter(method -> method.isAnnotationPresent(Bean.class))
		                       .filter(method -> method.getReturnType() == TransportService.class).findFirst()
		                       .orElse(null);
		assertNotNull(factory, "no @Bean method producing the TransportService");
		factory.setAccessible(true);
		RescueService rescue = mock(RescueService.class);
		Object[]      args   = new Object[factory.getParameterCount()];
		for (int i = 0; i < args.length; i++) {
			Class<?> type = factory.getParameterTypes()[i];
			args[i] = type == RescueService.class ? rescue : mock(type);
		}

		factory.invoke(new TransportModuleConfig(mock(JavaPlugin.class), mock(DependencyContainer.class)), args);

		verify(rescue).setTransportEnd(any());
	}
}
