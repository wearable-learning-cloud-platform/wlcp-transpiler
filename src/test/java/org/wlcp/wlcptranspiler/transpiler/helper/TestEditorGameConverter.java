package org.wlcp.wlcptranspiler.transpiler.helper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.wlcp.wlcptranspiler.dto.EditorGameDto;
import org.wlcp.wlcptranspiler.dto.EditorGameDto.Button;
import org.wlcp.wlcptranspiler.dto.EditorGameDto.ButtonPress;
import org.wlcp.wlcptranspiler.dto.EditorGameDto.ColorSequence;
import org.wlcp.wlcptranspiler.dto.EditorGameDto.Condition;
import org.wlcp.wlcptranspiler.dto.EditorGameDto.Media;
import org.wlcp.wlcptranspiler.dto.EditorGameDto.OutputSettings;
import org.wlcp.wlcptranspiler.dto.EditorGameDto.Photo;
import org.wlcp.wlcptranspiler.dto.EditorGameDto.PhotoCheck;
import org.wlcp.wlcptranspiler.dto.EditorGameDto.Random;
import org.wlcp.wlcptranspiler.dto.EditorGameDto.TextEntry;
import org.wlcp.wlcptranspiler.dto.EditorGameDto.Timer;
import org.wlcp.wlcptranspiler.dto.EditorGameDto.TransitionInput;
import org.wlcp.wlcptranspiler.dto.EditorGameDto.VariableChange;
import org.wlcp.wlcptranspiler.dto.EditorGameDto.VariableConditions;
import org.wlcp.wlcptranspiler.dto.GameDto;
import org.wlcp.wlcptranspiler.dto.GameDto.GlobalVariable;
import org.wlcp.wlcptranspiler.dto.GameDto.GlobalVariableInputModifier;
import org.wlcp.wlcptranspiler.dto.GameDto.GlobalVariableOutputModifier;
import org.wlcp.wlcptranspiler.dto.GameDto.OutputState;
import org.wlcp.wlcptranspiler.dto.GameDto.SingleButtonPress;
import org.wlcp.wlcptranspiler.dto.GameDto.StartState;
import org.wlcp.wlcptranspiler.dto.GameDto.StateType;
import org.wlcp.wlcptranspiler.dto.GameDto.Transition;

/** What the converter makes of each part of a game. TestEditorGameTranspile runs whole games. */
public class TestEditorGameConverter {

	private static final OutputSettings NOTHING = new OutputSettings(null, null, null, null, null);

	private static final EditorGameDto.Start START = new EditorGameDto.Start("1", List.of(new EditorGameDto.GlobalVariable("word", "string", ""),
			new EditorGameDto.GlobalVariable("other", "string", ""), new EditorGameDto.GlobalVariable("score", "number", ""), new EditorGameDto.GlobalVariable("done", "boolean", "")));

	private static GameDto convert(List<EditorGameDto.State> states, EditorGameDto.Connection... connections) {
		return EditorGameConverter.convert(new EditorGameDto("id", 2, 3, new EditorGameDto.Diagram(states, List.of(connections))));
	}

	private static OutputState convertOutput(String scope, OutputSettings settings) {
		return (OutputState) convert(List.of(START, new EditorGameDto.Output("2", "Label", Map.of(scope, settings)))).states.get(1);
	}

	private static GlobalVariable convertVariable(String type, String defaultValue) {
		GameDto game = convert(List.of(new EditorGameDto.Start("1", List.of(new EditorGameDto.GlobalVariable("v", type, defaultValue)))));
		return ((StartState) game.states.get(0)).globalVariables.get(0);
	}

	/** Converts a state with one transition for each input, all for the whole game. */
	private static List<Transition> convertInputs(TransitionInput... inputs) {
		EditorGameDto.Connection[] connections = new EditorGameDto.Connection[inputs.length];
		for(int i = 0; i < inputs.length; i++) {
			connections[i] = new EditorGameDto.Connection("c" + i, "1", "1", new EditorGameDto.Transition(Map.of("game", inputs[i])));
		}
		return convert(List.of(START), connections).transitions;
	}

	@Test
	public void testGameAndConnections() {
		GameDto game = convert(List.of(new EditorGameDto.Start("1", List.of()), new EditorGameDto.Output("2", "Label", Map.of())),
				new EditorGameDto.Connection("c1", "1", "2", null),
				new EditorGameDto.Connection("c2", "2", "1", new EditorGameDto.Transition(Map.of())));

		assertEquals("id", game.gameId);
		assertEquals(2, game.getTeamCount());
		assertEquals(3, game.getPlayersPerTeam());
		assertInstanceOf(StartState.class, game.states.get(0));
		assertEquals(StateType.START_STATE, game.states.get(0).stateType);
		assertEquals(StateType.OUTPUT_STATE, game.states.get(1).stateType);
		assertEquals("Label", ((OutputState) game.states.get(1)).description);

		//Connections share the game's states, which the transpiler finds by reference
		assertSame(game.states.get(0), game.connections.get(0).connectionFrom);
		assertSame(game.states.get(1), game.connections.get(0).connectionTo);
		assertNull(game.connections.get(0).transition);
		assertEquals(1, game.transitions.size());
		assertSame(game.transitions.get(0), game.connections.get(1).transition);
		assertSame(game.connections.get(1), game.transitions.get(0).connection);
		assertEquals("c2_transition", game.transitions.get(0).transitionId);
		assertTrue(TranspilerHelpers.transitionConatainsNoScopes(game.transitions.get(0)));
	}

	@ParameterizedTest
	@CsvSource(nullValues = "null", value = {
			"number, 5, NUMBER, 5", "number, -007.5, NUMBER, -7.5", "number, 0, NUMBER, 0", "number, 1e3, NUMBER, 1e3", "boolean, True, BOOLEAN, true", "number, null, NUMBER, 0", "number, ' ', NUMBER, 0",
			"boolean, true, BOOLEAN, true", "boolean, null, BOOLEAN, false", "boolean, '', BOOLEAN, false",
			"string, a \"b\", STRING, a \\\"b\\\"", "string, null, STRING, ''", "string, ' ', STRING, ' '" })
	public void testVariableDefaults(String type, String value, String expectedType, String expectedValue) {
		GlobalVariable variable = convertVariable(type, value);

		assertEquals("v", variable.name);
		assertEquals(expectedType, variable.type);
		assertEquals(expectedValue, variable.defaultValue);
	}

	@ParameterizedTest
	@CsvSource({ "game, Game Wide", "team-1, Team 1", "team-12, Team 12", "team-1-player-2, Team 1 Player 2" })
	public void testScopes(String editorScope, String scope) {
		OutputSettings settings = new OutputSettings("Hi", null, null, null, null);
		assertEquals(Map.of(scope, "Hi"), convertOutput(editorScope, settings).displayText);
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "Game Wide", "team-", "team-x", "team-1-player-", "xteam-1" })
	public void testUnknownScopeIsRefused(String scope) {
		IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> convertOutput(scope, NOTHING));
		assertEquals("Unknown scope: " + scope, e.getMessage());
	}

	@Test
	public void testOutputs() {
		OutputState state = convertOutput("game", new OutputSettings("Say \"hi\"", new Photo("p\"", 40), new Media("s\""), new Media("v\""),
				List.of(new VariableChange("word", "=", "\"x\""), new VariableChange("other", "=", null))));

		//Display text is escaped later, by DisplayTextStateType
		assertEquals("Say \"hi\"", state.displayText.get("Game Wide"));
		assertEquals("p\\\"", state.pictureOutputs.get("Game Wide").url);
		assertEquals(40, state.pictureOutputs.get("Game Wide").scale);
		assertEquals("s\\\"", state.soundOutputs.get("Game Wide").url);
		assertEquals("v\\\"", state.videoOutputs.get("Game Wide").url);
		assertEquals("Game Wide", state.globalVariables.get("Game Wide").getScope());
		List<GlobalVariableOutputModifier> changes = state.globalVariables.get("Game Wide").getGlobalVariableOutputModifiers();
		assertEquals("word", changes.get(0).getVariableName());
		assertEquals("=", changes.get(0).getOperator());
		assertEquals("\\\"x\\\"", changes.get(0).getValue());
		//No text is empty text
		assertEquals("\\\"\\\"", changes.get(1).getValue());
	}

	static Stream<OutputSettings> unsetOutputs() {
		return Stream.of(NOTHING,
				new OutputSettings("", new Photo("", 50), new Media(""), new Media(""), List.of()),
				new OutputSettings(null, new Photo(null, 50), new Media(null), new Media(" "), null));
	}

	@ParameterizedTest
	@MethodSource("unsetOutputs")
	public void testUnsetOutputsAreLeftOut(OutputSettings settings) {
		assertTrue(TranspilerHelpers.stateContainsNoScopes(convertOutput("game", settings)));
	}

	static Stream<TransitionInput> unsetInputs() {
		return Stream.of(new ButtonPress(List.of()), new ColorSequence(List.of()), new TextEntry(List.of()),
				new PhotoCheck(null, "c", 0.5), new PhotoCheck(" ", "c", 0.5), new VariableConditions(List.of()));
	}

	@ParameterizedTest
	@MethodSource("unsetInputs")
	public void testUnsetInputsAreLeftOut(TransitionInput input) {
		assertTrue(TranspilerHelpers.transitionConatainsNoScopes(convertInputs(input).get(0)));
	}

	@Test
	public void testButtonsShareLabels() {
		List<Transition> transitions = convertInputs(new ButtonPress(List.of(new Button(1, "A \"1\""), new Button(4, "D"))),
				new ButtonPress(List.of(new Button(2, null), new Button(3, "C"))));

		SingleButtonPress first = transitions.get(0).singleButtonPresses.get("Game Wide");
		assertEquals(List.of(true, false, false, true), List.of(first.button1, first.button2, first.button3, first.button4));
		SingleButtonPress second = transitions.get(1).singleButtonPresses.get("Game Wide");
		assertEquals(List.of(false, true, true, false), List.of(second.button1, second.button2, second.button3, second.button4));
		for(SingleButtonPress press : List.of(first, second)) {
			assertEquals(List.of("A \\\"1\\\"", "Green Button", "C", "D"),
					List.of(press.button1Label, press.button2Label, press.button3Label, press.button4Label));
		}
	}

	@Test
	public void testLabelsAreNotSharedBetweenStatesOrScopes() {
		GameDto game = convert(List.of(new EditorGameDto.Start("1", List.of()), new EditorGameDto.Output("2", "", Map.of())),
				new EditorGameDto.Connection("c1", "1", "2", new EditorGameDto.Transition(Map.of(
						"team-1", new ButtonPress(List.of(new Button(1, "One"))), "team-2", new ButtonPress(List.of(new Button(1, "Two")))))),
				new EditorGameDto.Connection("c2", "2", "2", new EditorGameDto.Transition(Map.of("team-1", new ButtonPress(List.of(new Button(2, "Other")))))));

		assertEquals("One", game.transitions.get(0).singleButtonPresses.get("Team 1").button1Label);
		assertEquals("Two", game.transitions.get(0).singleButtonPresses.get("Team 2").button1Label);
		assertEquals("Green Button", game.transitions.get(0).singleButtonPresses.get("Team 1").button2Label);
		assertEquals("Red Button", game.transitions.get(1).singleButtonPresses.get("Team 1").button1Label);
	}

	@Test
	public void testSequencesTextAndTimer() {
		List<Transition> transitions = convertInputs(new ColorSequence(List.of(List.of(1, 2, 4), List.of())), new TextEntry(List.of("yes", "")), new Timer(7));

		assertEquals(List.of("124", ""), transitions.get(0).sequenceButtonPresses.get("Game Wide").sequences);
		assertEquals(List.of("yes", ""), transitions.get(1).keyboardInputs.get("Game Wide").keyboardInputs);
		assertEquals(7, transitions.get(2).timerDurations.get("Game Wide").duration);
		//Only the input's own type is set
		assertEquals(Set.of(), transitions.get(2).keyboardInputs.keySet());
	}

	@Test
	public void testPhotoCheck() {
		GameDto.PhotoCheck check = convertInputs(new PhotoCheck("m", "c", null)).get(0).photoChecks.get("Game Wide");

		assertEquals("m", check.modelUrl);
		assertEquals("c", check.targetClass);
		assertNull(check.threshold);
	}

	private static List<Double> probabilities(Random... randoms) {
		return convertInputs(randoms).stream().map(transition -> {
			assertTrue(transition.randoms.get("Game Wide").randomEnabled);
			return transition.randoms.get("Game Wide").randomProbability;
		}).toList();
	}

	@Test
	public void testRandomProbabilities() {
		assertEquals(List.of(1.0), probabilities(new Random(0.2, false)));
		assertEquals(List.of(0.5, 0.25, 0.25), probabilities(new Random(0.5, true), new Random(0.9, false), new Random(0.9, false)));
		//Locked to more than 1 in total, so there is nothing left for the others
		assertEquals(List.of(0.75, 0.75, 0.0), probabilities(new Random(0.75, true), new Random(0.75, true), new Random(0.5, false)));
	}

	@Test
	public void testConditions() {
		List<GlobalVariableInputModifier> conditions = convertInputs(new VariableConditions(Arrays.asList(
				new Condition("score", ">", "1", "&&"), new Condition("done", "==", "true", "||")))).get(0)
				.globalVariables.get("Game Wide").getGlobalVariableInputModifiers();

		assertEquals("score", conditions.get(0).getVariableName());
		assertEquals(">", conditions.get(0).getOperator());
		assertEquals("1", conditions.get(0).getValue());
		assertEquals("&&", conditions.get(0).getLogicalOperator());
		//Nothing follows the last one
		assertEquals("", conditions.get(1).getLogicalOperator());
		assertFalse(conditions.get(1).getValue().isEmpty());
	}
}
