package ru.tehnosklad.server;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class TehnoSkladApplication {
    public static void main(String[] args) {
        SpringApplication.run(TehnoSkladApplication.class, args);
    }
}
