package org.wlcp.wlcptranspiler.dto;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonSubTypes.Type;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

/**
 * A game from the new editor (wlcp-api: EditorGameDtos.GameDetail), with only
 * the parts the transpiler needs. Outputs and inputs are keyed by scope:
 * "game", "team-1" or "team-1-player-2".
 */
public record EditorGameDto(String id, int teamCount, int playerCount, Diagram diagram) {

	public record Diagram(List<State> states, List<Connection> connections) {
	}

	@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "kind")
	@JsonSubTypes({ @Type(value = Start.class, name = "start"), @Type(value = Output.class, name = "output") })
	public sealed interface State {
		String id();
	}

	public record Start(String id, List<GlobalVariable> globalVariables) implements State {
	}

	public record Output(String id, String label, Map<String, OutputSettings> outputs) implements State {
	}

	/** Type is "number", "string" or "boolean". */
	public record GlobalVariable(String name, String type, String defaultValue) {
	}

	/** Anything the scope doesn't output is null. */
	public record OutputSettings(String displayText, Photo displayPhoto, Media playSound, Media playVideo,
			List<VariableChange> globalVariables) {
	}

	public record Photo(String url, int scale) {
	}

	public record Media(String url) {
	}

	/** The variable "expression" has no operator: its value is the whole expression. */
	public record VariableChange(String variableName, String operator, String value) {
	}

	/** Source and target are state ids. Transition is null when the connection has none. */
	public record Connection(String id, String source, String target, Transition transition) {
	}

	public record Transition(Map<String, TransitionInput> inputs) {
	}

	@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
	@JsonSubTypes({ @Type(value = ButtonPress.class, name = "buttonPress"),
			@Type(value = ColorSequence.class, name = "colorSequence"),
			@Type(value = TextEntry.class, name = "textEntry"),
			@Type(value = PhotoCheck.class, name = "photoCheck"), @Type(value = Timer.class, name = "timer"),
			@Type(value = Random.class, name = "random"),
			@Type(value = VariableConditions.class, name = "globalVariable") })
	public sealed interface TransitionInput {
	}

	/** Only the buttons that follow this transition. */
	public record ButtonPress(List<Button> buttons) implements TransitionInput {
	}

	/** Buttons are numbered 1 to 4: red, green, blue, black. */
	public record Button(int number, String label) {
	}

	/** An empty sequence means any sequence no other transition uses. */
	public record ColorSequence(List<List<Integer>> sequences) implements TransitionInput {
	}

	/** An empty entry means any text no other transition uses. */
	public record TextEntry(List<String> entries) implements TransitionInput {
	}

	/**
	 * A photo the image model at modelUrl scores at least threshold (0 to 1) for targetClass.
	 * An empty targetClass means any photo no other transition matches.
	 */
	public record PhotoCheck(String modelUrl, String targetClass, Double threshold) implements TransitionInput {
	}

	public record Timer(int seconds) implements TransitionInput {
	}

	/** Probability is from 0 to 1, and only used while locked. */
	public record Random(double probability, boolean locked) implements TransitionInput {
	}

	public record VariableConditions(List<Condition> conditions) implements TransitionInput {
	}

	/** logicalOperator joins a condition to the next one, so the last one's isn't used. */
	public record Condition(String variableName, String operator, String value, String logicalOperator) {
	}
}
