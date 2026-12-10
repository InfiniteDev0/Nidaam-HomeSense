package com.nidaam.homesense.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.data.mongodb.repository.config.EnableMongoRepositories;

/** Repositories are grouped as nested interfaces, so nested discovery must be switched on. */
@Configuration
@EnableJpaRepositories(basePackages = "com.nidaam.homesense.repository", considerNestedRepositories = true)
@EnableMongoRepositories(basePackages = "com.nidaam.homesense.repository", considerNestedRepositories = true)
public class RepositoryConfig {
}
