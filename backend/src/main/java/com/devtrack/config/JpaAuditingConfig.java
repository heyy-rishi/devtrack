package com.devtrack.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/**
 * Enables Spring Data JPA auditing ({@code @CreatedDate}, {@code @LastModifiedDate}).
 * <p>
 * Kept in its own configuration class instead of on {@code @SpringBootApplication}
 * so lightweight web slice tests ({@code @WebMvcTest}) do not fail looking for a JPA metamodel.
 */
@Configuration
@EnableJpaAuditing
public class JpaAuditingConfig {
}
