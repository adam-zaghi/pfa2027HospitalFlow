package fr.hospitalflow.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Arrays;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.cloud.gateway.route.RouteLocator;

@SpringBootTest
class ApiGatewayApplicationTest {

    @Autowired
    private ApplicationContext applicationContext;

    @Test
    void routesEachApiToItsOwningService() {
        RouteLocator routeLocator = applicationContext.getBean("hospitalFlowRoutes", RouteLocator.class);
        boolean dockerProfile = Arrays.asList(applicationContext.getEnvironment().getActiveProfiles()).contains("docker");
        String authService = dockerProfile ? "http://auth-service:8081" : "http://localhost:8081";
        String referenceService = dockerProfile ? "http://reference-service:8082" : "http://localhost:8082";
        String qualityService = dockerProfile ? "http://quality-service:8083" : "http://localhost:8083";
        String activityService = dockerProfile ? "http://activity-service:8084" : "http://localhost:8084";
        String alertService = dockerProfile ? "http://alert-service:8085" : "http://localhost:8085";
        String activityWebSocket = dockerProfile ? "ws://activity-service:8084" : "ws://localhost:8084";
        Map<String, String> destinations = routeLocator.getRoutes()
                .collect(Collectors.toMap(route -> route.getId(), route -> route.getUri().toString()))
                .block(Duration.ofSeconds(5));

        assertThat(destinations)
                .containsEntry("auth-api", authService)
                .containsEntry("reference-api", referenceService)
                .containsEntry("quality-events-api", qualityService)
                .containsEntry("activity-dashboard-api", activityService)
                .containsEntry("alerts-api", alertService)
                .containsEntry("activity-websocket", activityWebSocket);
    }
}
