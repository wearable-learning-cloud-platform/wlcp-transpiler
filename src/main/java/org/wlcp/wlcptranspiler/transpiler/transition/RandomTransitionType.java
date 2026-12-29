package org.wlcp.wlcptranspiler.transpiler.transition;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;

import org.wlcp.wlcptranspiler.dto.GameDto;
import org.wlcp.wlcptranspiler.dto.GameDto.Connection;
import org.wlcp.wlcptranspiler.dto.GameDto.OutputState;
import org.wlcp.wlcptranspiler.dto.GameDto.Transition;

public class RandomTransitionType extends TransitionType implements ITransitionType {
	
	@Override
	public String GenerateTranstion(String scope, Map<Connection, Transition> connectionTransitions, List<OutputState> outputStates, GameDto game) {
		StringBuilder stringBuilder = new StringBuilder();
		List<String> randomStates = new ArrayList<String>();
		List<Double> probabilities = new ArrayList<Double>();
		GenerateRandomStateList(scope, connectionTransitions, outputStates, randomStates, probabilities);
		if(randomStates.size() > 0) {
			stringBuilder.append(GenerateTransitionConditional(scope));
			stringBuilder.append(GenerateRandomTransition(scope, randomStates, NormalizeProbabilities(probabilities)));
			stringBuilder.append(GenerateTransitionEndConditional(scope));
		}
		return stringBuilder.toString();
	}
	
	public List<String> GenerateRandomStateList(String scope, Map<Connection, Transition> connectionTransitions, List<OutputState> outputStates) {
		List<String> randomStates = new ArrayList<String>();
		GenerateRandomStateList(scope, connectionTransitions, outputStates, randomStates, new ArrayList<Double>());
		return randomStates;
	}
	
	private void GenerateRandomStateList(String scope, Map<Connection, Transition> connectionTransitions, List<OutputState> outputStates, List<String> randomStates, List<Double> probabilities) {
		for(Entry<Connection, Transition> entry : connectionTransitions.entrySet()) {
			if(entry.getValue().getRandoms().containsKey(scope)) {
				if(entry.getValue().getRandoms().get(scope).randomEnabled) {
					randomStates.add(entry.getKey().getConnectionTo().stateType.name() + "_" + (outputStates.indexOf(entry.getKey().getConnectionTo()) + 1));
					probabilities.add(entry.getValue().getRandoms().get(scope).randomProbability);
				}	
			}
		}
	}
	
	/**
	 * Normalize the probabilities so they total 1. If any are missing (older games)
	 * or they total 0, every transition gets an equal share.
	 */
	public List<Double> NormalizeProbabilities(List<Double> probabilities) {
		List<Double> normalized = new ArrayList<Double>();
		double sum = 0;
		boolean missing = false;
		for(Double probability : probabilities) {
			if(probability == null || probability.isNaN() || probability < 0) {
				missing = true;
			} else {
				sum += probability;
			}
		}
		for(Double probability : probabilities) {
			if(missing || sum <= 0) {
				normalized.add(1.0 / probabilities.size());
			} else {
				normalized.add(probability / sum);
			}
		}
		return normalized;
	}
	
	private String GenerateRandomTransition(String scope, List<String> randomStates, List<Double> probabilities) {
		StringBuilder stringBuilder = new StringBuilder();
		if(scope.equals("Game Wide")) {
			stringBuilder.append("      this.state = this.playerVM.RandomTransition(" + GenerateArrays(randomStates) + ", " + GenerateProbabilityArray(probabilities) + ");\n");
		} else {
			stringBuilder.append("         this.state = this.playerVM.RandomTransition(" + GenerateArrays(randomStates) + ", " + GenerateProbabilityArray(probabilities) + ");\n");
		}
		return stringBuilder.toString();
	}
	
	public String GenerateArrays(List<String> randomStates) {
		StringBuilder stringBuilder = new StringBuilder();
		stringBuilder.append("[");
		int count = 0;
		for(String randomState : randomStates) {
			if(count == randomStates.size() - 1) {
				stringBuilder.append("states." + randomState + "]");
			} else {
				stringBuilder.append("states." + randomState + ", ");
			}
			count++;
		}
		return stringBuilder.toString();
	}
	
	public String GenerateProbabilityArray(List<Double> probabilities) {
		StringBuilder stringBuilder = new StringBuilder();
		stringBuilder.append("[");
		for(int i = 0; i < probabilities.size(); i++) {
			stringBuilder.append(String.format(Locale.ROOT, "%.6f", probabilities.get(i)));
			if(i != probabilities.size() - 1) {
				stringBuilder.append(", ");
			}
		}
		stringBuilder.append("]");
		return stringBuilder.toString();
	}

}
