package ru.expram.patcher;

import org.junit.jupiter.api.Test;
import org.reflections.Reflections;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.testcontainers.containers.ComposeContainer;
import org.testcontainers.containers.ContainerState;
import org.testcontainers.containers.output.Slf4jLogConsumer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.io.File;
import java.lang.reflect.Modifier;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers
public class NexusContainerTest {

    private static final Logger log =
            LoggerFactory.getLogger(NexusContainerTest.class);

    private static final String SERVICE = "nexus-1";
    private static final int PORT = 8081;
    private static final String STATUS_PATH = "/service/rest/v1/status";

    @Container
    static ComposeContainer env =
            new ComposeContainer(
                    new File("src/test/resources/docker-compose.yaml"))
                    .withBuild(true)
                    .withLogConsumer(SERVICE,
                            new Slf4jLogConsumer(log).withPrefix("NEXUS"))
                    .withExposedService(SERVICE, PORT,
                            Wait.forHttp(STATUS_PATH)
                                    .forStatusCode(200)
                                    .withStartupTimeout(Duration.ofMinutes(5)));

    @Test
    void shouldContainEnterpriseEdition() {
        String logs = getLogs();

        assertTrue(
                logs.contains("Started Sonatype Nexus ENTERPRISE"),
                "Logs do not contain 'Started Sonatype Nexus ENTERPRISE'"
        );
    }

    @Test
    void shouldPersistedProEdition() {
        String logs = getLogs();

        assertTrue(
                logs.contains("Re-asserted persisted Nexus license state at startup: resolved product 'PRO'"),
                "Logs do not contain 'Re-asserted persisted Nexus license state at startup: resolved product 'PRO''"
        );
    }

    @Test
    void shouldStartNexus() throws Exception {
        assertTrue(getNexusContainer().isRunning());

        String url = String.format(
                "http://%s:%d%s",
                env.getServiceHost(SERVICE, PORT),
                env.getServicePort(SERVICE, PORT),
                STATUS_PATH
        );

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(10))
                .GET()
                .build();

        HttpResponse<Void> response = HttpClient.newHttpClient()
                .send(request, HttpResponse.BodyHandlers.discarding());

        assertEquals(200, response.statusCode(),
                "Nexus is not ready");
    }

    @Test
    void shouldApplyAllPatches() {
        Reflections reflections = new Reflections("ru.expram.patcher");

        long expected = reflections.getSubTypesOf(Patch.class)
                .stream()
                .filter(clazz -> !clazz.isInterface())
                .filter(clazz -> !Modifier.isAbstract(clazz.getModifiers()))
                .count();

        long actual = getLogs()
                .lines()
                .filter(line -> line.startsWith("[+] ") && line.contains(" patched."))
                .count();

        assertTrue(expected > 0, "No patch implementations found");

        assertEquals(expected, actual,
                "Not all patches were applied");
    }

    private ContainerState getNexusContainer() {
        return env.getContainerByServiceName(SERVICE)
                .orElseThrow(() ->
                        new IllegalStateException("Nexus container not found"));
    }

    private String getLogs() {
        return getNexusContainer().getLogs();
    }
}