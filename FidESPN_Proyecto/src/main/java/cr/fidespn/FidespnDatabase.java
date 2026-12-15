package cr.fidespn;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Objects;

final class FidespnDatabase {
    private static final List<String> SCHEMA = List.of(
            """
            CREATE TABLE IF NOT EXISTS USUARIOS (
                nombre_usuario TEXT PRIMARY KEY,
                nombre_completo TEXT NOT NULL,
                rol TEXT NOT NULL CHECK (rol IN ('Administrador', 'Corresponsal', 'Fanatico')),
                password_hash TEXT NOT NULL
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS EQUIPOS (
                equipo_id INTEGER PRIMARY KEY AUTOINCREMENT,
                nombre TEXT NOT NULL UNIQUE
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS JUGADORES (
                jugador_id INTEGER PRIMARY KEY AUTOINCREMENT,
                equipo_id INTEGER NOT NULL,
                nombre TEXT NOT NULL,
                FOREIGN KEY (equipo_id) REFERENCES EQUIPOS(equipo_id) ON DELETE CASCADE,
                UNIQUE (equipo_id, nombre),
                UNIQUE (equipo_id, jugador_id)
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS JORNADAS (
                jornada_id INTEGER PRIMARY KEY AUTOINCREMENT,
                nombre TEXT NOT NULL UNIQUE
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS PARTIDOS (
                partido_id INTEGER PRIMARY KEY AUTOINCREMENT,
                jornada_id INTEGER NOT NULL,
                fecha_hora TEXT NOT NULL,
                equipo_local_id INTEGER NOT NULL,
                equipo_visitante_id INTEGER NOT NULL,
                goles_local INTEGER NOT NULL DEFAULT 0 CHECK (goles_local >= 0),
                goles_visitante INTEGER NOT NULL DEFAULT 0 CHECK (goles_visitante >= 0),
                CHECK (equipo_local_id <> equipo_visitante_id),
                FOREIGN KEY (jornada_id) REFERENCES JORNADAS(jornada_id),
                FOREIGN KEY (equipo_local_id) REFERENCES EQUIPOS(equipo_id),
                FOREIGN KEY (equipo_visitante_id) REFERENCES EQUIPOS(equipo_id)
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS ALINEACIONES (
                partido_id INTEGER NOT NULL,
                equipo_id INTEGER NOT NULL,
                jugador_id INTEGER NOT NULL,
                posicion INTEGER NOT NULL CHECK (posicion > 0),
                PRIMARY KEY (partido_id, equipo_id, jugador_id),
                UNIQUE (partido_id, equipo_id, posicion),
                FOREIGN KEY (partido_id) REFERENCES PARTIDOS(partido_id) ON DELETE CASCADE,
                FOREIGN KEY (equipo_id, jugador_id)
                    REFERENCES JUGADORES(equipo_id, jugador_id)
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS ASIGNACIONES (
                partido_id INTEGER NOT NULL,
                nombre_usuario TEXT NOT NULL,
                PRIMARY KEY (partido_id, nombre_usuario),
                FOREIGN KEY (partido_id) REFERENCES PARTIDOS(partido_id) ON DELETE CASCADE,
                FOREIGN KEY (nombre_usuario) REFERENCES USUARIOS(nombre_usuario)
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS ACONTECIMIENTOS (
                acontecimiento_id INTEGER PRIMARY KEY AUTOINCREMENT,
                partido_id INTEGER NOT NULL,
                tipo TEXT NOT NULL,
                minuto INTEGER NOT NULL CHECK (minuto BETWEEN 0 AND 130),
                descripcion TEXT NOT NULL,
                fecha_hora TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
                FOREIGN KEY (partido_id) REFERENCES PARTIDOS(partido_id) ON DELETE CASCADE
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS EQUIPOS_FAVORITOS (
                nombre_usuario TEXT NOT NULL,
                equipo_id INTEGER NOT NULL,
                PRIMARY KEY (nombre_usuario, equipo_id),
                FOREIGN KEY (nombre_usuario) REFERENCES USUARIOS(nombre_usuario) ON DELETE CASCADE,
                FOREIGN KEY (equipo_id) REFERENCES EQUIPOS(equipo_id) ON DELETE CASCADE
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS MENSAJES (
                mensaje_id INTEGER PRIMARY KEY AUTOINCREMENT,
                partido_id INTEGER NOT NULL,
                nombre_usuario TEXT NOT NULL,
                contenido TEXT NOT NULL,
                fecha_hora TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
                FOREIGN KEY (partido_id) REFERENCES PARTIDOS(partido_id) ON DELETE CASCADE,
                FOREIGN KEY (nombre_usuario) REFERENCES USUARIOS(nombre_usuario)
            )
            """,
            "CREATE INDEX IF NOT EXISTS idx_partidos_jornada ON PARTIDOS(jornada_id)",
            "CREATE INDEX IF NOT EXISTS idx_asignaciones_usuario ON ASIGNACIONES(nombre_usuario)",
            "CREATE INDEX IF NOT EXISTS idx_acontecimientos_partido ON ACONTECIMIENTOS(partido_id, minuto)",
            "CREATE INDEX IF NOT EXISTS idx_mensajes_partido ON MENSAJES(partido_id, mensaje_id)"
    );

    private final String url;

    FidespnDatabase(Path databasePath) throws IOException, SQLException {
        Path absolutePath = Objects.requireNonNull(databasePath, "databasePath")
                .toAbsolutePath().normalize();
        Path parent = absolutePath.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        url = "jdbc:sqlite:" + absolutePath;
        initializeSchema();
    }

    static Path configuredPath() {
        return Path.of(System.getProperty("fidespn.db", "data/fidespn.db"));
    }

    Connection openConnection() throws SQLException {
        Connection connection = DriverManager.getConnection(url);
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys = ON");
        } catch (SQLException ex) {
            try {
                connection.close();
            } catch (SQLException closeException) {
                ex.addSuppressed(closeException);
            }
            throw ex;
        }
        return connection;
    }

    private void initializeSchema() throws SQLException {
        try (Connection connection = openConnection()) {
            connection.setAutoCommit(false);
            try (Statement statement = connection.createStatement()) {
                for (String sql : SCHEMA) {
                    statement.execute(sql);
                }
            }
            connection.commit();
        }
    }
}
