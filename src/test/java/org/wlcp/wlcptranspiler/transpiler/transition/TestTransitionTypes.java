package org.wlcp.wlcptranspiler.transpiler.transition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.wlcp.wlcptranspiler.transpiler.Games.GAME_WIDE;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.wlcp.wlcptranspiler.dto.GameDto;
import org.wlcp.wlcptranspiler.dto.GameDto.OutputState;
import org.wlcp.wlcptranspiler.dto.GameDto.Transition;
import org.wlcp.wlcptranspiler.transpiler.Games;

/** The code each kind of input becomes. Transitions go to states 1, 2 and so on, in order. */
public class TestTransitionTypes {

	private static final String TEAM = "Team 1";
	private static final String PLAYER = "Team 1 Player 2";

	private final List<OutputState> states = List.of(Games.output("a"), Games.output("b"), Games.output("c"), Games.output("d"));
	private final GameDto game = Games.game(2, 2, Games.start(Games.variable("score", "NUMBER", "0"), Games.variable("done", "BOOLEAN", "false")), states.get(0));

	private String generate(ITransitionType type, String scope, Transition... transitions) {
		return type.GenerateTranstion(scope, Games.leaving(states, transitions), states, game);
	}

	@Test
	public void testBaseTypeWritesNothing() {
		assertEquals("", generate(new TransitionType(), GAME_WIDE, Games.timer(GAME_WIDE, 1)));
	}

	@Test
	public void testConditionals() {
		assertEquals("", TransitionType.GenerateTransitionConditional(GAME_WIDE));
		assertEquals("", TransitionType.GenerateTransitionEndConditional(GAME_WIDE));
		assertEquals("      if(this.team == 12) {\n", TransitionType.GenerateTransitionConditional("Team 12"));
		assertEquals("      if(this.team == 3 && this.player == 14) {\n", TransitionType.GenerateTransitionConditional("Team 3 Player 14"));
		assertEquals("      }\n", TransitionType.GenerateTransitionEndConditional(TEAM));
	}

	@Test
	public void testStateChange() {
		assertEquals("         this.state = states.b;\n", TransitionType.GenerateTransitionStateChange(GAME_WIDE, Games.connection(states.get(0), states.get(1))));
		assertEquals("            this.state = states.b;\n", TransitionType.GenerateTransitionStateChange(TEAM, Games.connection(states.get(0), states.get(1))));
	}

	/** Each type, a transition in the scope it is given, and the call it becomes. */
	static Stream<Arguments> simpleCalls() {
		return Stream.of(GAME_WIDE, TEAM, PLAYER).flatMap(scope -> Stream.of(
				Arguments.of(scope, new SingleButtonPressTransitionType(), Games.buttons(scope, "2"),
						"this.state = this.playerVM.SingleButtonPress([\"2\"], [states.OUTPUT_STATE_1], [\"Red\", \"Green\", \"Blue\", \"Black\"]);"),
				Arguments.of(scope, new SequenceButtonPressTransitionType(), Games.sequences(scope, "124"),
						"this.state = this.playerVM.SequenceButtonPress([\"124\"], [states.OUTPUT_STATE_1]);"),
				Arguments.of(scope, new KeyboardInputTransitionType(), Games.keyboard(scope, "a \"b\""),
						"this.state = this.playerVM.KeyboardInput([\"a \\\"b\\\"\"], [states.OUTPUT_STATE_1]);"),
				Arguments.of(scope, new PhotoCheckTransitionType(), Games.photo(scope, "m\"", "c\"", 0.5),
						"this.state = this.playerVM.PhotoCheck(\"m\\\"\", [\"c\\\"\"], [0.5], [states.OUTPUT_STATE_1]);"),
				Arguments.of(scope, new RandomTransitionType(), Games.random(scope, true, 0.5),
						"this.state = this.playerVM.RandomTransition([states.OUTPUT_STATE_1], [1.000000]);")));
	}

	@ParameterizedTest
	@MethodSource("simpleCalls")
	public void testCallsAreInTheirScope(String scope, ITransitionType type, Transition transition, String call) {
		String expected = switch(scope) {
			case GAME_WIDE -> "      " + call + "\n";
			case TEAM -> "      if(this.team == 1) {\n         " + call + "\n      }\n";
			default -> "      if(this.team == 1 && this.player == 2) {\n         " + call + "\n      }\n";
		};
		assertEquals(expected, generate(type, scope, transition));
		assertEquals("", generate(type, "Team 2", transition));
	}

	@Test
	public void testButtonsOfSeveralTransitionsShareOneCall() {
		assertEquals("      this.state = this.playerVM.SingleButtonPress([\"1\", \"2\", \"3\", \"4\"], "
				+ "[states.OUTPUT_STATE_1, states.OUTPUT_STATE_2, states.OUTPUT_STATE_2, states.OUTPUT_STATE_1], [\"Red\", \"Green\", \"Blue\", \"Black\"]);\n",
				generate(new SingleButtonPressTransitionType(), GAME_WIDE, Games.buttons(GAME_WIDE, "14"), Games.buttons(GAME_WIDE, "23")));
		assertEquals("", generate(new SingleButtonPressTransitionType(), GAME_WIDE, Games.buttons(GAME_WIDE, "")));
	}

	@Test
	public void testSequencesAndTextOfSeveralTransitionsAreMapped() {
		SequenceButtonPressTransitionType sequence = new SequenceButtonPressTransitionType();
		assertEquals(Map.of("1", "OUTPUT_STATE_1", "2", "OUTPUT_STATE_1", "", "OUTPUT_STATE_2"), sequence.GenerateSequenceMap(TEAM,
				Games.leaving(states, Games.sequences(TEAM, "1", "2"), Games.sequences(TEAM, ""), Games.sequences("Team 2", "3")), states));
		KeyboardInputTransitionType keyboard = new KeyboardInputTransitionType();
		assertEquals(Map.of("x", "OUTPUT_STATE_1", "y", "OUTPUT_STATE_1", "", "OUTPUT_STATE_2"), keyboard.GenerateKeyboardInputMap(TEAM,
				Games.leaving(states, Games.keyboard(TEAM, "x", "y"), Games.keyboard(TEAM, ""), Games.keyboard("Team 2", "z")), states));
	}

	@Test
	public void testArraysOfSequencesAndTextLineUp() {
		//Both arrays are written from the same map, so any order works as long as it is the same
		assertEquals("[\"1\", \"2\"], [states.A, states.B]", new SequenceButtonPressTransitionType().GenerateArrays(new TreeMap<>(Map.of("1", "A", "2", "B"))));
		assertEquals("[\"x\", \"y\"], [states.A, states.B]", new KeyboardInputTransitionType().GenerateArrays(new TreeMap<>(Map.of("x", "A", "y", "B"))));
	}

	@Test
	public void testPhotoChecksUseTheFirstModelAndDefaults() {
		assertEquals("      this.state = this.playerVM.PhotoCheck(\"m\", [\"\", \"x\", \"y\"], [0.8, 0.8, 0.9], [states.OUTPUT_STATE_1, states.OUTPUT_STATE_2, states.OUTPUT_STATE_3]);\n",
				generate(new PhotoCheckTransitionType(), GAME_WIDE, Games.photo(GAME_WIDE, null, null, null), Games.photo(GAME_WIDE, "m", "x", null), Games.photo(GAME_WIDE, "other", "y", 0.9)));
	}

	@Test
	public void testPhotoChecksWithoutAModelAreLeftOut() {
		Transition older = Games.transition();
		older.photoChecks = null;

		assertEquals("", generate(new PhotoCheckTransitionType(), GAME_WIDE, Games.photo(GAME_WIDE, "", "x", 0.5), older));
	}

	@Test
	public void testRandoms() {
		RandomTransitionType type = new RandomTransitionType();
		Transition[] transitions = { Games.random(GAME_WIDE, true, 1.0), Games.random(GAME_WIDE, false, 1.0), Games.random(GAME_WIDE, true, 3.0), Games.random(TEAM, true, 1.0) };

		assertEquals(List.of("OUTPUT_STATE_1", "OUTPUT_STATE_3"), type.GenerateRandomStateList(GAME_WIDE, Games.leaving(states, transitions), states));
		assertEquals("      this.state = this.playerVM.RandomTransition([states.OUTPUT_STATE_1, states.OUTPUT_STATE_3], [0.250000, 0.750000]);\n",
				generate(type, GAME_WIDE, transitions));
		assertEquals("", generate(type, GAME_WIDE, Games.random(GAME_WIDE, false, 1.0)));
	}

	@Test
	public void testProbabilitiesAreNormalized() {
		RandomTransitionType type = new RandomTransitionType();

		assertEquals(List.of(), type.NormalizeProbabilities(List.of()));
		assertEquals(List.of(0.25, 0.75), type.NormalizeProbabilities(List.of(0.5, 1.5)));
		for(Double unusable : Arrays.asList(null, Double.NaN, -1.0)) {
			assertEquals(List.of(0.5, 0.5), type.NormalizeProbabilities(Arrays.asList(0.9, unusable)));
		}
		assertEquals(List.of(0.5, 0.5), type.NormalizeProbabilities(List.of(0.0, 0.0)));
	}

	@Test
	public void testTimerAloneIsADelay() {
		TimerDurationTransitionType type = new TimerDurationTransitionType();
		String delay = "      this.playerVM.Delay(5);\n      this.state = states.OUTPUT_STATE_1;\n";

		assertEquals(delay, generate(type, GAME_WIDE, Games.timer(GAME_WIDE, 5)));
		//Another scope's input doesn't matter
		assertEquals(delay, generate(type, GAME_WIDE, Games.timer(GAME_WIDE, 5), Games.buttons(TEAM, "1")));
		assertEquals("      if(this.team == 1) {\n         this.playerVM.Delay(5);\n         this.state = states.OUTPUT_STATE_1;\n      }\n",
				generate(type, TEAM, Games.timer(TEAM, 5)));
		assertEquals("", generate(type, "Team 2", Games.timer(TEAM, 5)));
	}

	static Stream<Transition> otherInputs() {
		return Stream.of(Games.buttons(TEAM, "1"), Games.sequences(TEAM, "1"), Games.keyboard(TEAM, "x"), Games.photo(TEAM, "m", "c", 0.5), Games.conditions(TEAM));
	}

	@ParameterizedTest
	@MethodSource("otherInputs")
	public void testTimerBesideAnotherInputIsATimeOut(Transition other) {
		assertEquals("      if(this.team == 1) {\n         this.playerVM.Timer(5, states.OUTPUT_STATE_2);\n      }\n",
				generate(new TimerDurationTransitionType(), TEAM, other, Games.timer(TEAM, 5)));
	}

	@Test
	public void testTimerAndInputOnOneTransition() {
		for(Transition both : List.of(Games.buttons(GAME_WIDE, "1"), Games.sequences(GAME_WIDE, "1"), Games.keyboard(GAME_WIDE, "x"), Games.photo(GAME_WIDE, "m", "c", 0.5))) {
			both.timerDurations.putAll(Games.timer(GAME_WIDE, 5).timerDurations);
			assertEquals("      this.playerVM.Timer(5, states.OUTPUT_STATE_1);\n", generate(new TimerDurationTransitionType(), GAME_WIDE, both));
		}
	}

	@Test
	public void testVariableConditions() {
		GlobalVariableTransitionType type = new GlobalVariableTransitionType();
		Transition transition = Games.conditions(TEAM, Games.condition("score", ">", "score - 1", "&&"), Games.condition("expression", "", "done && score != \"x\"", ""));

		assertEquals("      if(this.team == 1) {\n"
				+ "         this.state = this.playerVM.VariableCondition([\"FSMGame.score > FSMGame.score - 1 && (FSMGame.done && FSMGame.score != \\\"x\\\")\"], [states.OUTPUT_STATE_1]);\n"
				+ "      }\n", generate(type, TEAM, transition));
		assertEquals("", generate(type, "Team 2", transition));
		assertEquals("", generate(type, TEAM, Games.conditions(TEAM)));
	}

	@Test
	public void testVariableConditionsShareOneCallInOrder() {
		Transition[] transitions = { Games.conditions(GAME_WIDE, Games.condition("score", ">", "5", "")), Games.timer(GAME_WIDE, 5),
				Games.conditions(GAME_WIDE, Games.condition("expression", "", "score = 1; done", "")) };

		assertEquals("      this.state = this.playerVM.VariableCondition([\"FSMGame.score > 5\", \"eval(\\\"FSMGame.score = 1; FSMGame.done\\\")\"], [states.OUTPUT_STATE_1, states.OUTPUT_STATE_3]);\n",
				generate(new GlobalVariableTransitionType(), GAME_WIDE, transitions));
		assertEquals("      this.playerVM.Timer(5, states.OUTPUT_STATE_2);\n", generate(new TimerDurationTransitionType(), GAME_WIDE, transitions));
	}
}
