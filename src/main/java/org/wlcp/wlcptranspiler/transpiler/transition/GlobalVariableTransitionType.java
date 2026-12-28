package org.wlcp.wlcptranspiler.transpiler.transition;

import java.util.List;
import java.util.Map;
import java.util.Map.Entry;

import org.wlcp.wlcptranspiler.dto.GameDto;
import org.wlcp.wlcptranspiler.dto.GameDto.Connection;
import org.wlcp.wlcptranspiler.dto.GameDto.GlobalVariable;
import org.wlcp.wlcptranspiler.dto.GameDto.GlobalVariableInputModifier;
import org.wlcp.wlcptranspiler.dto.GameDto.OutputState;
import org.wlcp.wlcptranspiler.dto.GameDto.StartState;
import org.wlcp.wlcptranspiler.dto.GameDto.State;
import org.wlcp.wlcptranspiler.dto.GameDto.Transition;
import org.wlcp.wlcptranspiler.transpiler.helper.TranspilerHelpers;

public class GlobalVariableTransitionType extends TransitionType implements ITransitionType {

	@Override
	public String GenerateTranstion(String scope, Map<Connection, Transition> connectionTransitions, List<OutputState> outputStates, GameDto gameDto) {
		StringBuilder stringBuilder = new StringBuilder();
		for(Entry<Connection, Transition> entry : connectionTransitions.entrySet()) {
			if(entry.getValue().getGlobalVariables().containsKey(scope)) {
				if(entry.getValue().getGlobalVariables().get(scope).globalVariableInputModifiers.size() > 0) {
					stringBuilder.append(GenerateTransitionConditional(scope));
					stringBuilder.append("      if(");
					for(GlobalVariableInputModifier globalVariableInputModifier : entry.getValue().getGlobalVariables().get(scope).globalVariableInputModifiers) {
						if(globalVariableInputModifier.variableName.equals("expression")) {
							stringBuilder.append(GenerateExpression(globalVariableInputModifier.value, gameDto));
						} else {
							stringBuilder.append("this.playerVM.getGlobalVariable(\"" + globalVariableInputModifier.variableName + "\")" + " " + globalVariableInputModifier.operator + " " + globalVariableInputModifier.value);
						}
						if(!globalVariableInputModifier.logicalOperator.equals("")) {
							stringBuilder.append(" " + globalVariableInputModifier.logicalOperator + " ");
						}
					}
					stringBuilder.append(") { \n");
					stringBuilder.append("         this.state = states." + entry.getKey().connectionTo.stateType.name() + "_" + (outputStates.indexOf(entry.getKey().connectionTo) + 1) + ";\n");
					stringBuilder.append("      }\n");

					stringBuilder.append(GenerateTransitionEndConditional(scope));
				}
			}
		}
		return stringBuilder.toString();
	}
	
	//The variables live in the master VM. setGlobalVariable runs an expression there and returns its value.
	private String GenerateExpression(String expression, GameDto gameDto) {
		String e = TranspilerHelpers.EscapeStringLiteral(expression);
		for(State state : gameDto.states) {
			if(state instanceof StartState) {
				for(GlobalVariable globalVariable : ((StartState) state).globalVariables) {
					e = e.replaceAll("\\b" + globalVariable.getName() + "\\b", "FSMGame." + globalVariable.getName());
				}
			}
		}
		return "this.playerVM.setGlobalVariable(\"" + e + "\")";
	}

}