package org.wlcp.wlcptranspiler.transpiler;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.wlcp.wlcptranspiler.dto.GameDto.Connection;
import org.wlcp.wlcptranspiler.dto.GameDto.OutputState;
import org.wlcp.wlcptranspiler.dto.GameDto.Randoms;
import org.wlcp.wlcptranspiler.dto.GameDto.StateType;
import org.wlcp.wlcptranspiler.dto.GameDto.Transition;
import org.wlcp.wlcptranspiler.transpiler.transition.RandomTransitionType;

import com.fasterxml.jackson.databind.ObjectMapper;

/** Random transitions as the old editor saves them. */
public class TestRandomTransitionType {

	private static String transition(String... randoms) throws Exception {
		List<OutputState> states = new ArrayList<>();
		Map<Connection, Transition> transitions = new LinkedHashMap<>();
		for(String json : randoms) {
			OutputState state = new OutputState();
			state.stateType = StateType.OUTPUT_STATE;
			states.add(state);
			Connection connection = new Connection();
			connection.connectionTo = state;
			Transition transition = new Transition();
			transition.randoms = new HashMap<>();
			transition.randoms.put("Game Wide", new ObjectMapper().readValue(json, Randoms.class));
			transitions.put(connection, transition);
		}
		return new RandomTransitionType().GenerateTranstion("Game Wide", transitions, states, null).strip();
	}

	private static String call(String probabilities) {
		return "this.state = this.playerVM.RandomTransition([states.OUTPUT_STATE_1, states.OUTPUT_STATE_2], [" + probabilities + "]);";
	}

	@Test
	public void testProbabilitiesAreWritten() throws Exception {
		assertEquals(call("0.250000, 0.750000"), transition(
				"{ \"randomEnabled\": true, \"randomProbability\": 0.25 }", "{ \"randomEnabled\": true, \"randomProbability\": 0.75 }"));
	}

	@Test
	public void testOlderGamesPickEvenly() throws Exception {
		assertEquals(call("0.500000, 0.500000"), transition(
				"{ \"randomEnabled\": true }", "{ \"randomEnabled\": true, \"randomProbability\": null }"));
	}
}
