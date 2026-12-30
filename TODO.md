# V2 transpiler TODO

Known problems with transpiling and running games from the new editor
(`/transpilerController/v2/transpileGame`). Written 2026-12-28; line numbers are from then.

Everything but item 13, which is optional, was fixed on 2026-12-30. The tests are in
`TestFixedProblems` here, and `TestVariableCondition` in wlcp-gameserver for items 3, 4 and 12. Other
game server problems are in that repo's own TODO.md. Items keep their numbers when they move, so they
aren't in order.

Paths starting `transpiler/` or `serivce/` are under `src/main/java/org/wlcp/wlcptranspiler/`.
`PlayerVMService` is in wlcp-gameserver, under
`src/main/java/org/wlcp/wlcpgameserver/service/impl/`.

## Show stoppers

Found or confirmed on 2026-12-29.

- [x] **2. Transpiling two games at once can mix them up** (wlcp-transpiler)
  - Problem: `serivce/impl/JavaScriptTranspilerServiceImpl.java:25-26` is a singleton that keeps
    `stringBuilder` and `transpilerSteps` in fields, so concurrent requests share them.
    This affects V1 and V2.
  - Fix: make both local to `transpile`.
  - Test: transpile different games from several threads and compare with the one-at-a-time output.
  - Reproduced 2026-12-29: with 4 threads transpiling constantly, 17,400 of 20,000 scripts were wrong
    and 2,032 more calls threw. Many scripts didn't contain their own game's text.
  - **Fixed 2026-12-30:** both are local to `transpile` now.

- [x] **3. Variable conditions loop without waiting** (wlcp-transpiler and wlcp-gameserver)
  - Problem: the generated condition is a plain `if`. When none matches, the state doesn't change
    and the main loop runs it again immediately. Each pass:
    - applies the state's variable changes again, such as `score += 2`
    - sends its outputs again
    - starts another `Timer` thread, if the state also has a time-out
  - The time-out never fires, because `timerElapsed` is only read in `PlayerVMService.block()`,
    which variable conditions never call.
  - Fix: add a blocking game server call that waits until a condition matches, the timer elapses,
    or the player reconnects or shuts down. Generate a call to it instead of the `if`
    in `transpiler/transition/GlobalVariableTransitionType.java`.
  - Test: with a condition that starts false, outputs and changes happen once, and the time-out fires.
  - Reproduced 2026-12-29 with a stand-in player VM: a `score > 5` condition that stayed false sent
    the state's text about 1.1 million times in 5 seconds.
  - **Fixed 2026-12-30:** the script calls `PlayerVMService.VariableCondition([conditions], [states])`,
    which waits. It checks when a variable changes, and once a second for conditions that depend on
    something else. The time-out, reconnecting and shutdown work as they do for a button.
  - **Release the game server first.** With an older one, a game stops when it reaches a variable
    condition, because the method doesn't exist there. Older scripts still run on the new one.

- [x] **11. Ordinary input can stop a game from running** (wlcp-transpiler)
  - Problem: the transpiler doesn't check what authors type, so mistakes only show up when the game
    is started or played. All of these were reproduced:

    | What the author enters | Result |
    |---|---|
    | Variable named `my score`, `my-score` or `2nd` | Script won't load |
    | Number default of `abc` or `1,000` | Script won't load |
    | Unquoted text: `word = hello` or `word == hello` (see item 7) | Crashes mid-game |
    | Blank value in a variable change | Crashes mid-game |
    | Blank value in a condition | Script won't load |
    | Variable named `state` (default 5) | Hangs with no output |
    | Variable named `$cash`, when it is changed | Crashes mid-game |
    | `$eval( score )` with spaces, or `$eval()` | Crashes mid-game |
    | `$eval( )` | Transpiling throws `ArrayIndexOutOfBoundsException` |
    | Text containing U+2028, an invisible line separator that can be pasted in | Script won't load |

  - Fix:
    - escape U+2028 and U+2029 in both escape methods of `transpiler/helper/TranspilerHelpers.java`
    - trim the name in `$eval( score )`, and handle an empty one
    - keep variables apart from the script's own names (`state`, `running`, `team`, `player`, `start`
      and so on), which share the `FSMGame` object
    - reject bad variable names, number defaults and blank values with a clear error (see item 9)
  - Test: run each row through `FakePlayerVM`.
  - Items 1, 7 and 10 also stop a game or end it early.
  - **Fixed 2026-12-30:** line separators are escaped and `$eval` names trimmed. Text can be unquoted or blank for
    string variables. The other rows are refused with a clear error, V2 only.

## Fix first

- [x] **1. The exponent operator `**=` fails when the game runs** (wlcp-transpiler)
  - Problem: the editor offers `**=` and wlcp-api saves it, but Nashorn 15.6 can't parse `**=`
    or `**`, even with `--language=es6`: `Expected an operand but found *=`. The expression is
    evaluated when the state is reached, so the game transpiles and then fails mid-game.
  - Fix: in `transpiler/helper/EditorGameConverter.java` (`outputState`), turn `score **= 2`
    into `score = Math.pow(score, (2))`.
  - Also: `**` typed into a free-form `expression` fails the same way. Rewrite it or reject it
    with a clear error (see item 9).
  - Test: run a `**=` change through `FakePlayerVM`, which uses the same engine.
  - **Fixed 2026-12-30:** `**=` becomes `Math.pow`. `**` typed into a value or expression is refused with a clear error.

- [x] **4. One failing expression can block variables for every player** (wlcp-gameserver)
  - Problem: `getGlobalVariableMaster` and `setGlobalVariableMaster` (`PlayerVMService.java:394`
    and `:405`) don't release `masterGlobalVariableMutex` if the script throws. Every later
    variable read or write in that game instance then waits forever. Item 1 can trigger this.
  - Fix: release it in a `finally`.
  - Test: after an expression that throws, another variable call still returns.
  - **Fixed 2026-12-30:** the lock is released even when the script throws.

## Wrong behaviour

- [x] **5. Random probabilities are ignored** (wlcp-transpiler and wlcp-gameserver)
  - Problem: authors can lock a transition's probability, but `PlayerVMService.RandomTransition`
    picks evenly. There is a `TODO` for this in `EditorGameConverter.transition`.
  - Fix: pass weights to a new game server method, keeping the current one for V1. Work the weights
    out as `randomShare` does in wlcp-ui-nextgen
    (`apps/web/components/game-editor/transition/transition-settings.ts:142`): locked transitions
    keep their probability, unlocked ones split the rest equally, and if all the others are locked
    the last one gets the rest.
  - Decide: what to do when locked probabilities add up to more than 1.
  - **Fixed 2026-12-30:** the transpiler sends the probabilities and `PlayerVMService.RandomTransition` uses them. Already
    done before this list was updated.

- [x] **6. Variable names are replaced inside quoted text** (wlcp-transpiler)
  - Problem: names are prefixed with `FSMGame.` by regular expression
    (`transpiler/state/GlobalVariableStateType.java:33`,
    `transpiler/transition/GlobalVariableTransitionType.java:54`). With a variable called `score`,
    `word = "score"` stores `FSMGame.score`.
  - Fix: skip string literals, in one helper that both classes use.
  - **Fixed 2026-12-30:** `transpiler/helper/VariableExpressions.java` finds variables, but not in quoted text.

- [x] **7. Condition values are inserted as typed** (wlcp-transpiler)
  - Problem: only the left side of a condition is looked up as a variable. `score > highScore` or
    unquoted text on the right side fails when the game runs.
  - Fix: look up variable names on the right side too.
  - Decide: whether unquoted text should be quoted automatically for string variables or rejected.
  - **Fixed 2026-12-30:** variables work on the right side. Decided: unquoted text for a string variable is quoted
    automatically, and unknown names anywhere else are refused.

- [x] **8. Overlapping variable conditions are unpredictable** (wlcp-transpiler)
  - Problem: if two transitions match, the last `if` written wins, and that order comes from a
    `HashMap` (`transpiler/steps/GenerateStateMachineFunctionsStep.java:108`).
  - Fix: use a `LinkedHashMap` to keep the diagram's order, and stop at the first match.
    Item 3 may replace this code, so settle the order there.
  - **Fixed 2026-12-30:** diagram order is kept, and the first match wins.

- [x] **10. Team 10's players can end the game for Team 1** (wlcp-transpiler)
  - Problem: `containsScopes` in `transpiler/transition/NoTransitionType.java` finds a team's players
    with `contains`, so "Team 1" also matches "Team 10 Player 1". If Team 1 has an input and a
    Team 10 player has their own, Team 1's players get `NoTransition` and the game ends for them.
    The same goes for Team 2 and Team 20, and so on. The editor has no maximum number of teams.
  - Fix: compare whole team names, for example `startsWith("Team 1 ")` with the trailing space.
  - Test: enable `testTeam10sPlayersDoNotAffectTeam1` in `TestKnownProblems`.
  - **Fixed 2026-12-30:** team names are compared whole.

- [x] **12. An old time-out may move a player out of a later state** (wlcp-gameserver)
  - Problem: `PlayerVMService.Timer` never cancels its timer. If a player answers before the time-out,
    it still sets `timerElapsed` later, and the next state that waits for input would then jump to the
    old time-out's state.
  - Fix: cancel the timer and clear `timerElapsed` when the player leaves the state.
  - Test: answer before a time-out, wait in the next state until it would have fired, and check the
    player stays there.
  - **Fixed 2026-12-30:** every wait cancels its state's timer when it ends. Reconnecting restarts the time-out,
    which matches the countdown the phone is sent.

## Nice to have

- [x] **9. Check games before they run** (wlcp-transpiler)
  - Problem: mistakes in variable expressions only show up mid-game.
  - Fix: parse the generated script and each expression while transpiling, and return a 4xx that
    names the state or transition at fault. The expressions sit inside strings, so parsing the
    script alone won't check them.
  - Note: `nashorn-core` is only a test dependency today; this would need it at runtime.
  - **Fixed 2026-12-30:** V2 checks each expression and the whole script with Nashorn, now a runtime dependency. It
    answers 422 with a plain text message that names the state or transition.

- [ ] **13. Rename variables that clash with the script's own names** (wlcp-transpiler, not decided)
  - Now: V2 refuses a game with a variable that has one of these exact names, and the author has to
    rename it: `team`, `player`, `state`, `oldState`, `running`, `start`, `stateMachine`, `playerVM`,
    `gameInstanceId`, `START_STATE_n`, `OUTPUT_STATE_n`, `expression`, `true`, `false`, `null`.
    Names like `teamScore`, `player1` and `Team` are fine. V1 games aren't checked.
  - Why: variables are kept in `FSMGame` with the script's own data, and JavaScript keeps only one
    value for each name. For example, with a number variable called `team` that counts points:
    - when a player on Team 2 joins, the script sets `team = 2`, so the points start at 2
    - `team += 1` makes it 3
    - `if(this.team == 2)` is then false for the player whose script holds the variables, so they
      stop getting Team 2's content, with no error
  - Others: changing `state` moves the player to another state, `running` with a default of 0 or
    `false` ends the game before it starts, and the value of `start` is lost.
  - Downside: saved games that ran fine, because the variable was never used, are refused too.
  - Option: rename these variables while transpiling, such as `team` to `var_team`, so saved games
    keep working. `EditorGameConverter` would have to do it in the variable list, changes, conditions,
    expressions and `$eval()`, and avoid names the author already uses.
  - Decide: worth doing if saved games use these names. If not, the error is simpler.
  - Test: `testReservedVariableNames` in `TestFixedProblems` covers the error, and would change.
