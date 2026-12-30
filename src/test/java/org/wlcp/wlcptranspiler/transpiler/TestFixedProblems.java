package org.wlcp.wlcptranspiler.transpiler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.wlcp.wlcptranspiler.transpiler.Games.GAME_WIDE;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.wlcp.wlcptranspiler.dto.EditorGameDto;
import org.wlcp.wlcptranspiler.dto.EditorGameDto.Condition;
import org.wlcp.wlcptranspiler.dto.EditorGameDto.GlobalVariable;
import org.wlcp.wlcptranspiler.dto.EditorGameDto.OutputSettings;
import org.wlcp.wlcptranspiler.dto.EditorGameDto.TransitionInput;
import org.wlcp.wlcptranspiler.dto.EditorGameDto.VariableChange;
import org.wlcp.wlcptranspiler.dto.GameDto;
import org.wlcp.wlcptranspiler.dto.GameDto.OutputState;
import org.wlcp.wlcptranspiler.dto.GameDto.StartState;
import org.wlcp.wlcptranspiler.serivce.impl.JavaScriptTranspilerServiceImpl;
import org.wlcp.wlcptranspiler.transpiler.helper.EditorGameConverter;
import org.wlcp.wlcptranspiler.transpiler.helper.InvalidGameException;

/** Problems from TODO.md that stopped games from running. The games run in the game server's engine. */
public class TestFixedProblems {

	private static final List<GlobalVariable> VARIABLES = List.of(new GlobalVariable("score", "number", "3"), new GlobalVariable("best", "number", "9"),
			new GlobalVariable("word", "string", "x"), new GlobalVariable("done", "boolean", "false"), new GlobalVariable("$cash", "number", "010"));

	/** Start, then "A", which leads to "B" and "C" by the inputs. */
	private static FakePlayerVM play(List<GlobalVariable> variables, OutputSettings a, TransitionInput... inputs) throws Exception {
		List<EditorGameDto.Connection> connections = new ArrayList<>(List.of(new EditorGameDto.Connection("c1", "1", "2", null)));
		for(int i = 0; i < inputs.length; i++) {
			connections.add(new EditorGameDto.Connection("c2-" + i, "2", "" + (3 + i), new EditorGameDto.Transition(Map.of("game", inputs[i]))));
		}
		GameDto game = EditorGameConverter.convert(new EditorGameDto("g", 1, 1, new EditorGameDto.Diagram(List.of(new EditorGameDto.Start("1", variables),
				new EditorGameDto.Output("2", "A", Map.of("game", a)), new EditorGameDto.Output("3", "B", Map.of("game", text("B"))),
				new EditorGameDto.Output("4", "C", Map.of("game", text("C")))), connections)));
		return player(game);
	}

	private static FakePlayerVM player(GameDto game) throws Exception {
		return new FakePlayerVM(new JavaScriptTranspilerServiceImpl().transpile(game), 1, 1, states -> states[0]);
	}

	private static OutputSettings text(String text) {
		return new OutputSettings(text, null, null, null, null);
	}

	private static OutputSettings change(String variable, String operator, String value) {
		return new OutputSettings(null, null, null, null, List.of(new VariableChange(variable, operator, value)));
	}

	private static TransitionInput condition(String variable, String operator, String value) {
		return new EditorGameDto.VariableConditions(List.of(new Condition(variable, operator, value, "")));
	}

	private static void assertRefused(String message, Callable<?> game) {
		assertEquals(message, assertThrows(InvalidGameException.class, game::call).getMessage());
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', quoteCharacter = '`', nullValues = "null", value = {
			"score|**=|2|9", "score|**=|best - 7|9", "score|+=|best|12", "$cash|+=|1|11",
			"word|=|hello|hello", "word|=|it's me|it's me", "word|=|\"my word\"|my word", "word|=|'my word'|my word", "word|=|word + \" y\"|x y",
			"word|=|null|``", "word|+=|5|x5", "done|=|score > 2 && !done|true" })
	public void testChanges(String variable, String operator, String value, String expected) throws Exception {
		FakePlayerVM vm = play(VARIABLES, change(variable, operator, value));
		vm.run(1);

		Object actual = vm.eval("String(FSMGame." + variable + ")");
		assertEquals(expected, actual.toString());
	}

	@Test
	public void testExpressionCanBeSeveralStatements() throws Exception {
		FakePlayerVM vm = play(VARIABLES, change("expression", "", "score = 1; word = 'score'"));
		vm.run(1);

		assertEquals("1 score", vm.eval("FSMGame.score + ' ' + FSMGame.word").toString());
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', quoteCharacter = '`', value = {
			"score|<|best", "word|==|x", "word|!=|hello there", "word|!=|``", "word|==|\"x\"", "done|==|false", "expression|``|score < best && word == \"x\"" })
	public void testConditionsThatMatch(String variable, String operator, String value) throws Exception {
		assertEquals(2, play(VARIABLES, text("A"), condition(variable, operator, value)).run(1));
	}

	@Test
	public void testFirstMatchingConditionWins() throws Exception {
		assertEquals(2, play(VARIABLES, text("A"), condition("score", ">", "0"), condition("score", ">", "1")).run(1));
		assertEquals(3, play(VARIABLES, text("A"), condition("score", ">", "5"), condition("score", ">", "1")).run(1));
	}

	@Test
	public void testConditionIsLeftToThePlayerVM() throws Exception {
		FakePlayerVM vm = play(VARIABLES, new OutputSettings("A", null, null, null, List.of(new VariableChange("score", "+=", "1"))),
				condition("score", ">", "5"), new EditorGameDto.Timer(1));

		//One call each, so nothing is repeated while the player VM waits
		assertEquals(3, vm.run(1));
		assertEquals(List.of("DisplayText A", "Timer 1 3", "VariableCondition [FSMGame.score > 5] [2]"), vm.calls);
		assertEquals(4, ((Number) vm.eval("FSMGame.score")).intValue());
	}

	@Test
	public void testExpressionsInConditions() throws Exception {
		//Each expression counts as one condition, whatever is in it
		assertEquals(-1, play(VARIABLES, text("A"), new EditorGameDto.VariableConditions(List.of(
				new Condition("expression", "", "true || done", "&&"), new Condition("score", ">", "5", "")))).run(1));
		FakePlayerVM vm = play(VARIABLES, text("A"), condition("expression", "", "word = \"a\"; score == 3"));
		assertEquals(2, vm.run(1));
		assertEquals("a", vm.eval("FSMGame.word"));
	}

	@ParameterizedTest
	@ValueSource(strings = { "my score", "my-score", "2nd", "", "a.b" })
	public void testBadVariableNames(String name) {
		assertRefused("The variable name \"" + name + "\" can only have letters, digits and _, and can't start with a digit",
				() -> play(List.of(new GlobalVariable(name, "number", "1")), text("A")));
	}

	@ParameterizedTest
	@ValueSource(strings = { "state", "team", "player", "running", "start", "stateMachine", "playerVM", "oldState", "gameInstanceId", "OUTPUT_STATE_1", "expression", "true" })
	public void testReservedVariableNames(String name) {
		assertRefused("The variable name \"" + name + "\" is used by the game itself, so the variable needs another name",
				() -> play(List.of(new GlobalVariable(name, "number", "1")), text("A")));
	}

	@ParameterizedTest
	@CsvSource({ "number, abc, a number", "number, '1,000', a number", "boolean, yes, true or false" })
	public void testBadDefaults(String type, String value, String expected) {
		assertRefused("The default value of \"v\" has to be " + expected + ", not \"" + value + "\"",
				() -> play(List.of(new GlobalVariable("v", type, value)), text("A")));
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', quoteCharacter = '`', value = {
			"score|=|``|\"score\" has no value", "expression|``|` `|\"expression\" has no value",
			"score|=|hello|\"hello\" isn't one of the game's variables. Text needs quotes around it",
			"gone|=|1|\"gone\" isn't one of the game's variables",
			"score|=|1 +|the value or operator for \"score\" isn't valid", "score|?|1|the value or operator for \"score\" isn't valid",
			"expression|``|score = = 1|an expression isn't valid",
			"expression|``|score = score ** 2|an expression isn't valid. Use Math.pow(a, b) instead of a ** b" })
	public void testBadChangesAndConditions(String variable, String operator, String value, String message) {
		assertRefused("In state \"A\", " + message, () -> play(VARIABLES, change(variable, operator, value)));
		assertRefused("The transition from state \"A\" to state \"B\": " + message, () -> play(VARIABLES, text("A"), condition(variable, operator, value)));
	}

	@Test
	public void testConditionsNeedAnOperatorBetweenThem() {
		for(String operator : new String[] { null, "" }) {
			assertRefused("The transition from state \"A\" to state \"B\": the conditions need \"and\" or \"or\" between them",
					() -> play(VARIABLES, text("A"), new EditorGameDto.VariableConditions(List.of(
							new Condition("score", ">", "1", operator), new Condition("done", "==", "true", "")))));
		}
	}

	@Test
	public void testRowsWithoutAVariableAreLeftOut() throws Exception {
		assertEquals(-1, play(VARIABLES, change("", "", ""), condition(null, "", "")).run(1));
	}

	@Test
	public void testTextWithLineSeparators() throws Exception {
		FakePlayerVM vm = play(VARIABLES, text("a\u2028b\u2029c"));
		vm.run(1);

		assertEquals("DisplayText a\u2028b\u2029c", vm.calls.get(0));
	}

	@ParameterizedTest
	@CsvSource({ "$eval( word )!, x!", "$eval(word), x", "$eval(), $eval()", "$eval( ), $eval( )", "$eval(word.length), 1" })
	public void testEval(String text, String expected) throws Exception {
		FakePlayerVM vm = play(VARIABLES, text(text));
		vm.run(1);

		assertEquals("DisplayText " + expected, vm.calls.get(0));
	}

	@ParameterizedTest
	@ValueSource(strings = { "my-", "score+best", "\"word\"" })
	public void testBadEval(String name) {
		assertRefused("In state \"A\", $eval(" + name + ") has to name one variable", () -> play(VARIABLES, text("$eval(" + name + ")")));
	}

	@Test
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
	public void testGamesTranspiledAtOnceStayApart() throws Exception {
		JavaScriptTranspilerServiceImpl service = new JavaScriptTranspilerServiceImpl();
		ExecutorService pool = Executors.newFixedThreadPool(4);
		try {
			List<Future<?>> results = new ArrayList<>();
			for(int i = 0; i < 4; i++) {
				GameDto game = Games.game(1, 1, Games.start(), Games.text("a", GAME_WIDE, "Game " + i));
				String expected = new JavaScriptTranspilerServiceImpl().transpile(game);
				results.add(pool.submit(() -> {
					for(int n = 0; n < 1000; n++) {
						assertEquals(expected, service.transpile(game));
					}
				}));
			}
			for(Future<?> result : results) {
				result.get();
			}
		} finally {
			pool.shutdownNow();
		}
	}

	@Test
	public void testOldEditorGames() throws Exception {
		//Quotes may already be escaped in these games, or not
		for(String value : List.of("\\\"score\\\"", "\"score\"")) {
			OutputState a = Games.output("a");
			a.globalVariables.put(GAME_WIDE, Games.changes(Games.change("word", "=", value), Games.change("score", "**=", "2")));
			FakePlayerVM vm = player(Games.game(1, 1, Games.start(Games.variable("score", "NUMBER", "3"), Games.variable("word", "STRING", "")), a));
			vm.run(1);

			assertEquals("score 9", vm.eval("FSMGame.word + ' ' + FSMGame.score").toString());
		}
	}
}
