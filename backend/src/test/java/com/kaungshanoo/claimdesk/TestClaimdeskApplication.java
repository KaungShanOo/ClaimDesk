package com.kaungshanoo.claimdesk;

import org.springframework.boot.SpringApplication;

public class TestClaimdeskApplication {

	public static void main(String[] args) {
		SpringApplication.from(ClaimdeskApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
