package org.wlcp.wlcptranspiler.transpiler.helper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.wlcp.wlcptranspiler.dto.GameDto.Connection;
import org.wlcp.wlcptranspiler.dto.GameDto.GlobalVariableInput;
import org.wlcp.wlcptranspiler.dto.GameDto.KeyboardInput;
import org.wlcp.wlcptranspiler.dto.GameDto.OutputState;
import org.wlcp.wlcptranspiler.dto.GameDto.PhotoCheck;
import org.wlcp.wlcptranspiler.dto.GameDto.Randoms;
import org.wlcp.wlcptranspiler.dto.GameDto.SequenceButtonPress;
import org.wlcp.wlcptranspiler.dto.GameDto.SingleButtonPress;
import org.wlcp.wlcptranspiler.dto.GameDto.State;
import org.wlcp.wlcptranspiler.dto.GameDto.TimerDuration;
import org.wlcp.wlcptranspiler.dto.GameDto.Transition;

public class TranspilerHelpers {
	
	private static final Pattern EVAL = Pattern.compile("\\$eval\\(([^)]*)\\)");
	
	public static List<Connection> GetFromConnections(List<Connection> connections, State state) {
		List<Connection> fromConnections = new ArrayList<Connection>();
		for(Connection connection : connections) {
			if(connection.getConnectionFrom().getStateId().equals(state.getStateId())) {
				fromConnections.add(connection);
			}
		}
		return fromConnections;
	}
	
	public static Transition GetConnectionTransition(List<Transition> transitions, Connection connection) {
		for(Transition transition : transitions) {
			if(transition.getConnection().getConnectionId().equals(connection.getConnectionId())) {
				return transition;
			}
		}
		return null;
	}
	
	public static State GetToState(List<OutputState> outputStates, Connection connection) {
		for(State state : outputStates) {
			if(state.getStateId().equals(connection.getConnectionTo().getStateId())) {
				return state;
			}
		}
		return null;
	}
	
	public static Map<Connection, Transition> createEmptyTransition() {
		Transition transition = new Transition();
		transition.singleButtonPresses = new HashMap<String, SingleButtonPress>();
		transition.sequenceButtonPresses = new HashMap<String, SequenceButtonPress>();
		transition.keyboardInputs = new HashMap<String, KeyboardInput>();
		transition.photoChecks = new HashMap<String, PhotoCheck>();
		transition.timerDurations = new HashMap<String, TimerDuration>();
		transition.randoms = new HashMap<String, Randoms>();
		transition.globalVariables = new HashMap<String, GlobalVariableInput>();
		HashMap<Connection, Transition> connectionTransitions = new HashMap<Connection, Transition>(); 
		connectionTransitions.put(new Connection(), transition);
		return connectionTransitions;
	}
	
	public static boolean stateContainsScope(String scope, OutputState state) {
		if(state.getDisplayText().containsKey(scope) || state.getPictureOutputs().containsKey(scope) || state.getSoundOutputs().containsKey(scope) || state.getVideoOutputs().containsKey(scope) || state.getGlobalVariables().containsKey(scope)) {
			return true;
		}
		return false;
	}
	
	public static boolean transitionContainsScope(String scope, Transition transition) {
		if(transition.getSingleButtonPresses().containsKey(scope) || transition.getSequenceButtonPresses().containsKey(scope) || transition.getKeyboardInputs().containsKey(scope) || transition.getPhotoChecks().containsKey(scope) || transition.getTimerDurations().containsKey(scope) || transition.getRandoms().containsKey(scope) || transition.getGlobalVariables().containsKey(scope)) {
			return true;
		}
		return false;
	}
	
	public static boolean stateContainsNoScopes(OutputState state) {
		if(state.getDisplayText().size() == 0 && state.getPictureOutputs().size() == 0 && state.getSoundOutputs().size() == 0 && state.getVideoOutputs().size() == 0 && state.getGlobalVariables().size() == 0) {
			return true;
		}
		return false;
	}
	
	public static boolean transitionConatainsNoScopes(Transition transition) {
		if(transition.getSingleButtonPresses().size() == 0 && transition.getSequenceButtonPresses().size() == 0 && transition.getKeyboardInputs().size() == 0 && transition.getPhotoChecks().size() == 0 && transition.getTimerDurations().size() == 0 && transition.getRandoms().size() == 0 && transition.getGlobalVariables().size() == 0) {
			return true;
		}
		return false;
	}
	
	public static List<String> GenerateScope(int teams, int playersPerTeam) {
		
		List<String> scope = new ArrayList<String>();

		//Add game wide
		scope.add("Game Wide");
		
		//Add the teams
		for(int i = 0; i < teams; i++) {
			scope.add("Team " + (i + 1));
		}
		
		//Add the players
		for(int i = 0; i < teams; i++) {
			for(int n = 0; n < playersPerTeam; n++) {
				scope.add("Team " + (i + 1) + " Player " + (n + 1));
			}
		}
		return scope;
	}
	
	public static String ReplaceEscapeSequences(String input) {
		String returnString = input;
		returnString = returnString.replace("\\", "\\\\");
		returnString = returnString.replace("\"", "\\\"");
		returnString = returnString.replace("\'", "\\\'");
		returnString = returnString.replace("\n", "\\n");
		returnString = returnString.replace("\r", "\\r");
		returnString = EscapeLineSeparators(returnString);
		return evaluate(returnString);
	}
	
	/** Makes text safe to put between double quotes. Unlike ReplaceEscapeSequences, leaves $eval() alone. */
	public static String EscapeStringLiteral(String input) {
		return EscapeLineSeparators(input.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r"));
	}
	
	/** Invisible characters that also end a line in JavaScript, so they can't be in a string. */
	private static String EscapeLineSeparators(String input) {
		return input.replace("\u2028", "\\u2028").replace("\u2029", "\\u2029");
	}
	
	/** What text that is already between double quotes stands for. The reverse of EscapeStringLiteral. */
	public static String UnescapeStringLiteral(String input) {
		StringBuilder result = new StringBuilder();
		for(int i = 0; i < input.length(); i++) {
			char c = input.charAt(i);
			if(c != '\\' || i == input.length() - 1) {
				result.append(c);
				continue;
			}
			c = input.charAt(++i);
			if(c == 'u' && input.substring(i + 1).matches("(?s)[0-9a-fA-F]{4}.*")) {
				result.append((char) Integer.parseInt(input.substring(i + 1, i + 5), 16));
				i += 4;
			} else {
				result.append(c == 'n' ? '\n' : c == 'r' ? '\r' : c == 't' ? '\t' : c);
			}
		}
		return result.toString();
	}
	
	/** The names in the text's $eval()s. Only the first word is used, and empty ones are just text. */
	public static List<String> GetEvals(String input) {
		List<String> evals = new ArrayList<String>();
		Matcher matcher = EVAL.matcher(input);
		while(matcher.find()) {
			if(!matcher.group(1).isBlank()) {
				evals.add(EvalName(matcher.group(1)));
			}
		}
		return evals;
	}
	
	private static String EvalName(String eval) {
		return eval.trim().split(" ")[0];
	}
	
	private static String evaluate(String input) {
		return EVAL.matcher(input).replaceAll(eval -> Matcher.quoteReplacement(eval.group(1).isBlank() ? eval.group()
				: "\" + this.playerVM.getGlobalVariable(\"" + EvalName(eval.group(1)) + "\") + \""));
	}
}
