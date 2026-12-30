package org.wlcp.wlcptranspiler.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.wlcp.wlcptranspiler.transpiler.Games.GAME_WIDE;

import org.junit.jupiter.api.Test;
import org.wlcp.wlcptranspiler.dto.GameDto.OutputState;
import org.wlcp.wlcptranspiler.dto.GameDto.StartState;
import org.wlcp.wlcptranspiler.dto.GameDto.Transition;
import org.wlcp.wlcptranspiler.serivce.impl.JavaScriptTranspilerServiceImpl;
import org.wlcp.wlcptranspiler.transpiler.Games;

import com.fasterxml.jackson.databind.ObjectMapper;

/** Old editor games go through JSON, where states and connections refer to each other by id. */
public class TestGameDto {

	@Test
	public void testJsonKeepsTheWholeGame() throws Exception {
		StartState start = Games.start(Games.variable("score", "NUMBER", "1"));
		OutputState a = Games.text("a", GAME_WIDE, "A");
		a.pictureOutputs.put(GAME_WIDE, Games.picture("p", 50));
		a.soundOutputs.put(GAME_WIDE, Games.sound("s"));
		a.videoOutputs.put(GAME_WIDE, Games.video("v"));
		a.globalVariables.put(GAME_WIDE, Games.changes(Games.change("score", "+=", "1")));
		OutputState b = Games.text("b", GAME_WIDE, "B");
		GameDto game = Games.game(4, 2, start, a, b);
		Games.connect(game, start, a, null);
		Transition transition = Games.buttons("Team 1", "1");
		transition.sequenceButtonPresses.putAll(Games.sequences("Team 2", "12").sequenceButtonPresses);
		transition.keyboardInputs.putAll(Games.keyboard("Team 3", "x").keyboardInputs);
		transition.photoChecks.putAll(Games.photo("Team 4 Player 1", "m", "c", 0.5).photoChecks);
		transition.randoms.putAll(Games.random("Team 4 Player 2", true, 0.5).randoms);
		transition.timerDurations.putAll(Games.timer("Team 1", 5).timerDurations);
		transition.globalVariables.putAll(Games.conditions("Team 1", Games.condition("score", ">", "1", "")).globalVariables);
		Games.connect(game, a, b, transition);

		ObjectMapper mapper = new ObjectMapper();
		GameDto read = mapper.readValue(mapper.writeValueAsString(game), GameDto.class);

		assertInstanceOf(StartState.class, read.states.get(0));
		assertInstanceOf(OutputState.class, read.states.get(1));
		//The transpiler finds states by reference
		assertSame(read.states.get(1), read.connections.get(0).connectionTo);
		assertSame(read.connections.get(1), read.transitions.get(0).connection);
		JavaScriptTranspilerServiceImpl service = new JavaScriptTranspilerServiceImpl();
		assertEquals(service.transpile(game), service.transpile(read));
	}
}
