package org.wlcp.wlcptranspiler.transpiler.helper;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.openjdk.nashorn.api.tree.Parser;

/** Reads the JavaScript that authors write in variable changes and conditions. */
public final class VariableExpressions {

	private static final String NAME = "[\\p{L}_$][\\p{L}\\p{Nd}_$]*+";
	private static final Pattern VARIABLE_NAME = Pattern.compile(NAME);
	/** Quoted text, or a name. */
	private static final Pattern TOKEN = Pattern.compile(
			"\"(?:[^\"\\\\]++|\\\\.)*+\"|'(?:[^'\\\\]++|\\\\.)*+'|(?<name>(?<![\\p{L}\\p{Nd}_$])" + NAME + ")", Pattern.DOTALL);

	private static final Set<String> JAVASCRIPT_NAMES = Set.of("true", "false", "null", "undefined", "NaN", "Infinity", "typeof", "new",
			"instanceof", "in", "void", "this", "Math", "Number", "String", "Boolean", "Date", "JSON", "Array", "Object", "RegExp",
			"parseInt", "parseFloat", "isNaN", "isFinite", "if", "else", "FSMGame");

	private VariableExpressions() {
	}

	public static boolean isVariableName(String name) {
		return VARIABLE_NAME.matcher(name).matches();
	}

	/** Replaces the variables, but not the same words in quoted text or after a dot. */
	public static String replaceVariables(String expression, Collection<String> variables, Function<String, String> replacement) {
		Matcher matcher = TOKEN.matcher(expression);
		StringBuilder result = new StringBuilder();
		while(matcher.find()) {
			boolean variable = isFreeName(expression, matcher) && variables.contains(matcher.group());
			matcher.appendReplacement(result, Matcher.quoteReplacement(variable ? replacement.apply(matcher.group()) : matcher.group()));
		}
		return matcher.appendTail(result).toString();
	}

	/** Names that are neither variables nor part of JavaScript, so using them would fail. */
	public static Set<String> unknownNames(String expression, Collection<String> variables) {
		Set<String> unknown = new LinkedHashSet<>();
		//These can declare names of their own
		if(expression.contains("{") || expression.contains("var ")) {
			return unknown;
		}
		Matcher matcher = TOKEN.matcher(expression);
		while(matcher.find()) {
			if(isFreeName(expression, matcher) && !variables.contains(matcher.group()) && !JAVASCRIPT_NAMES.contains(matcher.group())) {
				unknown.add(matcher.group());
			}
		}
		return unknown;
	}

	/** Whether text typed for a string variable is code, such as "a" + b, rather than the text itself. */
	public static boolean isTextExpression(String value, Collection<String> variables) {
		boolean usesTextOrVariable = false;
		Matcher matcher = TOKEN.matcher(value);
		while(matcher.find()) {
			usesTextOrVariable |= matcher.group("name") == null || variables.contains(matcher.group());
		}
		return usesTextOrVariable && unknownNames(value, variables).isEmpty() && isValidScript("(" + value + "\n)");
	}

	/** Checks with the engine that runs the games. Nothing is run. */
	public static boolean isValidScript(String script) {
		boolean[] valid = { true };
		Parser.create().parse("game", script, diagnostic -> valid[0] = false);
		return valid[0];
	}

	private static boolean isFreeName(String expression, Matcher matcher) {
		return matcher.group("name") != null && !expression.substring(0, matcher.start()).stripTrailing().endsWith(".");
	}
}
