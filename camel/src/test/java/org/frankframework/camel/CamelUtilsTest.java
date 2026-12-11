package org.frankframework.camel;

import org.apache.camel.ServiceStatus;
import org.apache.camel.builder.RouteBuilder;
import org.apache.camel.spi.Resource;
import org.apache.camel.spring.SpringCamelContext;

import org.apache.camel.support.DefaultExchange;

import org.frankframework.CamelUtils;

import org.frankframework.core.Adapter;
import org.frankframework.core.PipeLineSession;
import org.frankframework.stream.Message;

import org.frankframework.stream.MessageContext;

import org.junit.jupiter.api.Test;
import org.springframework.context.support.GenericApplicationContext;

import java.io.IOException;
import java.io.InputStream;
import java.io.Serializable;
import java.util.HashMap;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class CamelUtilsTest {
	@Test
	public void testCreateCamelContext() {
		var applicationContext = new GenericApplicationContext();
		applicationContext.refresh();

		SpringCamelContext camelContext1 = CamelUtils.createCamelContext(applicationContext);
		SpringCamelContext camelContext2 = CamelUtils.createCamelContext(applicationContext);

		assertSame(camelContext1, camelContext2);
	}

	@Test
	public void testCreateCamelContextWithAdapter() {
		var adapter = new Adapter();
		adapter.refresh();

		SpringCamelContext camelContext1 = CamelUtils.createCamelContext(adapter);
		SpringCamelContext camelContext2 = CamelUtils.createCamelContext(adapter);

		assertSame(camelContext1, camelContext2);

		assertTrue(camelContext1.isRunning());
	}

	private static RouteBuilder createRouteBuilder() {
		return new RouteBuilder() {
			public void configure() {
				from("direct:in")
					.id("first")
					.to("log:info");

				from("direct:something")
					.id("second")
					.to("direct:abc");
			}
		};
	}

	@Test
	public void testGetRouteIdsFromRouteBuilder() throws Exception {
		RouteBuilder routeBuilder = createRouteBuilder();
		routeBuilder.configure();

		assertEquals(
			List.of("first", "second"),
			CamelUtils.getRouteIdsFromRouteBuilder(routeBuilder).toList()
		);
	}

	private SpringCamelContext createRunningCamelContext(RouteBuilder routeBuilder) throws Exception {
		var applicationContext = new GenericApplicationContext();
		SpringCamelContext camelContext = new SpringCamelContext(applicationContext);
		applicationContext.refresh();

		try {
			camelContext.start();

			camelContext.addRoutes(routeBuilder);

			CamelUtils.startRoutes(camelContext, routeBuilder);
			return camelContext;
		} catch (Exception e) {
			camelContext.stop();
			throw e;
		}
	}

	@Test
	public void testStartRoutes() throws Exception {
		RouteBuilder routeBuilder = createRouteBuilder();

		try (SpringCamelContext camelContext = createRunningCamelContext(routeBuilder)) {
			CamelUtils.getRouteIdsFromRouteBuilder(routeBuilder).forEach((String rId) -> {
				assertEquals(
					ServiceStatus.Started,
					camelContext.getRouteStatus(rId)
				);
			});
		}
	}

	@Test
	public void testStopRoutes() throws Exception {
		RouteBuilder routeBuilder = createRouteBuilder();

		try (SpringCamelContext camelContext = createRunningCamelContext(routeBuilder)) {
			CamelUtils.stopRoutes(camelContext, routeBuilder);
			CamelUtils.getRouteIdsFromRouteBuilder(routeBuilder).forEach((String rId) -> {
				assertEquals(
					ServiceStatus.Stopped,
					camelContext.getRouteStatus(rId)
				);
			});
		}
	}

	@Test
	public void testGetResource() throws Exception {
		Resource resource = CamelUtils.getResource("/test_data");
		InputStream inputStream = resource.getInputStream();
		byte[] array = new byte[inputStream.available()];
		inputStream.read(array);
		var content = new String(array);

		assertEquals("TEST_DATA\n", content);
	}

	@Test
	public void testConvertFrankMessageToCamelMessage() throws IOException {
		final var body = "BODY";

		final var contextKeyValues = new HashMap<String, Serializable>();
		contextKeyValues.put("A", "1");
		contextKeyValues.put("B", "2");
		contextKeyValues.put("C", 3); // intentional

		var frankMsg = new Message(body, new MessageContext(contextKeyValues));

		var camelContext = new SpringCamelContext();
		var camelMsg = new org.apache.camel.support.DefaultMessage(camelContext);

		CamelUtils.convertFrankMessageToCamelMessage(frankMsg, camelMsg);

		assertEquals(body, camelMsg.getBody());
		assertEquals(contextKeyValues, camelMsg.getHeaders());
	}

	@Test
	public void testCopyExchangeVariablesToSession() {
		try (var session = new PipeLineSession()) {
			var camelContext = new SpringCamelContext();
			var exchange = new DefaultExchange(camelContext);

			exchange.setVariable(CamelUtils.SESSION_KEY_VARIABLE_PREFIX + "a", "A");
			exchange.setVariable(CamelUtils.SESSION_KEY_VARIABLE_PREFIX + "b", "B");

			CamelUtils.copyExchangeVariablesToSession(exchange, session);

			var expectedMap = new HashMap<String, Object>();
			expectedMap.put("a", "A");
			expectedMap.put("b", "B");

			assertEquals(expectedMap, session.get("camel"));
		}
	}
}
