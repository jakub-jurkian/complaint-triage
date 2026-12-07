package com.complainttriage;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class ComplaintTriageApplication {

    public static void main(String[] args) {
        SpringApplication.run(ComplaintTriageApplication.class, args);
    }
}
