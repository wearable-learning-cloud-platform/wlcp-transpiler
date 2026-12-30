package org.wlcp.wlcptranspiler.transpiler.steps;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.wlcp.wlcptranspiler.transpiler.Games.GAME_WIDE;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.wlcp.wlcptranspiler.dto.GameDto;
import org.wlcp.wlcptranspiler.dto.GameDto.OutputState;
import org.wlcp.wlcptranspiler.dto.GameDto.StartState;
import org.wlcp.wlcptranspiler.serivce.impl.JavaScriptTranspilerServiceImpl;
import org.wlcp.wlcptranspiler.transpiler.FakePlayerVM;
import org.wlcp.wlcptranspiler.transpiler.Games;

/** How states lead to each other. */
public class TestGenerateStateMachineFunctionsStep {

	private final StartState start = Games.start();
	private final OutputState a = Games.text("a", GAME_WIDE, "A");
	private final OutputState b = Games.text("b", GAME_WIDE, "B");

	private static String generate(GameDto game, StartState start, OutputState... outputs) {
		return new GenerateStateMachineFunctionsStep(game, start, List.of(outputs), game.connections, game.transitions).PerformStep();
	}

	/** Runs one state for one player and returns the next. */
	private static int next(GameDto game, int team, int player, int state) throws Exception {
		return new FakePlayerVM(new JavaScriptTranspilerServiceImpl().transpile(game), team, player, states -> states[0]).run(state);
	}

	@Test
	public void testDirectConnectionThenEnd() {
		GameDto game = Games.game(1, 1, start, a);
		Games.connect(game, start, a, null);

		//The end is only written once
		assertEquals("""
				   START_STATE_0 : function() {
				      this.state = states.OUTPUT_STATE_1;
				   },

				   OUTPUT_STATE_1 : function() {
				      this.playerVM.DisplayText("A");
				      this.playerVM.NoTransition();
				      this.state = -1;
				   },

				};

				""", generate(game, start, a));
	}

	@Test
	public void testSingleTransition() {
		GameDto game = Games.game(1, 1, start, a, b);
		Games.connect(game, start, a, null);
		Games.connect(game, a, b, Games.timer(GAME_WIDE, 3));

		assertEquals("""
				   START_STATE_0 : function() {
				      this.state = states.OUTPUT_STATE_1;
				   },

				   OUTPUT_STATE_1 : function() {
				      this.playerVM.DisplayText("A");
				      this.playerVM.Delay(3);
				      this.state = states.OUTPUT_STATE_2;
				   },

				   OUTPUT_STATE_2 : function() {
				      this.playerVM.DisplayText("B");
				      this.playerVM.NoTransition();
				      this.state = -1;
				   },

				};

				""", generate(game, start, a, b));
	}

	@Test
	public void testDirectConnectionsFollowTheNextStatesScope() throws Exception {
		OutputState team1 = Games.text("team1", "Team 1", "1");
		OutputState player21 = Games.text("player21", "Team 2 Player 1", "2");
		GameDto game = Games.game(2, 2, start, team1, player21);
		Games.connect(game, start, team1, null);
		Games.connect(game, start, player21, null);

		assertEquals(1, next(game, 1, 1, 0));
		assertEquals(1, next(game, 1, 2, 0));
		assertEquals(2, next(game, 2, 1, 0));
		//In neither state
		assertEquals(-1, next(game, 2, 2, 0));
	}

	@Test
	public void testDirectConnectionToAGameWideState() throws Exception {
		GameDto game = Games.game(1, 1, start, Games.output("empty"), b);
		Games.connect(game, start, game.states.get(1), null);
		Games.connect(game, start, b, null);

		assertEquals(2, next(game, 1, 1, 0));
	}

	@Test
	public void testTransitionsBesideDirectConnections() throws Exception {
		OutputState team2 = Games.text("team2", "Team 2", "2");
		GameDto game = Games.game(2, 1, start, a, b, team2);
		Games.connect(game, start, a, null);
		Games.connect(game, a, b, Games.buttons("Team 1", "1"));
		Games.connect(game, a, team2, null);

		assertEquals(2, next(game, 1, 1, 1));
		assertEquals(3, next(game, 2, 1, 1));
	}

	@Test
	public void testStateCanLoopToItself() throws Exception {
		GameDto game = Games.game(1, 1, start, a, b);
		Games.connect(game, start, a, null);
		Games.connect(game, a, a, Games.timer(GAME_WIDE, 1));

		assertEquals(1, next(game, 1, 1, 1));
	}
}
