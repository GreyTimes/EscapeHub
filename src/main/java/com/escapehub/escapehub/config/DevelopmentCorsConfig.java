package com.escapehub.escapehub.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.Arrays;

@Configuration(proxyBeanMethods = false)
@Profile("dev")
public class DevelopmentCorsConfig {

    @Bean
    public WebMvcConfigurer developmentCorsConfigurer(
            @Value("${app.cors.allowed-origins}") String allowedOrigins
    ) {
        String[] origins = Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .toArray(String[]::new);

        return new WebMvcConfigurer() {

            @Override
            public void addCorsMappings(CorsRegistry registry) {

                registry.addMapping("/api/**")
                        .allowedOrigins(origins)
                        .allowedMethods(
                                "GET",
                                "POST",
                                "PUT",
                                "PATCH",
                                "DELETE",
                                "OPTIONS"
                        )
                        .allowedHeaders(
                                "Accept",
                                "Content-Type",
                                "Authorization",
                                "X-XSRF-TOKEN",
                                "X-Dev-User-Id"
                        )
                        .allowCredentials(true)
                        .maxAge(3600);
            }
        };
    }
}