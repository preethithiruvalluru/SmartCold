import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/** Checks that Java can reach the SmartCold database, the same way Spring Boot will in Phase 3. */
public class TestConnection {

    public static void main(String[] args) {
        String url = System.getenv().getOrDefault("SMARTCOLD_DB_URL",
                "jdbc:mysql://localhost:3306/smartcold"
                        + "?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true");
        String user = System.getenv().getOrDefault("SMARTCOLD_DB_USER", "smartcold_app");

        // The password is never written in this file
        String password = System.getenv("SMARTCOLD_DB_PASSWORD");
        if (password == null) {
            password = new String(System.console().readPassword("Password for %s: ", user));
        }

        try (Connection db = DriverManager.getConnection(url, user, password);
             Statement statement = db.createStatement()) {

            System.out.println("Connected to MySQL " + db.getMetaData().getDatabaseProductVersion());

            try (ResultSet rs = statement.executeQuery(
                    "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = 'smartcold'")) {
                rs.next();
                System.out.println("Tables found: " + rs.getInt(1));
            }

            System.out.println("Latest temperature per unit:");
            try (ResultSet rs = statement.executeQuery(
                    "SELECT u.code, r.temperature_c, r.source FROM storage_units u "
                            + "JOIN temperature_readings r ON r.id = (SELECT id FROM temperature_readings "
                            + "WHERE storage_unit_id = u.id ORDER BY recorded_at DESC LIMIT 1) ORDER BY u.id")) {
                while (rs.next()) {
                    System.out.printf("  %-10s %7.2f C  (%s)%n",
                            rs.getString(1), rs.getDouble(2), rs.getString(3));
                }
            }
            System.out.println("CONNECTION OK");

        } catch (SQLException e) {
            System.out.println("CONNECTION FAILED: " + e.getMessage());
            System.exit(1);
        }
    }
}
