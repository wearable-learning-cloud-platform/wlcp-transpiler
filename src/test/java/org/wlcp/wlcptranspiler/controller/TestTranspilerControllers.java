package org.wlcp.wlcptranspiler.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;
import org.wlcp.wlcptranspiler.dto.EditorGameDto;
import org.wlcp.wlcptranspiler.dto.GameDto;
import org.wlcp.wlcptranspiler.feignclient.EditorGameFeignClient;
import org.wlcp.wlcptranspiler.feignclient.GameFeignClient;
import org.wlcp.wlcptranspiler.serivce.impl.JavaScriptTranspilerServiceImpl;

import feign.FeignException;
import feign.Request;
import feign.Response;
import feign.RetryableException;

/** Both controllers on their own. TestTranspilerControllerV2 runs V2 in the whole application. */
@ExtendWith(MockitoExtension.class)
public class TestTranspilerControllers {

	private static final String V1 = "/transpilerController/transpileGame";
	private static final UUID ID = UUID.fromString("7f8f3c1e-52a5-4a6e-9d53-0f0f6f1c2b3a");
	private static final Request REQUEST = Request.create(Request.HttpMethod.GET, "/", Map.of(), Request.Body.empty(), null);

	@Mock
	private GameFeignClient gameClient;
	@Mock
	private EditorGameFeignClient editorGameClient;
	@Mock
	private JavaScriptTranspilerServiceImpl service;
	@InjectMocks
	private TranspilerController v1;
	@InjectMocks
	private TranspilerControllerV2 v2;
	private MockMvc mvc;

	@BeforeEach
	void setUp() {
		ReflectionTestUtils.setField(v1, "jwtToken", "Bearer transpiler");
		mvc = MockMvcBuilders.standaloneSetup(v1).build();
	}

	@Test
	public void testV1Game() throws Exception {
		GameDto game = new GameDto();
		when(gameClient.getGame("My Game", "Bearer transpiler")).thenReturn(game);
		when(service.transpile(game)).thenReturn("script");

		mvc.perform(get(V1).param("gameId", "My Game").param("archivedGame", "false"))
				.andExpect(status().isOk())
				.andExpect(content().contentTypeCompatibleWith("application/javascript"))
				.andExpect(content().string("script"));
		verifyNoMoreInteractions(gameClient);
	}

	@Test
	public void testV1ArchivedGame() throws Exception {
		GameDto game = new GameDto();
		when(gameClient.getArchivedGame("My Game", "Bearer transpiler")).thenReturn(game);
		when(service.transpile(game)).thenReturn("archived script");

		mvc.perform(get(V1).param("gameId", "My Game").param("archivedGame", "true"))
				.andExpect(status().isOk())
				.andExpect(content().string("archived script"));
		verifyNoMoreInteractions(gameClient);
	}

	@Test
	public void testV1NeedsBothParameters() throws Exception {
		mvc.perform(get(V1).param("gameId", "My Game")).andExpect(status().isBadRequest());
		mvc.perform(get(V1).param("archivedGame", "true")).andExpect(status().isBadRequest());
		verifyNoInteractions(gameClient);
	}

	@Test
	public void testV2TranspilesTheConvertedGame() {
		when(editorGameClient.getGame(ID, "Bearer owner"))
				.thenReturn(new EditorGameDto("id", 1, 1, new EditorGameDto.Diagram(List.of(), List.of())));
		when(service.transpile(any())).thenAnswer(call -> "var id = '" + call.<GameDto>getArgument(0).gameId + "';");

		ResponseEntity<String> response = v2.transpile(ID, "Bearer owner");

		assertEquals(200, response.getStatusCode().value());
		assertEquals("var id = 'id';", response.getBody());
	}

	private void assertV2Refuses(String message) throws Exception {
		MockMvcBuilders.standaloneSetup(v2).build()
				.perform(get("/transpilerController/v2/transpileGame").param("gameId", ID.toString()).header("Authorization", "Bearer owner"))
				.andExpect(status().isUnprocessableEntity())
				.andExpect(content().contentTypeCompatibleWith("text/plain"))
				.andExpect(content().string(message));
	}

	@Test
	public void testV2SaysWhatIsWrongWithAGame() throws Exception {
		when(editorGameClient.getGame(ID, "Bearer owner")).thenReturn(new EditorGameDto("id", 1, 1, new EditorGameDto.Diagram(
				List.of(new EditorGameDto.Start("1", List.of(new EditorGameDto.GlobalVariable("é", "number", "abc")))), List.of())));

		assertV2Refuses("The default value of \"é\" has to be a number, not \"abc\"");
		verifyNoInteractions(service);
	}

	@Test
	public void testV2RefusesAScriptThatCannotRun() throws Exception {
		when(editorGameClient.getGame(ID, "Bearer owner"))
				.thenReturn(new EditorGameDto("id", 1, 1, new EditorGameDto.Diagram(List.of(), List.of())));
		when(service.transpile(any())).thenReturn("var = ;");

		assertV2Refuses("The game contains something that can't be run");
	}

	private void assertV2Fails(FeignException failure, int status) {
		when(editorGameClient.getGame(ID, "Bearer owner")).thenThrow(failure);

		ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> v2.transpile(ID, "Bearer owner"));
		assertEquals(status, e.getStatusCode().value());
		assertSame(failure, e.getCause());
		verifyNoInteractions(service);
	}

	@ParameterizedTest
	@CsvSource({ "401, 401", "403, 403", "404, 404", "500, 502", "503, 502" })
	public void testV2ApiErrors(int apiStatus, int status) {
		assertV2Fails(FeignException.errorStatus("getGame", Response.builder().status(apiStatus).request(REQUEST).build()), status);
	}

	@Test
	public void testV2ApiUnreachable() {
		assertV2Fails(new RetryableException(-1, "Connection refused", Request.HttpMethod.GET, (Long) null, REQUEST), 502);
	}
}
