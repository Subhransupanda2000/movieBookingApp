package com.screenhouse.booking;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.context.annotation.Import;
import com.screenhouse.shared.eventing.EventingConfiguration;

@SpringBootApplication
@EnableScheduling
@Import(EventingConfiguration.class)
public class BookingServiceApplication {
    public static void main(String[] args) { SpringApplication.run(BookingServiceApplication.class, args); }
}
