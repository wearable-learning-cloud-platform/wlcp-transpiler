package org.wlcp.wlcptranspiler.transpiler.transition;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;

import org.wlcp.wlcptranspiler.dto.GameDto;
import org.wlcp.wlcptranspiler.dto.GameDto.Connection;
import org.wlcp.wlcptranspiler.dto.GameDto.GlobalVariable;
import org.wlcp.wlcptranspiler.dto.GameDto.GlobalVariableInput;
import org.wlcp.wlcptranspiler.dto.GameDto.GlobalVariableInputModifier;
import org.wlcp.wlcptranspiler.dto.GameDto.OutputState;
import org.wlcp.wlcptranspiler.dto.GameDto.StartState;
import org.wlcp.wlcptranspiler.dto.GameDto.State;
import org.wlcp.wlcptranspiler.dto.GameDto.Transition;
import org.wlcp.wlcptranspiler.transpiler.helper.TranspilerHelpers;
import org.wlcp.wlcptranspiler.transpiler.helper.VariableExpressions;

/**
 * Emits this.state = this.playerVM.VariableCondition([conditions], [states]); with one entry for each
 * transition. The player VM waits until one is true, and the first match wins. Conditions are passed
 * as text because the player VM runs them again whenever a variable changes, in the master VM.
 */
public class GlobalVariableTransitionType extends TransitionType implements ITransitionType {

	@Override
	public String GenerateTranstion(String scope, Map<Connection, Transition> connectionTransitions, List<OutputState> outputStates, GameDto gameDto) {
		StringBuilder stringBuilder = new StringBuilder();
		List<String> conditions = new ArrayList<String>();
		List<String> states = new ArrayList<String>();
		for(Entry<Connection, Transition> entry : connectionTransitions.entrySet()) {
			GlobalVariableInput input = entry.getValue().getGlobalVariables().get(scope);
			if(input != null && input.globalVariableInputModifiers.size() > 0) {
				conditions.add("\"" + TranspilerHelpers.EscapeStringLiteral(GenerateConditions(input.globalVariableInputModifiers, GetVariables(gameDto))) + "\"");
				states.add("states." + entry.getKey().connectionTo.stateType.name() + "_" + (outputStates.indexOf(entry.getKey().connectionTo) + 1));
			}
		}
		if(conditions.size() > 0) {
			stringBuilder.append(GenerateTransitionConditional(scope));
			stringBuilder.append(scope.equals("Game Wide") ? "      " : "         ");
			stringBuilder.append("this.state = this.playerVM.VariableCondition([" + String.join(", ", conditions) + "], [" + String.join(", ", states) + "]);\n");
			stringBuilder.append(GenerateTransitionEndConditional(scope));
		}
		return stringBuilder.toString();
	}

	private String GenerateConditions(List<GlobalVariableInputModifier> modifiers, List<String> variables) {
		StringBuilder stringBuilder = new StringBuilder();
		for(GlobalVariableInputModifier modifier : modifiers) {
			String value = VariableExpressions.replaceVariables(modifier.value, variables, name -> "FSMGame." + name);
			if(modifier.variableName.equals("expression")) {
				stringBuilder.append(GenerateExpression(value));
			} else {
				stringBuilder.append("FSMGame." + modifier.variableName + " " + modifier.operator + " " + value);
			}
			if(!modifier.logicalOperator.equals("")) {
				stringBuilder.append(" " + modifier.logicalOperator + " ");
			}
		}
		return stringBuilder.toString();
	}

	/** Several statements can't be part of a condition as they are, so those are run for their last value. */
	private String GenerateExpression(String expression) {
		String condition = "(" + expression + ")";
		return VariableExpressions.isValidScript(condition) ? condition : "eval(\"" + TranspilerHelpers.EscapeStringLiteral(expression) + "\")";
	}

	private List<String> GetVariables(GameDto gameDto) {
		List<String> variables = new ArrayList<String>();
		for(State state : gameDto.states) {
			if(state instanceof StartState) {
				for(GlobalVariable globalVariable : ((StartState) state).globalVariables) {
					variables.add(globalVariable.getName());
				}
			}
		}
		return variables;
	}

}
