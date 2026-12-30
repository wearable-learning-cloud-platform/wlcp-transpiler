package org.wlcp.wlcptranspiler.transpiler.helper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.wlcp.wlcptranspiler.dto.EditorGameDto;
import org.wlcp.wlcptranspiler.dto.GameDto;
import org.wlcp.wlcptranspiler.dto.GameDto.Connection;
import org.wlcp.wlcptranspiler.dto.GameDto.GlobalVariable;
import org.wlcp.wlcptranspiler.dto.GameDto.GlobalVariableInput;
import org.wlcp.wlcptranspiler.dto.GameDto.GlobalVariableInputModifier;
import org.wlcp.wlcptranspiler.dto.GameDto.GlobalVariableOutput;
import org.wlcp.wlcptranspiler.dto.GameDto.GlobalVariableOutputModifier;
import org.wlcp.wlcptranspiler.dto.GameDto.KeyboardInput;
import org.wlcp.wlcptranspiler.dto.GameDto.OutputState;
import org.wlcp.wlcptranspiler.dto.GameDto.PhotoCheck;
import org.wlcp.wlcptranspiler.dto.GameDto.PictureOutput;
import org.wlcp.wlcptranspiler.dto.GameDto.Randoms;
import org.wlcp.wlcptranspiler.dto.GameDto.SequenceButtonPress;
import org.wlcp.wlcptranspiler.dto.GameDto.SingleButtonPress;
import org.wlcp.wlcptranspiler.dto.GameDto.SoundOutput;
import org.wlcp.wlcptranspiler.dto.GameDto.StartState;
import org.wlcp.wlcptranspiler.dto.GameDto.State;
import org.wlcp.wlcptranspiler.dto.GameDto.StateType;
import org.wlcp.wlcptranspiler.dto.GameDto.TimerDuration;
import org.wlcp.wlcptranspiler.dto.GameDto.Transition;
import org.wlcp.wlcptranspiler.dto.GameDto.VideoOutput;

/**
 * Turns a game from the new editor into the GameDto the transpiler works on.
 * Scopes with nothing set are left out, as the old editor did, since the
 * transpiler takes a scope being there to mean it is used.
 */
public final class EditorGameConverter {

	private static final Pattern SCOPE = Pattern.compile("team-(\\d+)(?:-player-(\\d+))?");

	private static final String[] DEFAULT_BUTTON_LABELS = { "Red Button", "Green Button", "Blue Button", "Black Button" };

	/** Where a change or condition holds a whole expression instead of naming a variable. */
	private static final String EXPRESSION = "expression";

	/** The script keeps its own state in the same object as the variables. */
	private static final Pattern RESERVED_NAME = Pattern.compile("expression|true|false|null|gameInstanceId|team|player|playerVM|running|state|oldState"
			+ "|start|stateMachine|(?:START|OUTPUT)_STATE_\\d+");

	private static final Pattern NUMBER = Pattern.compile("[+-]?(?:\\d+\\.?\\d*|\\.\\d+)(?:[eE][+-]?\\d+)?");

	private EditorGameConverter() {
	}

	public static GameDto convert(EditorGameDto editorGame) {
		GameDto game = new GameDto();
		game.gameId = editorGame.id();
		game.teamCount = editorGame.teamCount();
		game.playersPerTeam = editorGame.playerCount();
		game.states = new ArrayList<>();
		game.connections = new ArrayList<>();
		game.transitions = new ArrayList<>();

		//The transpiler finds states by reference, so connections have to share these
		Map<String, State> states = new HashMap<>();
		Map<String, String> names = new HashMap<>();
		Map<String, String> variables = variableTypes(editorGame.diagram().states());
		for(EditorGameDto.State editorState : editorGame.diagram().states()) {
			State state = editorState instanceof EditorGameDto.Start start ? startState(start) : outputState((EditorGameDto.Output) editorState, variables);
			names.put(state.stateId, stateName(editorState));
			game.states.add(state);
			states.put(state.stateId, state);
		}

		Map<String, String[]> buttonLabels = buttonLabels(editorGame.diagram().connections());
		Map<String, List<EditorGameDto.Random>> randoms = randoms(editorGame.diagram().connections());
		for(EditorGameDto.Connection editorConnection : editorGame.diagram().connections()) {
			Connection connection = new Connection();
			connection.connectionId = editorConnection.id();
			connection.connectionFrom = states.get(editorConnection.source());
			connection.connectionTo = states.get(editorConnection.target());
			game.connections.add(connection);
			if(editorConnection.transition() != null) {
				connection.transition = transition(editorConnection, buttonLabels, randoms, variables,
						"The transition from " + names.get(editorConnection.source()) + " to " + names.get(editorConnection.target()));
				connection.transition.connection = connection;
				game.transitions.add(connection.transition);
			}
		}
		return game;
	}

	/** The type of each variable, by name. */
	private static Map<String, String> variableTypes(List<EditorGameDto.State> states) {
		Map<String, String> types = new HashMap<>();
		for(EditorGameDto.State state : states) {
			if(state instanceof EditorGameDto.Start start) {
				start.globalVariables().forEach(variable -> types.put(variable.name(), variable.type().toUpperCase(Locale.ROOT)));
			}
		}
		return types;
	}

	private static String stateName(EditorGameDto.State state) {
		if(state instanceof EditorGameDto.Output output) {
			return "state \"" + (hasText(output.label()) ? output.label() : output.id()) + "\"";
		}
		return "the Start state";
	}

	private static StartState startState(EditorGameDto.Start start) {
		StartState state = new StartState();
		state.stateId = start.id();
		state.stateType = StateType.START_STATE;
		state.globalVariables = new ArrayList<>();
		for(EditorGameDto.GlobalVariable editorVariable : start.globalVariables()) {
			GlobalVariable variable = new GlobalVariable();
			variable.name = variableName(editorVariable.name());
			variable.type = editorVariable.type().toUpperCase(Locale.ROOT);
			variable.defaultValue = defaultValue(variable.name, variable.type, editorVariable.defaultValue());
			state.globalVariables.add(variable);
		}
		return state;
	}

	private static String variableName(String name) {
		if(name == null || !VariableExpressions.isVariableName(name)) {
			throw new InvalidGameException("The variable name \"" + name + "\" can only have letters, digits and _, and can't start with a digit");
		}
		if(RESERVED_NAME.matcher(name).matches()) {
			throw new InvalidGameException("The variable name \"" + name + "\" is used by the game itself, so the variable needs another name");
		}
		return name;
	}

	/** Numbers and booleans are written as they are, so they have to be valid. */
	private static String defaultValue(String name, String type, String value) {
		if(type.equals("NUMBER")) {
			String number = hasText(value) ? value.trim() : "0";
			if(!NUMBER.matcher(number).matches()) {
				throw new InvalidGameException("The default value of \"" + name + "\" has to be a number, not \"" + value + "\"");
			}
			//JavaScript takes a leading 0 to mean base 8
			return number.replaceFirst("^([+-]?)0+(?=\\d)", "$1");
		}
		if(type.equals("BOOLEAN")) {
			String bool = hasText(value) ? value.trim().toLowerCase(Locale.ROOT) : "false";
			if(!bool.equals("true") && !bool.equals("false")) {
				throw new InvalidGameException("The default value of \"" + name + "\" has to be true or false, not \"" + value + "\"");
			}
			return bool;
		}
		return value == null ? "" : TranspilerHelpers.EscapeStringLiteral(value);
	}

	private static OutputState outputState(EditorGameDto.Output output, Map<String, String> variables) {
		String where = "In " + stateName(output) + ", ";
		OutputState state = new OutputState();
		state.stateId = output.id();
		state.stateType = StateType.OUTPUT_STATE;
		state.description = output.label();
		state.displayText = new HashMap<>();
		state.pictureOutputs = new HashMap<>();
		state.soundOutputs = new HashMap<>();
		state.videoOutputs = new HashMap<>();
		state.globalVariables = new HashMap<>();
		output.outputs().forEach((editorScope, settings) -> {
			String scope = scope(editorScope);
			if(settings.displayText() != null && !settings.displayText().isEmpty()) {
				checkEvals(settings.displayText(), where);
				state.displayText.put(scope, settings.displayText());
			}
			if(settings.displayPhoto() != null && hasText(settings.displayPhoto().url())) {
				PictureOutput picture = new PictureOutput();
				picture.url = TranspilerHelpers.EscapeStringLiteral(settings.displayPhoto().url());
				picture.scale = settings.displayPhoto().scale();
				state.pictureOutputs.put(scope, picture);
			}
			if(settings.playSound() != null && hasText(settings.playSound().url())) {
				SoundOutput sound = new SoundOutput();
				sound.url = TranspilerHelpers.EscapeStringLiteral(settings.playSound().url());
				state.soundOutputs.put(scope, sound);
			}
			if(settings.playVideo() != null && hasText(settings.playVideo().url())) {
				VideoOutput video = new VideoOutput();
				video.url = TranspilerHelpers.EscapeStringLiteral(settings.playVideo().url());
				state.videoOutputs.put(scope, video);
			}
			List<GlobalVariableOutputModifier> changes = changes(settings.globalVariables(), variables, where);
			if(!changes.isEmpty()) {
				GlobalVariableOutput variableOutput = new GlobalVariableOutput();
				variableOutput.scope = scope;
				variableOutput.globalVariableOutputModifiers = changes;
				state.globalVariables.put(scope, variableOutput);
			}
		});
		return state;
	}

	/** Player VMs look up each $eval() as FSMGame.name. */
	private static void checkEvals(String text, String where) {
		for(String eval : TranspilerHelpers.GetEvals(text)) {
			String lookup = "FSMGame." + eval;
			if(!VariableExpressions.isValidScript(lookup) || !VariableExpressions.unknownNames(lookup, List.of()).isEmpty()) {
				throw new InvalidGameException(where + "$eval(" + eval + ") has to name one variable");
			}
		}
	}

	private static List<GlobalVariableOutputModifier> changes(List<EditorGameDto.VariableChange> changes, Map<String, String> variables, String where) {
		List<GlobalVariableOutputModifier> modifiers = new ArrayList<>();
		if(changes == null) {
			return modifiers;
		}
		for(EditorGameDto.VariableChange change : changes) {
			//Rows the author hasn't picked a variable for
			if(!hasText(change.variableName())) {
				continue;
			}
			String value = value(change.variableName(), change.value(), variables, where);
			if(!change.variableName().equals(EXPRESSION) && !"**=".equals(change.operator())) {
				checkScript("FSMGame." + change.variableName() + " " + change.operator() + " " + reference(value, variables), change.variableName(), where);
			}
			GlobalVariableOutputModifier modifier = new GlobalVariableOutputModifier();
			modifier.variableName = change.variableName();
			modifier.operator = change.operator();
			//The transpiler puts this inside a string, for the player VM to run
			modifier.value = TranspilerHelpers.EscapeStringLiteral(value);
			modifiers.add(modifier);
		}
		return modifiers;
	}

	/** The value as JavaScript. Text for a string variable doesn't need quotes. */
	private static String value(String variable, String value, Map<String, String> variables, String where) {
		boolean expression = variable.equals(EXPRESSION);
		if(!expression && !variables.containsKey(variable)) {
			throw new InvalidGameException(where + "\"" + variable + "\" isn't one of the game's variables");
		}
		String text = value == null ? "" : value.trim();
		if(!expression && variables.get(variable).equals("STRING") && !VariableExpressions.isTextExpression(text, variables.keySet())) {
			return "\"" + TranspilerHelpers.EscapeStringLiteral(text) + "\"";
		}
		if(text.isEmpty()) {
			throw new InvalidGameException(where + "\"" + variable + "\" has no value");
		}
		Set<String> unknown = VariableExpressions.unknownNames(text, variables.keySet());
		if(!unknown.isEmpty()) {
			throw new InvalidGameException(where + "\"" + unknown.iterator().next() + "\" isn't one of the game's variables. Text needs quotes around it");
		}
		//An expression can be several statements
		String script = reference(text, variables);
		checkScript(expression ? script : "(" + script + "\n)", variable, where);
		return text;
	}

	private static String reference(String expression, Map<String, String> variables) {
		return VariableExpressions.replaceVariables(expression, variables.keySet(), name -> "FSMGame." + name);
	}

	private static void checkScript(String script, String variable, String where) {
		if(!VariableExpressions.isValidScript(script)) {
			throw new InvalidGameException(where + (variable.equals(EXPRESSION) ? "an expression" : "the value or operator for \"" + variable + "\"")
					+ " isn't valid" + (script.contains("**") ? ". Use Math.pow(a, b) instead of a ** b" : ""));
		}
	}

	private static Transition transition(EditorGameDto.Connection connection, Map<String, String[]> buttonLabels, Map<String, List<EditorGameDto.Random>> allRandoms,
			Map<String, String> variables, String name) {
		Transition transition = new Transition();
		transition.transitionId = connection.id() + "_transition";
		transition.singleButtonPresses = new HashMap<>();
		transition.sequenceButtonPresses = new HashMap<>();
		transition.keyboardInputs = new HashMap<>();
		transition.photoChecks = new HashMap<>();
		transition.timerDurations = new HashMap<>();
		transition.randoms = new HashMap<>();
		transition.globalVariables = new HashMap<>();
		connection.transition().inputs().forEach((editorScope, input) -> {
			String scope = scope(editorScope);
			if(input instanceof EditorGameDto.ButtonPress press && !press.buttons().isEmpty()) {
				transition.singleButtonPresses.put(scope, buttonPress(press, buttonLabels.get(scopeKey(connection, editorScope))));
			} else if(input instanceof EditorGameDto.ColorSequence colors && !colors.sequences().isEmpty()) {
				SequenceButtonPress sequences = new SequenceButtonPress();
				sequences.scope = scope;
				sequences.sequences = new ArrayList<>();
				for(List<Integer> sequence : colors.sequences()) {
					StringBuilder buttons = new StringBuilder();
					sequence.forEach(buttons::append);
					sequences.sequences.add(buttons.toString());
				}
				transition.sequenceButtonPresses.put(scope, sequences);
			} else if(input instanceof EditorGameDto.TextEntry text && !text.entries().isEmpty()) {
				KeyboardInput keyboardInput = new KeyboardInput();
				keyboardInput.scope = scope;
				keyboardInput.keyboardInputs = text.entries();
				transition.keyboardInputs.put(scope, keyboardInput);
			} else if(input instanceof EditorGameDto.PhotoCheck photo && hasText(photo.modelUrl())) {
				PhotoCheck photoCheck = new PhotoCheck();
				photoCheck.modelUrl = photo.modelUrl();
				photoCheck.targetClass = photo.targetClass();
				photoCheck.threshold = photo.threshold();
				transition.photoChecks.put(scope, photoCheck);
			} else if(input instanceof EditorGameDto.Timer timer) {
				TimerDuration duration = new TimerDuration();
				duration.duration = timer.seconds();
				transition.timerDurations.put(scope, duration);
			} else if(input instanceof EditorGameDto.Random random) {
				Randoms randoms = new Randoms();
				randoms.randomEnabled = true;
				randoms.randomProbability = randomProbability(random, allRandoms.get(scopeKey(connection, editorScope)));
				transition.randoms.put(scope, randoms);
			} else if(input instanceof EditorGameDto.VariableConditions conditions) {
				//Leaves out rows the author hasn't picked a variable for
				List<EditorGameDto.Condition> used = conditions.conditions().stream().filter(condition -> hasText(condition.variableName())).toList();
				if(!used.isEmpty()) {
					transition.globalVariables.put(scope, conditions(scope, used, variables, name + ": "));
				}
			}
		});
		return transition;
	}

	/**
	 * The labels of all four buttons, for each state and scope. The new editor
	 * keeps a label with the transition its button follows, but the transpiler
	 * takes all four from one transition, so each gets the same full set.
	 */
	private static Map<String, String[]> buttonLabels(List<EditorGameDto.Connection> connections) {
		Map<String, String[]> labels = new HashMap<>();
		for(EditorGameDto.Connection connection : connections) {
			if(connection.transition() == null) {
				continue;
			}
			connection.transition().inputs().forEach((scope, input) -> {
				if(input instanceof EditorGameDto.ButtonPress press) {
					String[] scopeLabels = labels.computeIfAbsent(scopeKey(connection, scope), key -> DEFAULT_BUTTON_LABELS.clone());
					for(EditorGameDto.Button button : press.buttons()) {
						if(button.label() != null) {
							scopeLabels[button.number() - 1] = TranspilerHelpers.EscapeStringLiteral(button.label());
						}
					}
				}
			});
		}
		return labels;
	}

	/** The random transitions leaving each state, for each scope. */
	private static Map<String, List<EditorGameDto.Random>> randoms(List<EditorGameDto.Connection> connections) {
		Map<String, List<EditorGameDto.Random>> randoms = new HashMap<>();
		for(EditorGameDto.Connection connection : connections) {
			if(connection.transition() == null) {
				continue;
			}
			connection.transition().inputs().forEach((scope, input) -> {
				if(input instanceof EditorGameDto.Random random) {
					randoms.computeIfAbsent(scopeKey(connection, scope), key -> new ArrayList<>()).add(random);
				}
			});
		}
		return randoms;
	}

	/**
	 * The probability the new editor shows, so this has to match its randomShare.
	 * Locked transitions keep their own and unlocked ones split what is left. When
	 * every other transition is locked, this one gets what is left either way.
	 */
	private static double randomProbability(EditorGameDto.Random random, List<EditorGameDto.Random> all) {
		List<EditorGameDto.Random> others = new ArrayList<>(all);
		others.remove(random);
		double othersLocked = others.stream().filter(EditorGameDto.Random::locked).mapToDouble(EditorGameDto.Random::probability).sum();
		long othersUnlocked = others.stream().filter(other -> !other.locked()).count();
		boolean getsTheRest = !others.isEmpty() && othersUnlocked == 0;
		if(random.locked() && !getsTheRest) {
			return random.probability();
		}
		return Math.max(0, 1 - othersLocked) / (othersUnlocked + 1);
	}

	/** Transitions leaving the same state for the same scope share a key. */
	private static String scopeKey(EditorGameDto.Connection connection, String scope) {
		return scope + " " + connection.source();
	}

	private static SingleButtonPress buttonPress(EditorGameDto.ButtonPress press, String[] labels) {
		SingleButtonPress buttons = new SingleButtonPress();
		buttons.button1 = hasButton(press, 1);
		buttons.button1Label = labels[0];
		buttons.button2 = hasButton(press, 2);
		buttons.button2Label = labels[1];
		buttons.button3 = hasButton(press, 3);
		buttons.button3Label = labels[2];
		buttons.button4 = hasButton(press, 4);
		buttons.button4Label = labels[3];
		return buttons;
	}

	private static boolean hasButton(EditorGameDto.ButtonPress press, int number) {
		return press.buttons().stream().anyMatch(button -> button.number() == number);
	}

	private static GlobalVariableInput conditions(String scope, List<EditorGameDto.Condition> conditions, Map<String, String> variables, String where) {
		GlobalVariableInput input = new GlobalVariableInput();
		input.scope = scope;
		input.globalVariableInputModifiers = new ArrayList<>();
		for(int i = 0; i < conditions.size(); i++) {
			EditorGameDto.Condition condition = conditions.get(i);
			GlobalVariableInputModifier modifier = new GlobalVariableInputModifier();
			modifier.variableName = condition.variableName();
			modifier.operator = condition.operator();
			modifier.value = value(condition.variableName(), condition.value(), variables, where);
			if(!modifier.variableName.equals(EXPRESSION)) {
				checkScript("(FSMGame." + modifier.variableName + " " + modifier.operator + " " + reference(modifier.value, variables) + "\n)", modifier.variableName, where);
			}
			//The transpiler writes every operator, but the last condition has nothing to join
			modifier.logicalOperator = i == conditions.size() - 1 ? "" : condition.logicalOperator();
			if(i < conditions.size() - 1 && !hasText(modifier.logicalOperator)) {
				throw new InvalidGameException(where + "the conditions need \"and\" or \"or\" between them");
			}
			input.globalVariableInputModifiers.add(modifier);
		}
		return input;
	}

	/** "game" is "Game Wide", "team-1" is "Team 1", "team-1-player-2" is "Team 1 Player 2". */
	private static String scope(String scope) {
		if(scope.equals("game")) {
			return "Game Wide";
		}
		Matcher matcher = SCOPE.matcher(scope);
		if(!matcher.matches()) {
			throw new InvalidGameException("Unknown scope: " + scope);
		}
		return "Team " + matcher.group(1) + (matcher.group(2) == null ? "" : " Player " + matcher.group(2));
	}

	private static boolean hasText(String value) {
		return value != null && !value.isBlank();
	}
}
