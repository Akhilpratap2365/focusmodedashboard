package com.focusmode;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class FocusModeDashboardApplication {

    public static void main(String[] args) {
        SpringApplication.run(FocusModeDashboardApplication.class, args);
    }

}
