package org.wlcp.wlcptranspiler.transpiler;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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
import org.wlcp.wlcptranspiler.transpiler.helper.TranspilerHelpers;

/** Builds the parts of a GameDto that tests need. */
public final class Games {

	public static final String GAME_WIDE = "Game Wide";

	private Games() {
	}

	public static GameDto game(int teams, int playersPerTeam, State... states) {
		GameDto game = new GameDto();
		game.gameId = "game";
		game.teamCount = teams;
		game.playersPerTeam = playersPerTeam;
		game.states = new ArrayList<>(Arrays.asList(states));
		game.connections = new ArrayList<>();
		game.transitions = new ArrayList<>();
		return game;
	}

	/** The transition may be null. */
	public static Connection connect(GameDto game, State from, State to, Transition transition) {
		Connection connection = connection(from, to);
		game.connections.add(connection);
		if(transition != null) {
			transition.transitionId = connection.connectionId + "_transition";
			transition.connection = connection;
			connection.transition = transition;
			game.transitions.add(transition);
		}
		return connection;
	}

	public static Connection connection(State from, State to) {
		Connection connection = new Connection();
		connection.connectionId = from.stateId + "-" + to.stateId;
		connection.connectionFrom = from;
		connection.connectionTo = to;
		return connection;
	}

	/** Transitions leaving one state: the first goes to the first of the states, and so on. */
	public static Map<Connection, Transition> leaving(List<OutputState> states, Transition... transitions) {
		StartState from = start();
		Map<Connection, Transition> leaving = new LinkedHashMap<>();
		for(int i = 0; i < transitions.length; i++) {
			leaving.put(connection(from, states.get(i)), transitions[i]);
		}
		return leaving;
	}

	public static StartState start(GlobalVariable... variables) {
		StartState state = new StartState();
		state.stateId = "start";
		state.stateType = StateType.START_STATE;
		state.globalVariables = new ArrayList<>(Arrays.asList(variables));
		return state;
	}

	public static GlobalVariable variable(String name, String type, String defaultValue) {
		GlobalVariable variable = new GlobalVariable();
		variable.name = name;
		variable.type = type;
		variable.defaultValue = defaultValue;
		return variable;
	}

	/** A state that outputs nothing. */
	public static OutputState output(String id) {
		OutputState state = new OutputState();
		state.stateId = id;
		state.stateType = StateType.OUTPUT_STATE;
		state.displayText = new HashMap<>();
		state.pictureOutputs = new HashMap<>();
		state.soundOutputs = new HashMap<>();
		state.videoOutputs = new HashMap<>();
		state.globalVariables = new HashMap<>();
		return state;
	}

	public static OutputState text(String id, String scope, String text) {
		OutputState state = output(id);
		state.displayText.put(scope, text);
		return state;
	}

	public static PictureOutput picture(String url, int scale) {
		PictureOutput picture = new PictureOutput();
		picture.url = url;
		picture.scale = scale;
		return picture;
	}

	public static SoundOutput sound(String url) {
		SoundOutput sound = new SoundOutput();
		sound.url = url;
		return sound;
	}

	public static VideoOutput video(String url) {
		VideoOutput video = new VideoOutput();
		video.url = url;
		return video;
	}

	public static GlobalVariableOutput changes(GlobalVariableOutputModifier... changes) {
		GlobalVariableOutput output = new GlobalVariableOutput();
		output.globalVariableOutputModifiers = new ArrayList<>(Arrays.asList(changes));
		return output;
	}

	public static GlobalVariableOutputModifier change(String variable, String operator, String value) {
		GlobalVariableOutputModifier change = new GlobalVariableOutputModifier();
		change.variableName = variable;
		change.operator = operator;
		change.value = value;
		return change;
	}

	/** A transition with no input set. */
	public static Transition transition() {
		return TranspilerHelpers.createEmptyTransition().values().iterator().next();
	}

	/** Buttons are the numbers that follow this transition, such as "13". */
	public static Transition buttons(String scope, String buttons) {
		SingleButtonPress press = new SingleButtonPress();
		press.setButton1(buttons.contains("1"));
		press.setButton1Label("Red");
		press.setButton2(buttons.contains("2"));
		press.setButton2Label("Green");
		press.setButton3(buttons.contains("3"));
		press.setButton3Label("Blue");
		press.setButton4(buttons.contains("4"));
		press.setButton4Label("Black");
		Transition transition = transition();
		transition.singleButtonPresses.put(scope, press);
		return transition;
	}

	public static Transition sequences(String scope, String... sequences) {
		SequenceButtonPress press = new SequenceButtonPress();
		press.scope = scope;
		press.sequences = new ArrayList<>(Arrays.asList(sequences));
		Transition transition = transition();
		transition.sequenceButtonPresses.put(scope, press);
		return transition;
	}

	public static Transition keyboard(String scope, String... entries) {
		KeyboardInput input = new KeyboardInput();
		input.scope = scope;
		input.keyboardInputs = new ArrayList<>(Arrays.asList(entries));
		Transition transition = transition();
		transition.keyboardInputs.put(scope, input);
		return transition;
	}

	public static Transition photo(String scope, String modelUrl, String targetClass, Double threshold) {
		PhotoCheck check = new PhotoCheck();
		check.modelUrl = modelUrl;
		check.targetClass = targetClass;
		check.threshold = threshold;
		Transition transition = transition();
		transition.photoChecks.put(scope, check);
		return transition;
	}

	public static Transition timer(String scope, int seconds) {
		TimerDuration duration = new TimerDuration();
		duration.duration = seconds;
		Transition transition = transition();
		transition.timerDurations.put(scope, duration);
		return transition;
	}

	public static Transition random(String scope, boolean enabled, Double probability) {
		Randoms random = new Randoms();
		random.randomEnabled = enabled;
		random.randomProbability = probability;
		Transition transition = transition();
		transition.randoms.put(scope, random);
		return transition;
	}

	public static Transition conditions(String scope, GlobalVariableInputModifier... conditions) {
		GlobalVariableInput input = new GlobalVariableInput();
		input.scope = scope;
		input.globalVariableInputModifiers = new ArrayList<>(Arrays.asList(conditions));
		Transition transition = transition();
		transition.globalVariables.put(scope, input);
		return transition;
	}

	/** The logical operator joins this to the next condition, and is empty on the last. */
	public static GlobalVariableInputModifier condition(String variable, String operator, String value, String logicalOperator) {
		GlobalVariableInputModifier condition = new GlobalVariableInputModifier();
		condition.variableName = variable;
		condition.operator = operator;
		condition.value = value;
		condition.logicalOperator = logicalOperator;
		return condition;
	}
}
