package com.quizeria;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class QuizeriaApplication {

	public static void main(String[] args) {
		SpringApplication.run(QuizeriaApplication.class, args);
	}

}
