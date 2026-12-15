package cr.fidespn;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FidespnDatabaseTest {
    @TempDir
    Path directorioTemporal;

    @Test
    void creaLasTablasYConservaDatosAlAbrirDeNuevo() throws Exception {
        Path archivo = directorioTemporal.resolve("fidespn.db");
        Set<String> tablasEsperadas = Set.of(
                "USUARIOS", "EQUIPOS", "JUGADORES", "JORNADAS", "PARTIDOS",
                "ALINEACIONES", "ASIGNACIONES", "ACONTECIMIENTOS",
                "EQUIPOS_FAVORITOS", "MENSAJES");

        FidespnDatabase primeraApertura = new FidespnDatabase(archivo);
        try (var connection = primeraApertura.openConnection();
                var statement = connection.createStatement()) {
            Set<String> tablas = new HashSet<>();
            try (var resultado = statement.executeQuery(
                    "SELECT name FROM sqlite_master WHERE type = 'table' "
                    + "AND name NOT LIKE 'sqlite_%'")) {
                while (resultado.next()) {
                    tablas.add(resultado.getString("name"));
                }
            }
            assertEquals(tablasEsperadas, tablas);

            statement.executeUpdate("""
                    INSERT INTO USUARIOS(nombre_usuario, nombre_completo, rol, password_hash)
                    VALUES ('fan-test', 'Fan de prueba', 'Fanatico', 'hash-de-prueba')
                    """);
        }

        FidespnDatabase segundaApertura = new FidespnDatabase(archivo);
        try (var connection = segundaApertura.openConnection();
                var statement = connection.createStatement();
                var resultado = statement.executeQuery(
                        "SELECT nombre_completo FROM USUARIOS WHERE nombre_usuario = 'fan-test'")) {
            assertTrue(resultado.next());
            assertEquals("Fan de prueba", resultado.getString("nombre_completo"));
        }
    }

    @Test
    void activaLasClavesForaneasEnCadaConexion() throws Exception {
        FidespnDatabase database = new FidespnDatabase(
                directorioTemporal.resolve("integridad.db"));

        try (var connection = database.openConnection();
                Statement statement = connection.createStatement()) {
            assertThrows(SQLException.class, () -> statement.executeUpdate("""
                    INSERT INTO EQUIPOS_FAVORITOS(nombre_usuario, equipo_id)
                    VALUES ('usuario-inexistente', 99)
                    """));
        }
    }
}
