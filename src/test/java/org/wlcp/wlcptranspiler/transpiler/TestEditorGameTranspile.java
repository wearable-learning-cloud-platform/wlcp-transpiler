package org.wlcp.wlcptranspiler.transpiler;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.wlcp.wlcptranspiler.dto.EditorGameDto;
import org.wlcp.wlcptranspiler.serivce.impl.JavaScriptTranspilerServiceImpl;
import org.wlcp.wlcptranspiler.transpiler.helper.EditorGameConverter;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;

/** Transpiles games in the new editor's JSON and runs the result. State n here is state id n + 1. */
public class TestEditorGameTranspile {

	private static final ObjectMapper MAPPER = new ObjectMapper().disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);

	/** Start, then output states 2 to 4. */
	private static String transpile(String variables, String outputs, String connections) throws Exception {
		String json = """
				{ "id": "g", "name": "Game", "teamCount": 2, "playerCount": 2, "version": 3, "diagram": {
				  "states": [
				    { "kind": "start", "id": "1", "label": "Start", "position": { "x": 0, "y": 0 }, "required": true, "globalVariables": [%s] },
				    { "kind": "output", "id": "2", "label": "A", "position": { "x": 0, "y": 1 }, "required": true, "outputs": {%s} },
				    { "kind": "output", "id": "3", "label": "B", "outputs": { "game": { "displayText": "B" } } },
				    { "kind": "output", "id": "4", "label": "C", "outputs": { "game": { "displayText": "C" } } } ],
				  "connections": [ { "id": "e1-2", "source": "1", "target": "2", "required": true, "transition": null }%s ] } }
				""".formatted(variables, outputs, connections);
		return new JavaScriptTranspilerServiceImpl().transpile(EditorGameConverter.convert(MAPPER.readValue(json, EditorGameDto.class)));
	}

	private static String connection(int target, String inputs) {
		return ", { \"id\": \"e2-" + target + "\", \"source\": \"2\", \"target\": \"" + target + "\", \"transition\": { \"inputs\": {" + inputs + "} } }";
	}

	private static FakePlayerVM player(String game, int team, int player) throws Exception {
		return new FakePlayerVM(game, team, player, states -> states[0]);
	}

	@Test
	public void testOutputsReachTheirScopes() throws Exception {
		String game = transpile("", """
				"team-1": { "displayText": "Say \\"hi\\"\\nit's", "displayPhoto": { "url": "p", "scale": 50 } },
				"team-2-player-1": { "playSound": { "url": "s" }, "playVideo": { "url": "v" } }""", "");

		assertEquals(1, player(game, 1, 1).run(0));

		FakePlayerVM team1 = player(game, 1, 2);
		assertEquals(-1, team1.run(1));
		assertEquals(List.of("DisplayText Say \"hi\"\nit's", "DisplayPhoto p 50", "NoTransition"), team1.calls);

		FakePlayerVM player21 = player(game, 2, 1);
		player21.run(1);
		assertEquals(List.of("PlaySound s", "PlayVideo v", "NoTransition"), player21.calls);

		FakePlayerVM player22 = player(game, 2, 2);
		player22.run(1);
		assertEquals(List.of("NoState", "NoTransition"), player22.calls);
	}

	@Test
	public void testInputsReachTheirScopes() throws Exception {
		String game = transpile("", "", connection(3, """
				"team-1-player-1": { "type": "colorSequence", "sequences": [[1, 2], []] },
				"team-1-player-2": { "type": "textEntry", "entries": ["yes", ""] },
				"team-2-player-1": { "type": "timer", "seconds": 5 },
				"team-2-player-2": { "type": "random", "probability": 0.25, "locked": true }""")
				+ connection(4, "\"team-2-player-2\": { \"type\": \"random\", \"probability\": 0.5, \"locked\": false }"));

		FakePlayerVM sequence = player(game, 1, 1);
		assertEquals(2, sequence.run(1));
		assertEquals(List.of("NoState", "SequenceButtonPress [12=2, =2]"), sequence.calls);

		FakePlayerVM text = player(game, 1, 2);
		assertEquals(2, text.run(1));
		assertEquals(List.of("NoState", "KeyboardInput [=2, yes=2]"), text.calls);

		FakePlayerVM timer = player(game, 2, 1);
		assertEquals(2, timer.run(1));
		assertEquals(List.of("NoState", "Delay 5"), timer.calls);

		FakePlayerVM random = player(game, 2, 2);
		random.run(1);
		assertEquals(List.of("NoState", "RandomTransition [2=0.25, 3=0.75]"), random.calls);
	}

	private static String random(double probability, boolean locked) {
		return "\"game\": { \"type\": \"random\", \"probability\": " + probability + ", \"locked\": " + locked + " }";
	}

	private static List<String> randomCalls(String connections) throws Exception {
		FakePlayerVM vm = player(transpile("", "", connections), 1, 1);
		vm.run(1);
		return vm.calls;
	}

	@Test
	public void testUnlockedRandomsSplitWhatIsLeft() throws Exception {
		//Unlocked transitions' own probabilities aren't used. State 1 loops back to itself.
		assertEquals(List.of("NoState", "RandomTransition [1=0.2, 2=0.6, 3=0.2]"),
				randomCalls(connection(2, random(0.5, false)) + connection(3, random(0.6, true)) + connection(4, random(0.9, false))));
		assertEquals(List.of("NoState", "RandomTransition [2=0.5, 3=0.5]"),
				randomCalls(connection(3, random(0.1, false)) + connection(4, random(0.9, false))));
	}

	@Test
	public void testLockedRandomsKeepTheirProbability() throws Exception {
		assertEquals(List.of("NoState", "RandomTransition [2=0.3, 3=0.7]"),
				randomCalls(connection(3, random(0.3, true)) + connection(4, random(0.7, true))));
		assertEquals(List.of("NoState", "RandomTransition [2=1.0]"), randomCalls(connection(3, random(0.3, true))));
	}

	private static String photo(String scope, String targetClass, String threshold) {
		return "\"" + scope + "\": { \"type\": \"photoCheck\", \"modelUrl\": \"https://m/a/\", \"targetClass\": \"" + targetClass + "\", \"threshold\": " + threshold + " }";
	}

	@Test
	public void testPhotoChecksShareOneCall() throws Exception {
		String game = transpile("", "",
				connection(3, photo("team-1", "Say \\\"tri\\\"", "0.9")) + connection(4, photo("team-1", "", "0")));

		FakePlayerVM team1 = player(game, 1, 2);
		team1.run(1);
		assertEquals(List.of("NoState", "PhotoCheck https://m/a/ [>=0.0=3, Say \"tri\">=0.9=2]"), team1.calls);

		//Another team has nothing to wait for
		FakePlayerVM team2 = player(game, 2, 1);
		team2.run(1);
		assertEquals(false, team2.calls.toString().contains("PhotoCheck"));
	}

	@Test
	public void testPhotoCheckWithATimeOut() throws Exception {
		FakePlayerVM vm = player(transpile("", "", connection(3, photo("game", "Triangle", "null"))
				+ connection(4, "\"game\": { \"type\": \"timer\", \"seconds\": 5 }")), 1, 1);
		vm.run(1);
		//No threshold means the editor's default
		assertEquals(List.of("NoState", "Timer 5 3", "PhotoCheck https://m/a/ [Triangle>=0.8=2]"), vm.calls);
	}

	@Test
	public void testButtonLabelsComeFromEveryTransition() throws Exception {
		FakePlayerVM vm = player(transpile("", "",
				connection(3, "\"game\": { \"type\": \"buttonPress\", \"buttons\": [{ \"number\": 1, \"label\": \"Say \\\"yes\\\"\" }] }")
				+ connection(4, "\"game\": { \"type\": \"buttonPress\", \"buttons\": [{ \"number\": 3, \"label\": \"No\" }] }")), 1, 1);
		vm.run(1);
		assertEquals(List.of("NoState", "SingleButtonPress [1=2, 3=3] [Say \"yes\", Green Button, No, Black Button]"), vm.calls);
	}

	@Test
	public void testVariablesChangeAndDecideTransitions() throws Exception {
		String game = transpile("""
				{ "name": "score", "type": "number", "defaultValue": "1" },
				{ "name": "word", "type": "string", "defaultValue": "a \\"b\\"" },
				{ "name": "done", "type": "boolean", "defaultValue": "false" }""", """
				"game": { "globalVariables": [
				  { "variableName": "score", "operator": "+=", "value": "2" },
				  { "variableName": "word", "operator": "=", "value": "\\"x\\"" },
				  { "variableName": "expression", "operator": "", "value": "done = score > 2" } ] }""",
				connection(3, """
				"game": { "type": "globalVariable", "conditions": [
				  { "variableName": "score", "operator": "==", "value": "3", "logicalOperator": "&&" },
				  { "variableName": "expression", "operator": "", "value": "done && word == \\"x\\"", "logicalOperator": "&&" } ] }""")
				+ connection(4, """
				"game": { "type": "globalVariable", "conditions": [
				  { "variableName": "expression", "operator": "", "value": "!done", "logicalOperator": "||" } ] }"""));

		FakePlayerVM vm = player(game, 1, 1);
		assertEquals("a \"b\"", vm.eval("FSMGame.word"));
		assertEquals(2, vm.run(1));
		assertEquals("x", vm.eval("FSMGame.word"));
		assertEquals(Boolean.TRUE, vm.eval("FSMGame.done"));
	}
}
