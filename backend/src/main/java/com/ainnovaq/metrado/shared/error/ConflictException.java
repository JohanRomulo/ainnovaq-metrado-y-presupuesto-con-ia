package com.ainnovaq.metrado.shared.error;

import java.util.Map;

public class ConflictException extends RuntimeException {

	private final String code;

	private final Map<String, Object> details;

	public ConflictException(String code, String message, Map<String, Object> details) {
		super(message);
		this.code = code;
		this.details = Map.copyOf(details);
	}

	public String getCode() {
		return code;
	}

	public Map<String, Object> getDetails() {
		return details;
	}

}
