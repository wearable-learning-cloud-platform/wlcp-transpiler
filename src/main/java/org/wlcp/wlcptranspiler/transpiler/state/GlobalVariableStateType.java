package org.wlcp.wlcptranspiler.transpiler.state;

import java.util.List;

import org.wlcp.wlcptranspiler.dto.GameDto.GlobalVariable;
import org.wlcp.wlcptranspiler.dto.GameDto.GlobalVariableOutput;
import org.wlcp.wlcptranspiler.dto.GameDto.GlobalVariableOutputModifier;
import org.wlcp.wlcptranspiler.dto.GameDto.OutputState;
import org.wlcp.wlcptranspiler.dto.GameDto.StartState;
import org.wlcp.wlcptranspiler.dto.GameDto.State;
import org.wlcp.wlcptranspiler.transpiler.helper.TranspilerHelpers;
import org.wlcp.wlcptranspiler.transpiler.helper.VariableExpressions;

public class GlobalVariableStateType extends StateType implements IStateType {

	private StartState startState;

	public GlobalVariableStateType(StartState startState) {
		this.startState = startState;
	}

	@Override
	public String GenerateState(String scope, State state) {
		StringBuilder stringBuilder = new StringBuilder();
		if(state instanceof OutputState) {
			OutputState outputState = (OutputState) state;
			GlobalVariableOutput g = outputState.globalVariables.get(scope);
			if(g != null) {
				for(GlobalVariableOutputModifier variableModifier : g.globalVariableOutputModifiers) {
					//The value is already escaped, but the variables have to be found in what it stands for
					String value = TranspilerHelpers.UnescapeStringLiteral(variableModifier.value);
					String e = "";
					if(variableModifier.variableName.equals("expression")) {
						e = qualify(value);
					} else if(variableModifier.operator.equals("**=")) {
						//The game server's engine doesn't have this operator
						String variable = qualify(variableModifier.variableName);
						e = variable + " = Math.pow(" + variable + ", (" + qualify(value) + "))";
					} else {
						e = qualify(variableModifier.variableName + " " + variableModifier.operator + " " + value);
					}
					e = TranspilerHelpers.EscapeStringLiteral(e);
					if(outputState.getGlobalVariables().containsKey(scope)) {
						stringBuilder.append(StateType.GenerateStateConditional(scope));
						if(scope.equals("Game Wide")) {
							stringBuilder.append("      this.playerVM.setGlobalVariable(\"");
						} else {
							stringBuilder.append("         this.playerVM.setGlobalVariable(\"");
						}
						stringBuilder.append(e);
						stringBuilder.append("\");\n");
						stringBuilder.append(StateType.GenerateEndStateConditional(scope));
					}
				}
			}
		}
		return stringBuilder.toString();
	}

	private String qualify(String expression) {
		List<String> variables = startState.globalVariables.stream().map(GlobalVariable::getName).toList();
		return VariableExpressions.replaceVariables(expression, variables, name -> "FSMGame." + name);
	}
}