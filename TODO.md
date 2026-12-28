# V2 transpiler TODO

Known problems with transpiling and running games from the new editor
(`/transpilerController/v2/transpileGame`). Written 2026-12-28; line numbers are from then.

Only the `**=` parse error (item 1) has been reproduced. The rest comes from reading the
code, so start each one with a failing test.

Items 1 to 4 come first. 1, 2 and 4 are small. 3 and 5 both need new game server methods,
so do them together.

Paths starting `transpiler/` or `serivce/` are under `src/main/java/org/wlcp/wlcptranspiler/`.
`PlayerVMService` is in wlcp-gameserver, under
`src/main/java/org/wlcp/wlcpgameserver/service/impl/`.

## Fix first

- [ ] **1. The exponent operator `**=` fails when the game runs** (wlcp-transpiler)
  - Problem: the editor offers `**=` and wlcp-api saves it, but Nashorn 15.6 can't parse `**=`
    or `**`, even with `--language=es6`: `Expected an operand but found *=`. The expression is
    evaluated when the state is reached, so the game transpiles and then fails mid-game.
  - Fix: in `transpiler/helper/EditorGameConverter.java` (`outputState`), turn `score **= 2`
    into `score = Math.pow(score, (2))`.
  - Also: `**` typed into a free-form `expression` fails the same way. Rewrite it or reject it
    with a clear error (see item 9).
  - Test: run a `**=` change through `FakePlayerVM`, which uses the same engine.

- [ ] **2. Transpiling two games at once can mix them up** (wlcp-transpiler)
  - Problem: `serivce/impl/JavaScriptTranspilerServiceImpl.java:25-26` is a singleton that keeps
    `stringBuilder` and `transpilerSteps` in fields, so concurrent requests share them.
    This affects V1 and V2.
  - Fix: make both local to `transpile`.
  - Test: transpile different games from several threads and compare with the one-at-a-time output.

- [ ] **3. Variable conditions loop without waiting** (wlcp-transpiler and wlcp-gameserver)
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

- [ ] **4. One failing expression can block variables for every player** (wlcp-gameserver)
  - Problem: `getGlobalVariableMaster` and `setGlobalVariableMaster` (`PlayerVMService.java:394`
    and `:405`) don't release `masterGlobalVariableMutex` if the script throws. Every later
    variable read or write in that game instance then waits forever. Item 1 can trigger this.
  - Fix: release it in a `finally`.
  - Test: after an expression that throws, another variable call still returns.

## Wrong behaviour

- [ ] **5. Random probabilities are ignored** (wlcp-transpiler and wlcp-gameserver)
  - Problem: authors can lock a transition's probability, but `PlayerVMService.RandomTransition`
    picks evenly. There is a `TODO` for this in `EditorGameConverter.transition`.
  - Fix: pass weights to a new game server method, keeping the current one for V1. Work the weights
    out as `randomShare` does in wlcp-ui-nextgen
    (`apps/web/components/game-editor/transition/transition-settings.ts:142`): locked transitions
    keep their probability, unlocked ones split the rest equally, and if all the others are locked
    the last one gets the rest.
  - Decide: what to do when locked probabilities add up to more than 1.

- [ ] **6. Variable names are replaced inside quoted text** (wlcp-transpiler)
  - Problem: names are prefixed with `FSMGame.` by regular expression
    (`transpiler/state/GlobalVariableStateType.java:33`,
    `transpiler/transition/GlobalVariableTransitionType.java:54`). With a variable called `score`,
    `word = "score"` stores `FSMGame.score`.
  - Fix: skip string literals, in one helper that both classes use.

- [ ] **7. Condition values are inserted as typed** (wlcp-transpiler)
  - Problem: only the left side of a condition is looked up as a variable. `score > highScore` or
    unquoted text on the right side fails when the game runs.
  - Fix: look up variable names on the right side too.
  - Decide: whether unquoted text should be quoted automatically for string variables or rejected.

- [ ] **8. Overlapping variable conditions are unpredictable** (wlcp-transpiler)
  - Problem: if two transitions match, the last `if` written wins, and that order comes from a
    `HashMap` (`transpiler/steps/GenerateStateMachineFunctionsStep.java:108`).
  - Fix: use a `LinkedHashMap` to keep the diagram's order, and stop at the first match.
    Item 3 may replace this code, so settle the order there.

## Nice to have

- [ ] **9. Check games before they run** (wlcp-transpiler)
  - Problem: mistakes in variable expressions only show up mid-game.
  - Fix: parse the generated script and each expression while transpiling, and return a 4xx that
    names the state or transition at fault. The expressions sit inside strings, so parsing the
    script alone won't check them.
  - Note: `nashorn-core` is only a test dependency today; this would need it at runtime.
