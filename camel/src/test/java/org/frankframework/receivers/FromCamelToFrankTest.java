package org.frankframework.receivers;

import org.apache.camel.ExchangePattern;
import org.apache.camel.ProducerTemplate;
import org.apache.camel.builder.RouteBuilder;
import org.apache.camel.spring.SpringCamelContext;

import org.frankframework.CamelUtils;
import org.frankframework.configuration.ConfigurationException;
import org.frankframework.core.Adapter;
import org.frankframework.core.PipeLine;
import org.frankframework.core.PipeLineSession;
import org.frankframework.listeners.CamelListener;
import org.frankframework.stream.Message;
import org.frankframework.testutil.TestConfiguration;
import org.frankframework.util.CloseUtils;

import org.frankframework.util.SpringUtils;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Duration;
import java.util.HashMap;
import java.util.concurrent.TimeUnit;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;

public class FromCamelToFrankTest {
	TestConfiguration configuration;
	Adapter adapter;
	Receiver<Message> receiver;
	CamelListener listener;
	Message message;
	PipeLineSession session;

	@BeforeEach
	public void setup() throws ConfigurationException {
		configuration = new TestConfiguration(false);
		adapter = configuration.createBean();
		adapter.setName("CamelListenerTestAdapter");
		Receiver<Message> stupidMockitoReifiedReceiver = SpringUtils.createBean(adapter);
		receiver = spy(stupidMockitoReifiedReceiver);
		adapter.addReceiver(receiver);
		adapter.setPipeLine(mock(PipeLine.class));
		listener = SpringUtils.createBean(adapter);
		listener.setName("test");
		receiver.setListener(listener);
		adapter.configure();

		message = new Message("stuff");
		session = new PipeLineSession();
		session.put(PipeLineSession.CORRELATION_ID_KEY, "cid");
		session.put(PipeLineSession.MESSAGE_ID_KEY, "mid");
	}

	@Test
	public void hitsReceiver() throws Exception {
		SpringCamelContext camelContext = CamelUtils.createCamelContext(adapter);

		var routeBuilder = new RouteBuilder() {
			@Override
			public void configure() throws Exception {
				from("direct:in")
						.to("frank:test");
			}
		};

		camelContext.addRoutes(routeBuilder);

		ProducerTemplate producerTemplate = camelContext.createProducerTemplate();

		doReturn(message).when(receiver).processRawMessage(any(), any(PipeLineSession.class), anyBoolean());

		adapter.start();
		waitForAdapter();
		camelContext.start();
		CamelUtils.startRoutes(camelContext, routeBuilder);

		Object result = producerTemplate.sendBody("direct:in", ExchangePattern.InOut, "hello!");
		assertEquals("stuff", result);
	}

	@Test
	public void copiesExchangeVariablesToSessionKey() throws Exception {
		SpringCamelContext camelContext = CamelUtils.createCamelContext(adapter);

		var routeBuilder = new RouteBuilder() {
			@Override
			public void configure() throws Exception {
			from("direct:in")
				.setVariable("frank-abc", constant("VALUE"))
				.to("frank:test");
			}
		};

		camelContext.addRoutes(routeBuilder);

		ProducerTemplate producerTemplate = camelContext.createProducerTemplate();

		ArgumentCaptor<PipeLineSession> pipeLineSessionCaptor = ArgumentCaptor.forClass(PipeLineSession.class);
		doReturn(message).when(receiver).processRawMessage(any(), pipeLineSessionCaptor.capture(), anyBoolean());

		adapter.start();
		waitForAdapter();
		camelContext.start();
		CamelUtils.startRoutes(camelContext, routeBuilder);
		producerTemplate.sendBody("direct:in", ExchangePattern.InOut, "hello!");

		assertEquals(
			"VALUE",
			((HashMap)(pipeLineSessionCaptor.getValue().get("camel"))).get("abc")
		);
	}

	@AfterEach
	public void tearDown() {
		CloseUtils.closeSilently(session, configuration);
		if (listener != null) listener.stop();
	}

	private void waitForAdapter() {
		await().pollInterval(5, TimeUnit.SECONDS)
			.atMost(Duration.ofSeconds(90))
			.until(adapter::isRunning);
	}
}
