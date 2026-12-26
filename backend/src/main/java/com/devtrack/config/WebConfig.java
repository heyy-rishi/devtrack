package com.devtrack.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.web.config.EnableSpringDataWebSupport;

/**
 * Configures stable DTO-based pagination JSON ({@code content} + {@code page} metadata)
 * instead of exposing raw {@code PageImpl} internals.
 */
@Configuration
@EnableSpringDataWebSupport(pageSerializationMode = EnableSpringDataWebSupport.PageSerializationMode.VIA_DTO)
public class WebConfig {
}
