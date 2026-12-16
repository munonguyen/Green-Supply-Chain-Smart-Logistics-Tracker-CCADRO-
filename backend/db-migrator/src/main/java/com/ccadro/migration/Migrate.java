package com.ccadro.migration;

import org.flywaydb.core.Flyway;

/** Deployment-only executable. Credentials are read from the environment, never arguments/logs. */
public final class Migrate {
  private Migrate() {}

  public static void main(String[] args) {
    if (args.length != 0) throw new IllegalArgumentException("Only migrate is supported");
    try {
      Flyway.configure()
          .dataSource(required("FLYWAY_URL"), required("FLYWAY_USER"), required("FLYWAY_PASSWORD"))
          .locations(required("FLYWAY_LOCATIONS"))
          .cleanDisabled(true)
          .baselineOnMigrate(false)
          .validateMigrationNaming(true)
          .connectRetries(30)
          .load()
          .migrate();
    } catch (RuntimeException failure) {
      // JDBC/Flyway exceptions can contain connection details. Keep deployment logs nonsecret.
      System.err.println("Migration failed: " + failure.getClass().getSimpleName());
      System.exit(1);
    }
  }

  private static String required(String name) {
    String value = System.getenv(name);
    if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing " + name);
    return value;
  }
}
