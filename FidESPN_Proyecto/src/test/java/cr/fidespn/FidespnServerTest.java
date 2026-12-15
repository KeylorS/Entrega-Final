package cr.fidespn;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FidespnServerTest {
    @TempDir
    Path directorioTemporal;

    private FidespnServer servidor;
    private FidespnClient cliente;
    private Path rutaBaseDatos;

    @BeforeEach
    void iniciarServidor() throws IOException {
        rutaBaseDatos = directorioTemporal.resolve("fidespn.db");
        servidor = new FidespnServer(0, rutaBaseDatos);
        servidor.iniciar();
        cliente = new FidespnClient(servidor.getPuerto());
    }

    @AfterEach
    void cerrarServidor() throws IOException {
        servidor.close();
    }

    @Test
    void registraFanaticoYFiltraPartidosPorFavoritos() throws IOException {
        cliente.crearPerfil("Fanático nuevo", "nuevo", "clave");
        Usuario usuario = cliente.iniciarSesion("nuevo", "clave");

        assertInstanceOf(Fanatico.class, usuario);
        assertTrue(cliente.consultarPartidos("nuevo").isEmpty());

        cliente.guardarFavoritos("nuevo", List.of("Equipo Azul"));
        List<Partido> partidos = cliente.consultarPartidos("nuevo");
        assertEquals(1, partidos.size());
        assertEquals("Equipo Azul", partidos.get(0).getEquipoLocal().getNombre());

        cliente.guardarFavoritos("nuevo", List.of("Equipo Verde"));
        assertEquals("Equipo Verde",
                cliente.consultarPartidos("nuevo").get(0).getEquipoLocal().getNombre());
    }

    @Test
    void restringeReportesAlCorresponsalAsignadoYActualizaMarcador() throws IOException {
        List<Partido> asignados = cliente.consultarPartidos("corresponsal");
        List<Partido> ajenos = cliente.consultarPartidos("corresponsal2");
        assertFalse(asignados.isEmpty());
        assertFalse(ajenos.isEmpty());

        Partido partido = asignados.get(0);
        Partido ajeno = ajenos.get(0);
        cliente.programarPartido("admin", "Jornada de prueba", "2026-12-01 18:00",
                "Equipo Azul", "Equipo Verde", "corresponsal",
                "Alineación local", "Alineación visitante");
        Partido programado = cliente.consultarPartidos("admin").stream()
                .filter(p -> p.getJornada().equals("Jornada de prueba"))
                .findFirst().orElseThrow();
        assertEquals("Alineación local", programado.getAlineacionLocal());
        assertEquals("Alineación visitante", programado.getAlineacionVisitante());

        assertThrows(IllegalArgumentException.class, () -> cliente.reportarAcontecimiento(
                "corresponsal", ajeno.getId(), "Gol equipo local", "1", "No autorizado"));

        cliente.reportarAcontecimiento(
                "corresponsal", partido.getId(), "Gol equipo local", "45", "Gol");
        cliente.reportarAcontecimiento(
                "corresponsal", partido.getId(), "Tarjeta amarilla", "12", "Falta");

        List<String> acontecimientos = cliente.consultarAcontecimientos(
                "corresponsal", partido.getId());
        assertTrue(acontecimientos.get(0).contains("12'"));
        cliente.guardarFavoritos("fan", List.of(partido.getEquipoLocal().getNombre()));
        assertTrue(cliente.consultarAcontecimientos("fan", partido.getId()).get(1)
                .contains("Gol"));
        assertEquals("1 - 0", cliente.consultarPartidos("admin").stream()
                .filter(p -> p.getId() == partido.getId())
                .findFirst().orElseThrow().getMarcador());
    }

    @Test
    void procesaMensajesSimultaneosDeVariosClientes() throws Exception {
        Partido partido = cliente.consultarPartidos("corresponsal").get(0);
        cliente.guardarFavoritos("fan", List.of(partido.getEquipoLocal().getNombre()));
        int cantidadMensajes = 12;
        ExecutorService remitentes = Executors.newFixedThreadPool(6);
        try {
            List<Future<?>> envios = new ArrayList<>();
            for (int i = 0; i < cantidadMensajes; i++) {
                int numero = i;
                envios.add(remitentes.submit(() -> {
                    try {
                        cliente.enviarMensaje("fan", partido.getId(), "Mensaje " + numero);
                    } catch (IOException ex) {
                        throw new RuntimeException(ex);
                    }
                }));
            }
            for (Future<?> envio : envios) {
                envio.get();
            }
        } finally {
            remitentes.shutdownNow();
        }

        assertEquals(cantidadMensajes,
                cliente.consultarMensajes("fan", partido.getId()).size());
    }

    @Test
    void conservaDatosAlReiniciarElServidorYGuardaHashDeContrasena() throws Exception {
        cliente.crearPerfil("Fanático persistente", "persistente", "clave-segura");
        cliente.programarPartido("admin", "Jornada persistente", "2027-01-03 18:00",
                "Equipo Azul", "Equipo Verde", "corresponsal",
                "Jugador nuevo 1, Jugador nuevo 2", "Jugador visitante 1");
        Partido partido = cliente.consultarPartidos("admin").stream()
                .filter(p -> p.getJornada().equals("Jornada persistente"))
                .findFirst().orElseThrow();
        cliente.guardarFavoritos("persistente", List.of("Equipo Azul"));
        cliente.reportarAcontecimiento("corresponsal", partido.getId(),
                "Gol equipo local", "15", "Gol persistido");
        cliente.enviarMensaje("persistente", partido.getId(), "Mensaje persistido");

        try (var connection = new FidespnDatabase(rutaBaseDatos).openConnection();
                var statement = connection.prepareStatement("""
                        SELECT password_hash FROM USUARIOS WHERE nombre_usuario = ?
                        """)) {
            statement.setString(1, "persistente");
            try (var resultado = statement.executeQuery()) {
                assertTrue(resultado.next());
                assertNotEquals("clave-segura", resultado.getString("password_hash"));
                assertTrue(resultado.getString("password_hash").startsWith("pbkdf2$"));
            }
        }

        servidor.close();
        servidor = new FidespnServer(0, rutaBaseDatos);
        servidor.iniciar();
        cliente = new FidespnClient(servidor.getPuerto());

        assertInstanceOf(Fanatico.class, cliente.iniciarSesion("persistente", "clave-segura"));
        assertEquals(List.of("Equipo Azul"), cliente.consultarFavoritos("persistente"));
        Partido recuperado = cliente.consultarPartidos("persistente").stream()
                .filter(p -> p.getId() == partido.getId())
                .findFirst().orElseThrow();
        assertEquals("1 - 0", recuperado.getMarcador());
        assertEquals("Jugador nuevo 1, Jugador nuevo 2", recuperado.getAlineacionLocal());
        assertTrue(cliente.consultarAcontecimientos("persistente", recuperado.getId()).get(0)
                .contains("Gol persistido"));
        assertTrue(cliente.consultarMensajes("persistente", recuperado.getId()).get(0)
                .contains("Mensaje persistido"));
    }
}
