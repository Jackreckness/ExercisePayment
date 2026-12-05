package com.jack.common.integration;

import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import org.testcontainers.utility.MountableFile;

/**
 * Provides test containers for integration tests. The containers are started once per test run, 
 * and reused across all tests.
 */
public final class TestContainers {

    private TestContainers() {
    }

    /** Postgres creates the tables from the same scripts the local Docker setup uses. */
    public static PostgreSQLContainer postgres(String database) {
        return new PostgreSQLContainer("postgres:16-alpine")
                .withCopyFileToContainer(
                        MountableFile.forHostPath(System.getProperty("database.tables") + "/" + database),
                        "/docker-entrypoint-initdb.d");
    }

    public static RabbitMQContainer rabbit() {
        return new RabbitMQContainer("rabbitmq:3.13-alpine");
    }
}
