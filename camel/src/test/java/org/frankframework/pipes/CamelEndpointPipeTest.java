package org.frankframework.pipes;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.Serializable;
import java.util.HashMap;

import org.apache.camel.Exchange;
import org.apache.camel.Processor;
import org.apache.camel.builder.RouteBuilder;
import org.apache.camel.spring.SpringCamelContext;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.Test;

import lombok.Getter;

import org.frankframework.CamelUtils;
import org.frankframework.core.PipeLineSession;
import org.frankframework.parameters.Parameter;
import org.frankframework.stream.Message;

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

	static class TestProcessor implements Processor {
		@Getter
		private int count = 0;

		public void process(@NonNull Exchange exchange) throws Exception {
			count++;
		}
	};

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
		var processor = new TestProcessor();
		RouteBuilder routeBuilder = createRouteBuilder(processor);
		SpringCamelContext camelContext = setupCamelContext(routeBuilder);

		camelContext.start();
		CamelUtils.startRoutes(camelContext, routeBuilder);

		pipe.setEndpointUri("direct:test");
		pipe.configure();
		pipe.start();

		session.put(PipeLineSession.MESSAGE_ID_KEY, "1");

		doPipe(Message.nullMessage());

		assertEquals(1, processor.getCount());
	}

	@Test
	public void testParamsBecomeSessionKeys() throws Exception {
		var processor = new TestProcessor();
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

		String result = ((Message)((HashMap<String, Serializable>)session.get("camel")).get("name")).getValueAsType();

		assertEquals("VALUE", result);
	}
}
