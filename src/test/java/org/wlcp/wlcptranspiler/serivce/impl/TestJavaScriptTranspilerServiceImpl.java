package org.wlcp.wlcptranspiler.serivce.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.wlcp.wlcptranspiler.transpiler.Games.GAME_WIDE;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.wlcp.wlcptranspiler.dto.GameDto;
import org.wlcp.wlcptranspiler.dto.GameDto.OutputState;
import org.wlcp.wlcptranspiler.dto.GameDto.StartState;
import org.wlcp.wlcptranspiler.transpiler.FakePlayerVM;
import org.wlcp.wlcptranspiler.transpiler.Games;

public class TestJavaScriptTranspilerServiceImpl {

	private final JavaScriptTranspilerServiceImpl service = new JavaScriptTranspilerServiceImpl();

	/** Start, then A, then a button leads to B, where the game ends. */
	private static GameDto game() {
		StartState start = Games.start(Games.variable("score", "NUMBER", "1"));
		OutputState a = Games.text("a", GAME_WIDE, "Score $eval(score)");
		OutputState b = Games.text("b", GAME_WIDE, "Bye");
		//The start state doesn't have to come first
		GameDto game = Games.game(1, 1, a, start, b);
		Games.connect(game, start, a, null);
		Games.connect(game, a, b, Games.buttons(GAME_WIDE, "1"));
		return game;
	}

	@Test
	public void testStepsAreInOrder() {
		String script = service.transpile(game());

		int last = -1;
		for(String part : List.of("var states = {", "var FSMGame = {", "   score : 1,", "   start : function()", "   stateMachine : function(state)", "   START_STATE_0 : function()", "var SetGameVariables =")) {
			int index = script.indexOf(part);
			assertTrue(index > last, part);
			last = index;
		}
	}

	@Test
	public void testGameRunsToTheEnd() throws Exception {
		FakePlayerVM vm = new FakePlayerVM(service.transpile(game()), 1, 1, states -> states[0]);
		vm.eval("FSMGame.start()");

		assertEquals(List.of("DisplayText Score 1", "SingleButtonPress [1=2] [Red, Green, Blue, Black]", "DisplayText Bye", "NoTransition"), vm.calls);
		assertEquals(false, vm.eval("FSMGame.running"));
		assertEquals(2, ((Number) vm.eval("FSMGame.oldState")).intValue());
	}

	@Test
	public void testNothingIsKeptBetweenGames() {
		String first = service.transpile(game());
		service.transpile(Games.game(1, 1, Games.start()));

		assertEquals(first, service.transpile(game()));
	}
}
