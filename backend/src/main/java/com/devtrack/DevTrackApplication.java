package com.devtrack;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point for the DevTrack backend application.
 * Component scanning starts from {@code com.devtrack} and discovers all
 * controllers, services, repositories, configs, and security components below it.
 */
@SpringBootApplication
public class DevTrackApplication {

    public static void main(String[] args) {
        SpringApplication.run(DevTrackApplication.class, args);
    }
}
