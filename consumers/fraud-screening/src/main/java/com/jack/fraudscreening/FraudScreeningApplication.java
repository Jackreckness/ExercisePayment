package com.jack.fraudscreening;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/** Sends each submitted payment to the third-party fraud provider and passes the decision to the payment service. */
@SpringBootApplication
@ConfigurationPropertiesScan
public class FraudScreeningApplication {

    public static void main(String[] args) {
        SpringApplication.run(FraudScreeningApplication.class, args);
    }
}
