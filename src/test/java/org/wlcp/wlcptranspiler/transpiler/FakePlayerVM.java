package org.wlcp.wlcptranspiler.transpiler;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.ToIntFunction;

import javax.script.Invocable;
import javax.script.ScriptEngine;
import javax.script.ScriptEngineManager;
import javax.script.ScriptException;

/** Runs a transpiled game as wlcp-gameserver's PlayerVMService does, and records what it is asked to do. */
public class FakePlayerVM {

	public final List<String> calls = new ArrayList<>();
	private final ScriptEngine engine = new ScriptEngineManager().getEngineByName("nashorn");
	/** Picks one of the states a transition offers, or -1 to end the game. */
	private final ToIntFunction<int[]> choose;
	private int timeOutState = -1;

	public FakePlayerVM(String game, int team, int player, ToIntFunction<int[]> choose) throws Exception {
		this.choose = choose;
		engine.eval(game);
		((Invocable) engine).invokeFunction("SetGameVariables", 1, team, player, this);
	}

	/** Runs one state and returns the next. */
	public int run(int state) throws Exception {
		calls.clear();
		engine.eval("FSMGame.state = " + state + "; FSMGame.stateMachine(" + state + ");");
		return ((Number) engine.eval("FSMGame.state")).intValue();
	}

	public Object eval(String script) throws ScriptException {
		return engine.eval(script);
	}

	public void NoState() { calls.add("NoState"); }
	public void NoTransition() { calls.add("NoTransition"); }
	public void DisplayText(String text) { calls.add("DisplayText " + text); }
	public void DisplayPhoto(String url, int scale) { calls.add("DisplayPhoto " + url + " " + scale); }
	public void PlaySound(String url) { calls.add("PlaySound " + url); }
	public void PlayVideo(String url) { calls.add("PlayVideo " + url); }
	public void Delay(int seconds) { calls.add("Delay " + seconds); }
	public void Timer(int seconds, int state) { calls.add("Timer " + seconds + " " + state); timeOutState = state; }

	public int SingleButtonPress(String[] buttons, int[] states, String[] labels) {
		calls.add("SingleButtonPress " + sorted(buttons, states) + " " + Arrays.toString(labels));
		return choose.applyAsInt(states);
	}

	public int SequenceButtonPress(String[] sequences, int[] states) {
		calls.add("SequenceButtonPress " + sorted(sequences, states));
		return choose.applyAsInt(states);
	}

	public int KeyboardInput(String[] entries, int[] states) {
		calls.add("KeyboardInput " + sorted(entries, states));
		return choose.applyAsInt(states);
	}

	public int PhotoCheck(String modelUrl, String[] targetClasses, double[] thresholds, int[] states) {
		String[] rules = new String[targetClasses.length];
		for(int i = 0; i < rules.length; i++) {
			rules[i] = targetClasses[i] + ">=" + thresholds[i];
		}
		calls.add("PhotoCheck " + modelUrl + " " + sorted(rules, states));
		return choose.applyAsInt(states);
	}

	public int RandomTransition(int[] states, double[] probabilities) {
		List<String> sorted = new ArrayList<>();
		for(int i = 0; i < states.length; i++) {
			sorted.add(states[i] + "=" + probabilities[i]);
		}
		sorted.sort(null);
		calls.add("RandomTransition " + sorted);
		return choose.applyAsInt(states);
	}

	/** Takes the first match, or the time-out if there is one. The real one waits. */
	public int VariableCondition(String[] conditions, int[] states) throws ScriptException {
		calls.add("VariableCondition " + Arrays.toString(conditions) + " " + Arrays.toString(states));
		for(int i = 0; i < conditions.length; i++) {
			if(Boolean.TRUE.equals(engine.eval("!!(" + conditions[i] + "\n)"))) {
				return states[i];
			}
		}
		return timeOutState;
	}

	public Object getGlobalVariable(String name) throws ScriptException {
		return engine.eval("FSMGame." + name);
	}

	public Object setGlobalVariable(String expression) throws ScriptException {
		return engine.eval(expression);
	}

	/** The transpiler doesn't write these in a fixed order. */
	private static List<String> sorted(String[] inputs, int[] states) {
		List<String> result = new ArrayList<>();
		for(int i = 0; i < inputs.length; i++) {
			result.add(inputs[i] + "=" + states[i]);
		}
		result.sort(null);
		return result;
	}
}
