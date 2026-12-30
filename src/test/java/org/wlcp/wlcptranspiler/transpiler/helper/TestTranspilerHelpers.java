package org.wlcp.wlcptranspiler.transpiler.helper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.wlcp.wlcptranspiler.transpiler.Games.GAME_WIDE;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.wlcp.wlcptranspiler.dto.GameDto.Connection;
import org.wlcp.wlcptranspiler.dto.GameDto.OutputState;
import org.wlcp.wlcptranspiler.dto.GameDto.StartState;
import org.wlcp.wlcptranspiler.dto.GameDto.Transition;
import org.wlcp.wlcptranspiler.transpiler.Games;

public class TestTranspilerHelpers {

	private final StartState start = Games.start();
	private final OutputState a = Games.output("a");
	private final OutputState b = Games.output("b");

	@Test
	public void testGetFromConnections() {
		Connection startToA = Games.connection(start, a);
		Connection startToB = Games.connection(start, b);
		Connection aToB = Games.connection(a, b);
		List<Connection> connections = List.of(startToA, aToB, startToB);

		assertEquals(List.of(startToA, startToB), TranspilerHelpers.GetFromConnections(connections, start));
		assertEquals(List.of(aToB), TranspilerHelpers.GetFromConnections(connections, a));
		assertEquals(List.of(), TranspilerHelpers.GetFromConnections(connections, b));
	}

	@Test
	public void testGetConnectionTransition() {
		Connection startToA = Games.connection(start, a);
		Connection aToB = Games.connection(a, b);
		Transition other = Games.transition();
		other.connection = startToA;
		Transition transition = Games.transition();
		transition.connection = aToB;

		assertSame(transition, TranspilerHelpers.GetConnectionTransition(List.of(other, transition), aToB));
		assertNull(TranspilerHelpers.GetConnectionTransition(List.of(other), aToB));
	}

	@Test
	public void testGetToState() {
		assertSame(b, TranspilerHelpers.GetToState(List.of(a, b), Games.connection(a, b)));
		assertNull(TranspilerHelpers.GetToState(List.of(a), Games.connection(a, b)));
	}

	@Test
	public void testEmptyTransitionHasNoScopes() {
		Map<Connection, Transition> empty = TranspilerHelpers.createEmptyTransition();

		assertEquals(1, empty.size());
		assertTrue(TranspilerHelpers.transitionConatainsNoScopes(empty.values().iterator().next()));
	}

	static Stream<OutputState> statesUsingTeam1() {
		OutputState picture = Games.output("picture");
		picture.pictureOutputs.put("Team 1", Games.picture("p", 100));
		OutputState sound = Games.output("sound");
		sound.soundOutputs.put("Team 1", Games.sound("s"));
		OutputState video = Games.output("video");
		video.videoOutputs.put("Team 1", Games.video("v"));
		OutputState variables = Games.output("variables");
		variables.globalVariables.put("Team 1", Games.changes());
		return Stream.of(Games.text("text", "Team 1", "Hi"), picture, sound, video, variables);
	}

	@ParameterizedTest
	@MethodSource("statesUsingTeam1")
	public void testStateScopes(OutputState state) {
		assertTrue(TranspilerHelpers.stateContainsScope("Team 1", state));
		assertFalse(TranspilerHelpers.stateContainsScope("Team 2", state));
		assertFalse(TranspilerHelpers.stateContainsNoScopes(state));
	}

	@Test
	public void testStateWithoutScopes() {
		assertFalse(TranspilerHelpers.stateContainsScope("Team 1", a));
		assertTrue(TranspilerHelpers.stateContainsNoScopes(a));
	}

	static Stream<Transition> transitionsUsingTeam1() {
		return Stream.of(Games.buttons("Team 1", "1"), Games.sequences("Team 1", "12"), Games.keyboard("Team 1", "yes"),
				Games.photo("Team 1", "m", "c", 0.5), Games.timer("Team 1", 5), Games.random("Team 1", true, 0.5), Games.conditions("Team 1"));
	}

	@ParameterizedTest
	@MethodSource("transitionsUsingTeam1")
	public void testTransitionScopes(Transition transition) {
		assertTrue(TranspilerHelpers.transitionContainsScope("Team 1", transition));
		assertFalse(TranspilerHelpers.transitionContainsScope("Team 2", transition));
		assertFalse(TranspilerHelpers.transitionConatainsNoScopes(transition));
	}

	@Test
	public void testGenerateScope() {
		assertEquals(List.of(GAME_WIDE, "Team 1", "Team 2", "Team 1 Player 1", "Team 1 Player 2", "Team 2 Player 1", "Team 2 Player 2"),
				TranspilerHelpers.GenerateScope(2, 2));
		assertEquals(List.of(GAME_WIDE), TranspilerHelpers.GenerateScope(0, 3));
	}

	@Test
	public void testReplaceEscapeSequences() {
		assertEquals("plain", TranspilerHelpers.ReplaceEscapeSequences("plain"));
		assertEquals("a\\\\b \\\"c\\\" it\\'s\\r\\n", TranspilerHelpers.ReplaceEscapeSequences("a\\b \"c\" it's\r\n"));
	}

	@Test
	public void testEvalBecomesAVariable() {
		assertEquals("Score: \" + this.playerVM.getGlobalVariable(\"score\") + \" of \" + this.playerVM.getGlobalVariable(\"total\") + \"",
				TranspilerHelpers.ReplaceEscapeSequences("Score: $eval(score) of $eval(total)"));
		//Only the first word is the variable
		assertEquals("\" + this.playerVM.getGlobalVariable(\"score\") + \"", TranspilerHelpers.ReplaceEscapeSequences("$eval(score + 1)"));
		assertEquals("$eval(score", TranspilerHelpers.ReplaceEscapeSequences("$eval(score"));
	}

	@Test
	public void testGetEvals() {
		assertEquals(List.of("a", "b"), TranspilerHelpers.GetEvals("$eval(a) $eval( b + 1 ) $eval() $eval( ) $eval(c"));
	}

	@Test
	public void testUnescapeStringLiteral() {
		String text = "a\\b \"c\" it's\r\n\u2028\u2029";
		assertEquals(text, TranspilerHelpers.UnescapeStringLiteral(TranspilerHelpers.EscapeStringLiteral(text)));
		assertEquals("\t'x\\", TranspilerHelpers.UnescapeStringLiteral("\\t\\'\\x\\"));
		assertEquals("u12", TranspilerHelpers.UnescapeStringLiteral("\\u12"));
	}

	@Test
	public void testEscapeStringLiteralLeavesEvalAndApostrophes() {
		assertEquals("a\\\\b \\\"c\\\" it's\\r\\n$eval(x)", TranspilerHelpers.EscapeStringLiteral("a\\b \"c\" it's\r\n$eval(x)"));
	}
}
