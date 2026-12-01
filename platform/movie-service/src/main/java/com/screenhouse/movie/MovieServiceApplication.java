package com.screenhouse.movie;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.annotation.EnableScheduling;
import com.screenhouse.shared.eventing.EventingConfiguration;

@SpringBootApplication
@Import(EventingConfiguration.class)
@EnableScheduling
public class MovieServiceApplication {
    public static void main(String[] args) { SpringApplication.run(MovieServiceApplication.class, args); }
}
