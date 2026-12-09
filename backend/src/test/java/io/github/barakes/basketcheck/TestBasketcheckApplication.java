package io.github.barakes.basketcheck;

import org.springframework.boot.SpringApplication;

public class TestBasketcheckApplication {

	public static void main(String[] args) {
		SpringApplication.from(BasketcheckApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
