package com.nidaam.homesense;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/** REST API behind the HomeSense storefront and admin portal. */
@SpringBootApplication
@EnableCaching
@EnableAsync
@EnableScheduling
public class HomeSenseApplication {

    public static void main(String[] args) {
        SpringApplication.run(HomeSenseApplication.class, args);
    }
}
