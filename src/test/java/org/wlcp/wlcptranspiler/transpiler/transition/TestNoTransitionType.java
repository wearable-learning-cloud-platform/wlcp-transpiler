package org.wlcp.wlcptranspiler.transpiler.transition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.wlcp.wlcptranspiler.transpiler.Games.GAME_WIDE;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.wlcp.wlcptranspiler.dto.GameDto;
import org.wlcp.wlcptranspiler.dto.GameDto.Connection;
import org.wlcp.wlcptranspiler.dto.GameDto.OutputState;
import org.wlcp.wlcptranspiler.dto.GameDto.Transition;
import org.wlcp.wlcptranspiler.transpiler.Games;
import org.wlcp.wlcptranspiler.transpiler.helper.TranspilerHelpers;

/** Who has the game ended for them because nothing leads on. */
public class TestNoTransitionType {

	private final List<OutputState> states = List.of(Games.output("a"), Games.output("b"));
	private final GameDto game = Games.game(2, 2, Games.start(), states.get(0), states.get(1));

	/** The scopes that code is written for, in a game with two teams of two. */
	private Set<String> endedScopes(Transition... transitions) {
		Map<Connection, Transition> leaving = Games.leaving(states, transitions);
		Set<String> ended = new LinkedHashSet<>();
		for(String scope : TranspilerHelpers.GenerateScope(2, 2)) {
			if(!new NoTransitionType().GenerateTranstion(scope, leaving, states, game).isEmpty()) {
				ended.add(scope);
			}
		}
		return ended;
	}

	@Test
	public void testCode() {
		Map<Connection, Transition> leaving = Games.leaving(states, Games.buttons("Team 1 Player 1", "1"));
		String end = "         this.playerVM.NoTransition();\n         this.state = -1;\n      }\n";

		assertEquals("      if(this.team == 2) {\n" + end, new NoTransitionType().GenerateTranstion("Team 2", leaving, states, game));
		assertEquals("      if(this.team == 1 && this.player == 2) {\n" + end, new NoTransitionType().GenerateTranstion("Team 1 Player 2", leaving, states, game));
		assertEquals("      this.playerVM.NoTransition();\n      this.state = -1;\n",
				new NoTransitionType().GenerateTranstion(GAME_WIDE, TranspilerHelpers.createEmptyTransition(), states, game));
	}

	@Test
	public void testNothingSetEndsTheGameForAll() {
		assertEquals(Set.of(GAME_WIDE), endedScopes(Games.transition()));
	}

	@Test
	public void testGameWideInputEndsItForNoOne() {
		assertEquals(Set.of(), endedScopes(Games.buttons(GAME_WIDE, "1")));
		assertEquals(Set.of(), endedScopes(Games.transition(), Games.timer(GAME_WIDE, 1)));
	}

	@Test
	public void testTeamInputEndsItForOtherTeams() {
		assertEquals(Set.of("Team 2"), endedScopes(Games.buttons("Team 1", "1")));
		assertEquals(Set.of(), endedScopes(Games.buttons("Team 1", "1"), Games.buttons("Team 2", "1")));
	}

	@Test
	public void testPlayerInputEndsItForEveryoneElse() {
		assertEquals(Set.of("Team 2", "Team 1 Player 2"), endedScopes(Games.buttons("Team 1 Player 1", "1")));
		assertEquals(Set.of("Team 2"), endedScopes(Games.buttons("Team 1 Player 1", "1"), Games.timer("Team 1 Player 2", 1)));
	}
}
