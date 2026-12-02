package dev.cwhead.GravesXProxy.config;

import java.util.Map;

/**
 * The "database" section of the proxy config.
 *
 * @param enabled whether the global database is used instead of graves.txt
 * @param type database type: MYSQL, MARIADB, POSTGRESQL or MSSQL
 * @param host database host name
 * @param port database port, or 0 for the type's default port
 * @param name database name
 * @param username database user
 * @param password database password
 * @param tablePrefix prefix for the table name
 * @param options extra JDBC connection properties
 */
public record DatabaseConfig(boolean enabled, String type, String host, int port, String name, String username, String password, String tablePrefix, Map<String, String> options) {
    /**
     * Creates the settings used when the config has no database section: disabled, with default values.
     *
     * @return disabled database settings
     */
    public static DatabaseConfig disabled() {
        return new DatabaseConfig(false, "MYSQL", "localhost", 0, "gravesx", "", "", "gravesx_", Map.of());
    }
}
