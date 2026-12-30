package org.wlcp.wlcptranspiler.transpiler.steps;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.wlcp.wlcptranspiler.dto.GameDto.OutputState;
import org.wlcp.wlcptranspiler.dto.GameDto.StartState;
import org.wlcp.wlcptranspiler.transpiler.Games;

/** The parts of the script around the state functions. */
public class TestTranspilerSteps {

	private final StartState start = Games.start();
	private final List<OutputState> outputs = List.of(Games.output("a"), Games.output("b"));

	@Test
	public void testStateEnum() {
		assertEquals("""
				var states = {
				   START_STATE_0 : 0,
				   OUTPUT_STATE_1 : 1,
				   OUTPUT_STATE_2 : 2,
				};

				""", new GenerateStateEnumStep(start, outputs).PerformStep());
		assertEquals("var states = {\n   START_STATE_0 : 0,\n};\n\n", new GenerateStateEnumStep(start, List.of()).PerformStep());
	}

	@Test
	public void testNameSpace() {
		assertEquals("""
				var FSMGame = {

				   gameInstanceId : 0,
				   team : 0,
				   player : 0,
				   playerVM : null,

				   running : true,
				   state : states.START_STATE_0,
				   oldState : null,

				""", new GenerateNameSpaceAndVariablesStep(start).PerformStep());
	}

	@Test
	public void testGlobalVariablesQuoteOnlyStrings() {
		StartState variables = Games.start(Games.variable("score", "NUMBER", "5"), Games.variable("done", "BOOLEAN", "true"), Games.variable("word", "STRING", "hi"));

		assertEquals("   score : 5,\n   done : true,\n   word : \"hi\",\n\n", new GenerateGlobalVariablesStep(variables).PerformStep());
		assertEquals("\n", new GenerateGlobalVariablesStep(start).PerformStep());
	}

	@Test
	public void testStartFunction() {
		assertEquals("""
				   start : function() {
				      while(this.running) {
				         if(this.state != -1) {
				            this.oldState = this.state;
				            this.stateMachine(this.state);
				         } else {
				            this.running = false;
				         }
				      }
				   },

				""", new GenerateStartFunctionStep().PerformStep());
	}

	@Test
	public void testStateMachine() {
		assertEquals("""
				   stateMachine : function(state) {
				      switch(state) {
				         case states.START_STATE_0:
				            this.START_STATE_0();
				            break;
				         case states.OUTPUT_STATE_1:
				            this.OUTPUT_STATE_1();
				            break;
				         case states.OUTPUT_STATE_2:
				            this.OUTPUT_STATE_2();
				            break;
				      }
				   },

				""", new GenerateStateMachineStep(start, outputs).PerformStep());
	}

	@Test
	public void testSetGameVariables() {
		assertEquals("""
				var SetGameVariables = function(gameInstanceId, team, player, playerVM) {
				   FSMGame.gameInstanceId = gameInstanceId;
				   FSMGame.team = team;
				   FSMGame.player = player;
				   FSMGame.playerVM = playerVM;
				}

				""", new GenerateSetGameVariablesStep().PerformStep());
	}
}
