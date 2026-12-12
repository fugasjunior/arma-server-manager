package cz.forgottenempire.servermanager.additionalserver

import cz.forgottenempire.servermanager.support.AbstractIntegrationTest
import org.assertj.core.api.Assertions.assertThat
import org.flywaydb.core.Flyway
import org.junit.jupiter.api.Test
import java.sql.Connection
import java.sql.DriverManager

/** Runs the additional server migration on hand-inserted rows, like the ones on existing installations. */
class AdditionalServerMigrationTest : AbstractIntegrationTest() {

    private val database = "additional_server_migration"

    @Test
    fun `migration renumbers id 0, keeps paths and generates new ids`() {
        recreateDatabase()
        flyway(target = "1.3.22").migrate()
        execute(
            """
            INSERT INTO additional_server (id, name, server_dir, command, image_url, auto_start)
            VALUES (0, 'Minecraft', '/srv/minecraft', '/srv/scripts/minecraft.sh', NULL, TRUE),
                   (1, 'Valheim', '/srv/valheim', '/srv/scripts/valheim.sh', NULL, FALSE)
            """,
        )

        flyway(target = "latest").migrate()
        execute("INSERT INTO additional_server (name, working_directory, executable) VALUES ('New', '/srv', '/srv/a')")

        val rows =
            query("SELECT id, name, working_directory, executable, auto_start FROM additional_server ORDER BY id")
        assertThat(rows).containsExactly(
            listOf(1L, "Valheim", "/srv/valheim", "/srv/scripts/valheim.sh", false),
            listOf(2L, "Minecraft", "/srv/minecraft", "/srv/scripts/minecraft.sh", true),
            listOf(3L, "New", "/srv", "/srv/a", false),
        )
    }

    private fun recreateDatabase() = rootConnection("").use { connection ->
        connection.createStatement().use {
            it.execute("DROP DATABASE IF EXISTS $database")
            it.execute("CREATE DATABASE $database")
        }
    }

    private fun flyway(target: String) = Flyway.configure()
        .dataSource(url(database), "root", mysql.password)
        .locations("classpath:db/migration")
        .target(target)
        .load()

    private fun execute(sql: String) = rootConnection(database).use { connection ->
        connection.createStatement().use { it.execute(sql) }
    }

    private fun query(sql: String): List<List<Any>> = rootConnection(database).use { connection ->
        connection.createStatement().use { statement ->
            statement.executeQuery(sql).use { result ->
                buildList {
                    while (result.next()) {
                        add(
                            listOf(
                                result.getLong(1),
                                result.getString(2),
                                result.getString(3),
                                result.getString(4),
                                result.getBoolean(5),
                            ),
                        )
                    }
                }
            }
        }
    }

    private fun rootConnection(database: String): Connection =
        DriverManager.getConnection(url(database), "root", mysql.password)

    private fun url(database: String) = "jdbc:mysql://${mysql.host}:${mysql.getMappedPort(3306)}/$database"
}
