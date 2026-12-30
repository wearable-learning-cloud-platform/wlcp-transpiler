package org.wlcp.wlcptranspiler.transpiler.helper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

public class TestVariableExpressions {

	private static final List<String> VARIABLES = List.of("a", "$b", "é");

	@ParameterizedTest
	@CsvSource(delimiter = '|', quoteCharacter = '`', value = {
			"a + $b|<a> + <$b>", "é|<é>", "ab + a1 + _a|ab + a1 + _a", "\"a\" + 'a' + a|\"a\" + 'a' + <a>",
			"\"\\\"a\" + a|\"\\\"a\" + <a>", "FSMGame.a + x . a|FSMGame.a + x . a", "1e5 + 0xa|1e5 + 0xa", "don't a|don't <a>" })
	public void testReplaceVariables(String expression, String expected) {
		assertEquals(expected, VariableExpressions.replaceVariables(expression, VARIABLES, name -> "<" + name + ">"));
	}

	@Test
	public void testLongText() {
		String text = "\"" + "a\\n ".repeat(50_000) + "\"";
		assertEquals(text, VariableExpressions.replaceVariables(text, VARIABLES, name -> "x"));
	}

	@Test
	public void testUnknownNames() {
		assertEquals(Set.of("x", "y"), VariableExpressions.unknownNames("x + a + 'z' + y.z + Math.max(1, x)", VARIABLES));
		assertEquals(Set.of(), VariableExpressions.unknownNames("true && !a", VARIABLES));
		//Names that may be declared in the expression aren't checked
		assertEquals(Set.of(), VariableExpressions.unknownNames("var x = 1; a = x", VARIABLES));
		assertEquals(Set.of(), VariableExpressions.unknownNames("(function(x) { return x; })(a)", VARIABLES));
	}

	@ParameterizedTest
	@ValueSource(strings = { "a", "\"x\"", "'x' + a", "a.length" })
	public void testTextExpressions(String value) {
		assertTrue(VariableExpressions.isTextExpression(value, VARIABLES));
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "hello", "5", "a dog", "don't", "say \"x\"", "a a", "true" })
	public void testPlainText(String value) {
		assertFalse(VariableExpressions.isTextExpression(value, VARIABLES));
	}

	@Test
	public void testVariableNamesAndScripts() {
		assertTrue(VariableExpressions.isVariableName("$b_2"));
		assertFalse(VariableExpressions.isVariableName("2b"));
		assertTrue(VariableExpressions.isValidScript("var x = 1;"));
		assertFalse(VariableExpressions.isValidScript("var x = ;"));
	}
}
