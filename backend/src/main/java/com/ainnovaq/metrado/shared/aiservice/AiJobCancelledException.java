package com.ainnovaq.metrado.shared.aiservice;

public class AiJobCancelledException extends RuntimeException {

	public AiJobCancelledException() {
		super("The job was stopped");
	}

}
