package org.wlcp.wlcptranspiler.transpiler.state;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.wlcp.wlcptranspiler.transpiler.Games.GAME_WIDE;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.wlcp.wlcptranspiler.dto.GameDto.OutputState;
import org.wlcp.wlcptranspiler.dto.GameDto.StartState;
import org.wlcp.wlcptranspiler.transpiler.Games;

/** The code each kind of output becomes. */
public class TestStateTypes {

	private static final String TEAM = "Team 1";
	private static final String PLAYER = "Team 1 Player 2";

	/** The call in the condition its scope needs. */
	private static String scoped(String scope, String call) {
		return switch(scope) {
			case GAME_WIDE -> "      " + call + "\n";
			case TEAM -> "      if(this.team == 1) {\n         " + call + "\n      }\n";
			default -> "      if(this.team == 1 && this.player == 2) {\n         " + call + "\n      }\n";
		};
	}

	@Test
	public void testBaseTypeWritesNothing() {
		assertEquals("", new StateType().GenerateState(GAME_WIDE, Games.output("a")));
	}

	@Test
	public void testConditionals() {
		assertEquals("", StateType.GenerateStateConditional(GAME_WIDE));
		assertEquals("", StateType.GenerateEndStateConditional(GAME_WIDE));
		assertEquals("      if(this.team == 12) {\n", StateType.GenerateStateConditional("Team 12"));
		assertEquals("      if(this.team == 3 && this.player == 14) {\n", StateType.GenerateStateConditional("Team 3 Player 14"));
		assertEquals("      }\n", StateType.GenerateEndStateConditional(TEAM));
	}

	@ParameterizedTest
	@CsvSource({ GAME_WIDE, TEAM, PLAYER })
	public void testDisplayText(String scope) {
		OutputState state = Games.text("a", scope, "Say \"hi\", $eval(name)");

		assertEquals(scoped(scope, "this.playerVM.DisplayText(\"Say \\\"hi\\\", \" + this.playerVM.getGlobalVariable(\"name\") + \"\");"),
				new DisplayTextStateType().GenerateState(scope, state));
		assertEquals("", new DisplayTextStateType().GenerateState("Team 2", state));
	}

	@Test
	public void testDisplayPhoto() {
		OutputState state = Games.output("a");
		state.pictureOutputs.put(GAME_WIDE, Games.picture("p", 50));
		state.pictureOutputs.put(PLAYER, Games.picture("q", 75));
		IStateType type = new DisplayPhotoStateType();

		assertEquals(scoped(GAME_WIDE, "this.playerVM.DisplayPhoto(\"p\",50);"), type.GenerateState(GAME_WIDE, state));
		assertEquals(scoped(PLAYER, "this.playerVM.DisplayPhoto(\"q\", 75);"), type.GenerateState(PLAYER, state));
		assertEquals("", type.GenerateState(TEAM, state));
	}

	@ParameterizedTest
	@CsvSource({ GAME_WIDE, TEAM, PLAYER })
	public void testSoundAndVideo(String scope) {
		OutputState state = Games.output("a");
		state.soundOutputs.put(scope, Games.sound("s"));
		state.videoOutputs.put(scope, Games.video("v"));

		assertEquals(scoped(scope, "this.playerVM.PlaySound(\"s\");"), new PlaySoundStateType().GenerateState(scope, state));
		assertEquals(scoped(scope, "this.playerVM.PlayVideo(\"v\");"), new PlayVideoStateType().GenerateState(scope, state));
		assertEquals("", new PlaySoundStateType().GenerateState("Team 2", state));
		assertEquals("", new PlayVideoStateType().GenerateState("Team 2", state));
	}

	@ParameterizedTest
	@CsvSource({ GAME_WIDE, TEAM, PLAYER })
	public void testVariableChanges(String scope) {
		StartState start = Games.start(Games.variable("score", "NUMBER", "0"), Games.variable("bonus", "NUMBER", "0"));
		OutputState state = Games.output("a");
		state.globalVariables.put(scope, Games.changes(Games.change("score", "+=", "bonus"), Games.change("expression", "", "bonus = score * 2 + scores")));
		IStateType type = new GlobalVariableStateType(start);

		//Only whole names are variables, so not scores
		assertEquals(scoped(scope, "this.playerVM.setGlobalVariable(\"FSMGame.score += FSMGame.bonus\");")
				+ scoped(scope, "this.playerVM.setGlobalVariable(\"FSMGame.bonus = FSMGame.score * 2 + scores\");"), type.GenerateState(scope, state));
		assertEquals("", type.GenerateState("Team 2", state));
		assertEquals("", type.GenerateState(scope, start));
	}

	@Test
	public void testNoStateWhenNothingIsOutput() {
		OutputState state = Games.output("a");

		assertEquals(scoped(GAME_WIDE, "this.playerVM.NoState();"), new NoStateType().GenerateState(GAME_WIDE, state));
		assertEquals("", new NoStateType().GenerateState(TEAM, state));
		assertEquals("", new NoStateType().GenerateState(PLAYER, state));
	}

	@Test
	public void testNoStateOnlyForPlayersWithoutOutput() {
		NoStateType type = new NoStateType();
		String noState = scoped(PLAYER, "this.playerVM.NoState();");

		OutputState otherPlayer = Games.text("a", "Team 1 Player 1", "Hi");
		assertEquals(noState, type.GenerateState(PLAYER, otherPlayer));
		assertEquals("", type.GenerateState("Team 1 Player 1", otherPlayer));
		assertEquals("", type.GenerateState(TEAM, otherPlayer));
		assertEquals("", type.GenerateState(GAME_WIDE, otherPlayer));

		assertEquals(noState, type.GenerateState(PLAYER, Games.text("a", "Team 2", "Hi")));
		//Covered by the team or the whole game
		assertEquals("", type.GenerateState(PLAYER, Games.text("a", TEAM, "Hi")));
		assertEquals("", type.GenerateState(PLAYER, Games.text("a", GAME_WIDE, "Hi")));
	}
}
