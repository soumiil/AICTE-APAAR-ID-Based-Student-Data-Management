package com.aicte.apaar;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class AicteApaarApplication {

    public static void main(String[] args) {
        SpringApplication.run(AicteApaarApplication.class, args);
    }
}
