package org.wlcp.wlcptranspiler.controller;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import com.sun.net.httpserver.HttpServer;

/** Calls the endpoint with a stand-in for wlcp-api, which has one game with one owner. */
@SpringBootTest(properties = "eureka.client.enabled=false")
@AutoConfigureMockMvc
public class TestTranspilerControllerV2 {

	private static final String URL = "/transpilerController/v2/transpileGame";
	private static final String GAME_ID = "7f8f3c1e-52a5-4a6e-9d53-0f0f6f1c2b3a";
	private static final String BROKEN_ID = "00000000-0000-0000-0000-000000000001";
	private static final String GAME = """
			{ "id": "%s", "name": "Game", "teamCount": 1, "playerCount": 1, "version": 0, "createdAt": "2026-01-01T00:00:00Z",
			  "diagram": { "states": [
			    { "kind": "start", "id": "1", "label": "Start", "position": { "x": 0.0, "y": 0.0 }, "required": true, "globalVariables": [] },
			    { "kind": "output", "id": "2", "label": "Output", "position": { "x": 0.0, "y": 9.0 }, "required": true,
			      "outputs": { "game": { "displayText": "Hello" } } } ],
			  "connections": [ { "id": "e1-2", "source": "1", "target": "2", "required": true, "transition": null } ] } }
			""".formatted(GAME_ID);

	private static HttpServer api;

	@Autowired
	private MockMvc mvc;

	@DynamicPropertySource
	static void startApi(DynamicPropertyRegistry registry) throws IOException {
		api = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
		api.createContext("/", exchange -> {
			boolean owner = "Bearer owner".equals(exchange.getRequestHeaders().getFirst("Authorization"));
			String path = exchange.getRequestURI().getPath();
			int status = path.endsWith(BROKEN_ID) ? 500 : owner && path.equals("/api/v2/games/" + GAME_ID) ? 200 : 404;
			byte[] body = (status == 200 ? GAME : "{}").getBytes(StandardCharsets.UTF_8);
			exchange.getResponseHeaders().add("Content-Type", "application/json");
			exchange.sendResponseHeaders(status, body.length);
			exchange.getResponseBody().write(body);
			exchange.close();
		});
		api.start();
		registry.add("wlcp-api-url", () -> "http://127.0.0.1:" + api.getAddress().getPort());
	}

	@AfterAll
	static void stopApi() {
		api.stop(0);
	}

	@Test
	public void testTranspilesTheCallersGame() throws Exception {
		mvc.perform(get(URL).param("gameId", GAME_ID).header("Authorization", "Bearer owner"))
				.andExpect(status().isOk())
				.andExpect(content().contentTypeCompatibleWith("application/javascript"))
				.andExpect(content().string(containsString("this.playerVM.DisplayText(\"Hello\");")));
	}

	@Test
	public void testGameOfSomeoneElseIsNotFound() throws Exception {
		mvc.perform(get(URL).param("gameId", GAME_ID).header("Authorization", "Bearer other")).andExpect(status().isNotFound());
	}

	@Test
	public void testApiFailureIsBadGateway() throws Exception {
		mvc.perform(get(URL).param("gameId", BROKEN_ID).header("Authorization", "Bearer owner")).andExpect(status().isBadGateway());
	}

	@Test
	public void testBadRequests() throws Exception {
		mvc.perform(get(URL).param("gameId", GAME_ID)).andExpect(status().isBadRequest());
		mvc.perform(get(URL).param("gameId", "My Game").header("Authorization", "Bearer owner")).andExpect(status().isBadRequest());
	}
}
