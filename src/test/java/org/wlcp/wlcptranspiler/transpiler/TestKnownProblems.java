package org.wlcp.wlcptranspiler.transpiler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.wlcp.wlcptranspiler.transpiler.Games.GAME_WIDE;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.wlcp.wlcptranspiler.dto.GameDto;
import org.wlcp.wlcptranspiler.dto.GameDto.GlobalVariable;
import org.wlcp.wlcptranspiler.dto.GameDto.OutputState;
import org.wlcp.wlcptranspiler.dto.GameDto.StartState;
import org.wlcp.wlcptranspiler.serivce.impl.JavaScriptTranspilerServiceImpl;

/** What should happen where it doesn't yet. Enable each test when fixing its problem. */
public class TestKnownProblems {

	private static FakePlayerVM player(GameDto game) throws Exception {
		return new FakePlayerVM(new JavaScriptTranspilerServiceImpl().transpile(game), 1, 1, states -> states[0]);
	}

	/** Runs a state that makes one change, and returns the variable after it. */
	private static Object change(GlobalVariable variable, String operator, String value) throws Exception {
		OutputState a = Games.output("a");
		a.globalVariables.put(GAME_WIDE, Games.changes(Games.change(variable.name, operator, value)));
		FakePlayerVM vm = player(Games.game(1, 1, Games.start(variable), a));
		vm.run(1);
		return vm.eval("FSMGame." + variable.name);
	}

	@Test
	@Disabled("TODO.md item 10: NoTransitionType looks for \"Team 1\" with contains, which also finds Team 10")
	public void testTeam10sPlayersDoNotAffectTeam1() throws Exception {
		StartState start = Games.start();
		OutputState a = Games.text("a", GAME_WIDE, "A");
		OutputState b = Games.text("b", GAME_WIDE, "B");
		GameDto game = Games.game(10, 1, start, a, b);
		Games.connect(game, start, a, null);
		Games.connect(game, a, b, Games.buttons("Team 1", "1"));
		Games.connect(game, a, a, Games.buttons("Team 10 Player 1", "1"));

		assertEquals(2, player(game).run(1));
	}

	@Test
	@Disabled("TODO.md item 1: Nashorn can't parse **=")
	public void testExponentOperator() throws Exception {
		assertEquals(9, ((Number) change(Games.variable("score", "NUMBER", "3"), "**=", "2")).intValue());
	}

	@Test
	@Disabled("TODO.md item 6: variable names are replaced inside quoted text")
	public void testVariableNameInQuotedText() throws Exception {
		assertEquals("my word", change(Games.variable("word", "STRING", ""), "=", "'my word'"));
	}
}
