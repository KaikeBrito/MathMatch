package com.example.mathmatch;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class MathmatchApplication {

	public static void main(String[] args) {
		SpringApplication.run(MathmatchApplication.class, args);
	}

}
