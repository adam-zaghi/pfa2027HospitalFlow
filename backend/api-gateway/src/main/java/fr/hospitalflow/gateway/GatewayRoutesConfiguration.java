package fr.hospitalflow.gateway;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class GatewayRoutesConfiguration {

    @Bean
    RouteLocator hospitalFlowRoutes(
            RouteLocatorBuilder builder,
            @Value("${hospitalflow.services.auth}") String authService,
            @Value("${hospitalflow.services.reference}") String referenceService,
            @Value("${hospitalflow.services.quality}") String qualityService,
            @Value("${hospitalflow.services.activity}") String activityService,
            @Value("${hospitalflow.services.alert}") String alertService,
            @Value("${hospitalflow.services.activity-websocket}") String activityWebSocket) {
        return builder.routes()
                .route("auth-api", route -> route.path("/api/auth/**", "/api/users/**").uri(authService))
                .route("reference-api", route -> route.path("/api/reference/**").uri(referenceService))
                .route("quality-events-api", route -> route.path("/api/events/**", "/api/quality/**").uri(qualityService))
                .route("activity-dashboard-api", route -> route.path("/api/dashboard", "/api/dashboard/**", "/api/history/**", "/api/services/*/forecasts/latest").uri(activityService))
                .route("alerts-api", route -> route.path("/api/alerts/**").uri(alertService))
                .route("activity-websocket", route -> route.path("/ws", "/ws/**").uri(activityWebSocket))
                .build();
    }
}
