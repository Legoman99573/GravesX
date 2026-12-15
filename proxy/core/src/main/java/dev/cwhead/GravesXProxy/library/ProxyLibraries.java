package dev.cwhead.GravesXProxy.library;

import com.alessiodp.libby.LibraryManager;
import dev.cwhead.GravesXCommon.libby.LibraryLoader;
import dev.cwhead.GravesXCommon.libby.LibraryLog;
import dev.cwhead.GravesXCommon.libby.LibraryRequest;
import dev.cwhead.GravesXCommon.libby.LoadResult;
import dev.cwhead.GravesXProxy.platform.ProxyPlatform;
import dev.cwhead.GravesXProxy.storage.SqlDialect;

/**
 * Downloads the runtime libraries the proxy needs (snakeyaml and the JDBC driver of the configured
 * database) through the shared Libby loader in {@code gravesx-common}, instead of bundling them in the jar.
 * Only Libby itself is shaded.
 *
 * <p>Coordinates use {@code {}} for dots so the shade plugin never rewrites them as class names.</p>
 */
public final class ProxyLibraries {
    private static final String SNAKEYAML_VERSION = "2.2";

    private final LibraryLoader loader;
    private final ProxyPlatform platform;

    /**
     * Creates the library loader.
     *
     * @param manager the Libby library manager of the proxy platform
     * @param platform the proxy platform, used for logging
     */
    public ProxyLibraries(LibraryManager manager, ProxyPlatform platform) {
        this.platform = platform;
        this.loader = new LibraryLoader(manager, new LibraryLog() {
            @Override
            public void debug(String message) {
                // quiet on proxies; the "Downloading library" line below is enough
            }

            @Override
            public void warn(String message) {
                platform.warn(message);
            }

            @Override
            public void error(String message, Throwable error) {
                platform.warn(message + " (" + error + ")");
            }
        });
    }

    /**
     * snakeyaml reads config.yml, so it has to be on the class path before the config is read.
     */
    public void loadYaml() {
        if (LibraryLoader.isPresent("org.yaml.snakeyaml.Yaml", ProxyLibraries.class.getClassLoader())) {
            return;
        }
        load("org{}yaml", "snakeyaml", SNAKEYAML_VERSION);
    }

    /**
     * Loads the JDBC driver for the given database type. Throws if it cannot be downloaded.
     *
     * @param dialect the configured database type
     * @throws IllegalStateException if the driver cannot be downloaded or loaded
     */
    public void loadDriver(SqlDialect dialect) {
        if (LibraryLoader.isPresent(dialect.driverClass, ProxyLibraries.class.getClassLoader())) {
            return;
        }
        switch (dialect) {
            case MYSQL -> load("com{}mysql", "mysql-connector-j", "8.4.0");
            case MARIADB -> load("org{}mariadb{}jdbc", "mariadb-java-client", "3.5.1");
            case POSTGRESQL -> load("org{}postgresql", "postgresql", "42.7.4");
            case MSSQL -> load("com{}microsoft{}sqlserver", "mssql-jdbc", "12.8.1.jre11");
        }
    }

    /**
     * Downloads one artifact from Maven Central and adds it to the class path.
     *
     * @param group the group id, with {@code {}} instead of dots
     * @param artifact the artifact id
     * @param version the version
     * @throws IllegalStateException if the artifact cannot be loaded
     */
    private void load(String group, String artifact, String version) {
        LibraryRequest request = LibraryRequest.builder().coordinates(group, artifact, version).transitive(false).build();

        platform.info("Downloading library " + request.label());

        if (loader.useMavenCentral().load(request) != LoadResult.LOADED) {
            throw new IllegalStateException("Could not load library " + request.label());
        }
    }
}
