package com.ainnovaq.metrado.shared.aiservice;

public class AiJobFailedException extends AiServiceUnavailableException {

	private final String code;

	public AiJobFailedException(String code, String message) {
		super(message);
		this.code = code;
	}

	public String getCode() {
		return code;
	}

}
