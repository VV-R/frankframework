package org.frankframework.pipes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.io.Serializable;
import java.util.HashMap;

import org.apache.camel.Exchange;
import org.apache.camel.Processor;
import org.apache.camel.builder.RouteBuilder;
import org.apache.camel.spring.SpringCamelContext;
import org.junit.jupiter.api.Test;

import org.frankframework.CamelUtils;
import org.frankframework.core.PipeLineSession;
import org.frankframework.parameters.Parameter;
import org.frankframework.stream.Message;

import org.mockito.ArgumentCaptor;

public class CamelEndpointPipeTest extends PipeTestBase<CamelEndpointPipe> {

	@Override
	public CamelEndpointPipe createPipe() {
		return new CamelEndpointPipe();
	}

	private SpringCamelContext createCamelContext() {

		return CamelUtils.createCamelContext(adapter);
	}

	private SpringCamelContext setupCamelContext(RouteBuilder routeBuilder) throws Exception {
		SpringCamelContext camelContext = CamelUtils.createCamelContext(adapter);
		camelContext.addRoutes(routeBuilder);

		return camelContext;
	}

	private RouteBuilder createRouteBuilder(Processor processor) {
		return new RouteBuilder() {
			@Override
			public void configure() throws Exception {
			from("direct:test")
				.process(processor);
			}
		};
	}

	@Test
	public void testCallsEndpoint() throws Exception {
		var processor = mock(Processor.class);
		ArgumentCaptor<Exchange> argumentCaptor = ArgumentCaptor.forClass(Exchange.class);
		RouteBuilder routeBuilder = createRouteBuilder(processor);
		SpringCamelContext camelContext = setupCamelContext(routeBuilder);

		camelContext.start();
		CamelUtils.startRoutes(camelContext, routeBuilder);

		pipe.setEndpointUri("direct:test");
		pipe.configure();
		pipe.start();

		final String messageId = "1";

		session.put(PipeLineSession.MESSAGE_ID_KEY, messageId);

		final String inputBody = "INPUT";

		doPipe(Message.asMessage(inputBody));

		verify(processor, times(1)).process(argumentCaptor.capture());
		assertEquals(inputBody, argumentCaptor.getValue().getMessage().getBody());
		assertEquals(messageId, argumentCaptor.getValue().getExchangeId());
	}

	@Test
	public void testParamsBecomeSessionKeys() throws Exception {
		var processor = mock(Processor.class);

		RouteBuilder routeBuilder = createRouteBuilder(processor);
		SpringCamelContext camelContext = setupCamelContext(routeBuilder);

		camelContext.start();
		CamelUtils.startRoutes(camelContext, routeBuilder);

		pipe.setEndpointUri("direct:test");
		var param = new Parameter("name", "VALUE");
		pipe.addParameter(param);
		pipe.configure();
		pipe.start();

		session.put(PipeLineSession.MESSAGE_ID_KEY, "1");

		var message = Message.nullMessage();

		pipe.doPipe(message, session);

		String result = ((Message)(session.get("camel.name"))).getValueAsType();

		assertEquals("VALUE", result);
	}
}
