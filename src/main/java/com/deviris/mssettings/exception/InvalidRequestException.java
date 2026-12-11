package com.deviris.mssettings.exception;

/**
 * User-defined exception for client/validation errors that must surface as HTTP 400
 * instead of an unhandled internal server error.
 */
public class InvalidRequestException extends RuntimeException {

	public InvalidRequestException(String message) {
		super(message);
	}
}
