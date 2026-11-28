package com.ainnovaq.metrado;

import org.springframework.boot.SpringApplication;

public class TestMetradoApplication {

	public static void main(String[] args) {
		SpringApplication.from(MetradoApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
