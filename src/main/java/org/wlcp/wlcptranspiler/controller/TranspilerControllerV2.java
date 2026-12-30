package org.wlcp.wlcptranspiler.controller;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.wlcp.wlcptranspiler.dto.EditorGameDto;
import org.wlcp.wlcptranspiler.feignclient.EditorGameFeignClient;
import org.wlcp.wlcptranspiler.service.TranspilerService;
import org.wlcp.wlcptranspiler.transpiler.helper.EditorGameConverter;
import org.wlcp.wlcptranspiler.transpiler.helper.InvalidGameException;
import org.wlcp.wlcptranspiler.transpiler.helper.VariableExpressions;

import feign.FeignException;

/** Transpiles games made in the new editor. */
@Controller
@RequestMapping("/transpilerController/v2")
public class TranspilerControllerV2 {

	@Autowired
	private EditorGameFeignClient editorGameFeignClient;

	@Autowired
	private TranspilerService transpilerService;

	/** The caller's token is passed on to wlcp-api, which only returns the caller's own games. */
	@GetMapping(value="/transpileGame", produces="application/javascript")
	public ResponseEntity<String> transpile(@RequestParam("gameId") UUID gameId, @RequestHeader("Authorization") String bearerToken) {
		EditorGameDto game;
		try {
			game = editorGameFeignClient.getGame(gameId, bearerToken);
		} catch (FeignException.FeignClientException e) {
			// For example 404 when the game doesn't exist or isn't the caller's
			throw new ResponseStatusException(HttpStatus.valueOf(e.status()), "wlcp-api refused the request for the game", e);
		} catch (FeignException e) {
			throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "The game couldn't be read from wlcp-api", e);
		}
		String script = transpilerService.transpile(EditorGameConverter.convert(game));
		if(!VariableExpressions.isValidScript(script)) {
			throw new InvalidGameException("The game contains something that can't be run");
		}
		return ResponseEntity.ok(script);
	}

	/** The body says what the author has to change. */
	@ExceptionHandler(InvalidGameException.class)
	public ResponseEntity<String> invalidGame(InvalidGameException e) {
		return ResponseEntity.unprocessableEntity().contentType(new MediaType(MediaType.TEXT_PLAIN, StandardCharsets.UTF_8)).body(e.getMessage());
	}
}
