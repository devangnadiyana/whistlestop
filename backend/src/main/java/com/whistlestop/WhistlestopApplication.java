package com.whistlestop;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class WhistlestopApplication {

	public static void main(String[] args) { SpringApplication.run(WhistlestopApplication.class, args);
	}
}
