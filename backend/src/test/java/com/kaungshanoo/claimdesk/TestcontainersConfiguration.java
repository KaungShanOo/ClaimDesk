package com.kaungshanoo.claimdesk;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/** Real PostgreSQL and a moto S3 emulator in Docker, started once per test context. */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgresContainer() {
        return new PostgreSQLContainer(DockerImageName.parse("postgres:17-alpine"));
    }

    @Bean
    GenericContainer<?> s3Container() {
        return new GenericContainer<>(DockerImageName.parse("motoserver/moto:5.2.6"))
                .withExposedPorts(5000)
                .waitingFor(Wait.forHttp("/").forStatusCode(200));
    }

    @Bean
    DynamicPropertyRegistrar s3Properties(GenericContainer<?> s3Container) {
        return registry -> {
            registry.add("app.storage.endpoint",
                    () -> "http://" + s3Container.getHost() + ":" + s3Container.getMappedPort(5000));
            registry.add("app.storage.create-bucket", () -> "true");
        };
    }
}
