package com.screenhouse.recommendation;

import com.screenhouse.shared.eventing.EventingConfiguration;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@Import(EventingConfiguration.class)
@EnableScheduling
public class RecommendationServiceApplication {
    public static void main(String[] args) { SpringApplication.run(RecommendationServiceApplication.class, args); }
}
