package com.screenhouse.payment;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.context.annotation.Import;
import com.screenhouse.shared.eventing.EventingConfiguration;

@SpringBootApplication
@EnableScheduling
@Import(EventingConfiguration.class)
public class PaymentServiceApplication {
    public static void main(String[] args) { SpringApplication.run(PaymentServiceApplication.class, args); }
}
