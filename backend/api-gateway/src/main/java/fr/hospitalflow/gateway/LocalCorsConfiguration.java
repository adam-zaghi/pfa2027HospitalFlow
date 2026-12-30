package fr.hospitalflow.gateway;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsWebFilter;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

@Configuration(proxyBeanMethods = false)
@Profile({"local", "docker"})
public class LocalCorsConfiguration {

    @Bean
    CorsWebFilter angularLocalCors(@Value("${hospitalflow.gateway.local-allowed-origin}") String origin) {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(List.of(origin));
        configuration.setAllowedMethods(List.of("GET", "PUT", "PATCH", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/dashboard", configuration);
        source.registerCorsConfiguration("/api/dashboard/**", configuration);
        source.registerCorsConfiguration("/api/history/**", configuration);
        source.registerCorsConfiguration("/api/services/*/forecasts/latest", configuration);
        source.registerCorsConfiguration("/api/events", configuration);
        source.registerCorsConfiguration("/api/quality/**", configuration);
        source.registerCorsConfiguration("/api/reference/**", configuration);
        source.registerCorsConfiguration("/ws", configuration);
        source.registerCorsConfiguration("/ws/**", configuration);
        return new CorsWebFilter(source);
    }
}
