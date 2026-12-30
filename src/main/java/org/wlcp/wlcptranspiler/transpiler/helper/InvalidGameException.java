package org.wlcp.wlcptranspiler.transpiler.helper;

/** The author has to change the game before it can run. The message is meant for them. */
public class InvalidGameException extends IllegalArgumentException {

	private static final long serialVersionUID = 1L;

	public InvalidGameException(String message) {
		super(message);
	}
}
