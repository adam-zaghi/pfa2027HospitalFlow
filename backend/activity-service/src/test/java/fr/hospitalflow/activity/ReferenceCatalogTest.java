package fr.hospitalflow.activity;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class ReferenceCatalogTest {

    @Test
    void readsSnapshotOnceAndMapsLegacySurgeryCode() throws Exception {
        AtomicInteger requests = new AtomicInteger();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/internal/reference/snapshot", exchange -> {
            requests.incrementAndGet();
            byte[] body = "{\"services\":[{\"code\":\"CHI\",\"physicalBeds\":30,\"active\":true}]}"
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (var output = exchange.getResponseBody()) {
                output.write(body);
            }
        });
        server.start();
        try {
            ReferenceCatalog catalog = new ReferenceCatalog(
                    "http://127.0.0.1:" + server.getAddress().getPort(), Duration.ofMinutes(5), new ObjectMapper());
            assertThat(catalog.physicalBeds("SUR")).isEqualTo(30);
            assertThat(catalog.physicalBeds("SUR")).isEqualTo(30);
            assertThat(requests.get()).isEqualTo(1);
        } finally {
            server.stop(0);
        }
    }
}
