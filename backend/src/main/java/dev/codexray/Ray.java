package dev.codexray;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class Ray {
    @org.springframework.context.annotation.Bean
    com.fasterxml.jackson.databind.ObjectMapper evidenceJson(){
        return new com.fasterxml.jackson.databind.ObjectMapper();
    }

    public static void main(String[] args) {
        SpringApplication.run(Ray.class, args);
    }
}