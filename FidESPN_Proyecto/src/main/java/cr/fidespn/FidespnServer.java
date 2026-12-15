package cr.fidespn;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.BindException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class FidespnServer implements AutoCloseable {
    private static final Logger LOGGER = Logger.getLogger(FidespnServer.class.getName());
    private static final DateTimeFormatter FECHA_PARTIDO =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final int HILOS_MAXIMOS = 32;

    private final ServerSocket serverSocket;
    private final ExecutorService conexiones;
    private final FidespnStore store;
    private volatile boolean cerrado;
    private Thread hiloAceptador;

    public FidespnServer(int puerto) throws IOException {
        this(puerto, FidespnDatabase.configuredPath());
    }

    FidespnServer(int puerto, Path rutaBaseDatos) throws IOException {
        serverSocket = new ServerSocket();
        serverSocket.bind(new InetSocketAddress(InetAddress.getLoopbackAddress(), puerto));
        conexiones = Executors.newFixedThreadPool(HILOS_MAXIMOS, tarea -> {
            Thread hilo = new Thread(tarea, "fidespn-cliente");
            hilo.setDaemon(true);
            return hilo;
        });
        try {
            store = new FidespnStore(new FidespnDatabase(rutaBaseDatos));
        } catch (IOException | SQLException ex) {
            try {
                serverSocket.close();
            } catch (IOException closeException) {
                ex.addSuppressed(closeException);
            }
            conexiones.shutdownNow();
            throw new IOException("No se pudo inicializar la base de datos FidESPN.", ex);
        }
    }

    public int getPuerto() {
        return serverSocket.getLocalPort();
    }

    public void iniciar() {
        hiloAceptador = new Thread(this::aceptarConexiones, "fidespn-aceptador");
        hiloAceptador.setDaemon(true);
        hiloAceptador.start();
    }

    public static void iniciarLocalSiHaceFalta(int puerto) throws IOException {
        try {
            FidespnServer servidor = new FidespnServer(puerto);
            servidor.iniciar();
        } catch (BindException ex) {
            new FidespnClient(puerto).comprobarServidor();
        }
    }

    private void aceptarConexiones() {
        while (!cerrado) {
            try {
                Socket socket = serverSocket.accept();
                conexiones.execute(() -> atender(socket));
            } catch (SocketException ex) {
                if (!cerrado) {
                    LOGGER.log(Level.SEVERE, "No se pudo aceptar una conexión.", ex);
                }
                return;
            } catch (IOException ex) {
                if (!cerrado) {
                    LOGGER.log(Level.SEVERE, "Error aceptando una conexión.", ex);
                }
            }
        }
    }

    private void atender(Socket socket) {
        try (socket;
                DataInputStream entrada = new DataInputStream(socket.getInputStream());
                DataOutputStream salida = new DataOutputStream(socket.getOutputStream())) {
            String[] respuesta;
            boolean correcta;
            try {
                socket.setSoTimeout(5000);
                String operacion = entrada.readUTF();
                int cantidad = entrada.readInt();
                if (cantidad < 0 || cantidad > 1000) {
                    throw new IllegalArgumentException("Solicitud inválida.");
                }
                String[] argumentos = new String[cantidad];
                for (int i = 0; i < cantidad; i++) {
                    argumentos[i] = entrada.readUTF();
                }
                respuesta = store.ejecutar(operacion, argumentos);
                correcta = true;
            } catch (IllegalArgumentException ex) {
                respuesta = new String[]{ex.getMessage()};
                correcta = false;
            } catch (SQLException ex) {
                LOGGER.log(Level.SEVERE, "Error al acceder a la base de datos FidESPN.", ex);
                respuesta = new String[]{"No se pudo completar la operación por un error de persistencia."};
                correcta = false;
            }
            salida.writeBoolean(correcta);
            salida.writeInt(respuesta.length);
            for (String campo : respuesta) {
                salida.writeUTF(campo);
            }
            salida.flush();
        } catch (IOException ex) {
            if (!cerrado) {
                LOGGER.log(Level.FINE, "Conexión cerrada antes de completar la solicitud.", ex);
            }
        }
    }

    @Override
    public void close() throws IOException {
        cerrado = true;
        serverSocket.close();
        conexiones.shutdownNow();
    }

    public static void main(String[] args) throws IOException, InterruptedException {
        int puerto = Integer.getInteger("fidespn.port", FidespnClient.PUERTO_PREDETERMINADO);
        FidespnServer servidor = new FidespnServer(puerto);
        servidor.iniciar();
        System.out.println("Servidor FidESPN escuchando en 127.0.0.1:" + servidor.getPuerto());
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try {
                servidor.close();
            } catch (IOException ex) {
                LOGGER.log(Level.WARNING, "No se pudo cerrar el servidor correctamente.", ex);
            }
        }));
        new CountDownLatch(1).await();
    }

    private static final class FidespnStore {
        private static final List<String> NOMBRES_EQUIPO = List.of(
                "Equipo Azul", "Equipo Rojo", "Equipo Verde", "Equipo Amarillo");

        private final FidespnDatabase database;
        private final Map<String, Usuario> usuarios = new ConcurrentHashMap<>();
        private final List<Equipo> equipos = new CopyOnWriteArrayList<>();
        private final Map<String, Equipo> equiposPorNombre = new ConcurrentHashMap<>();
        private final List<Partido> partidos = new CopyOnWriteArrayList<>();

        private FidespnStore(FidespnDatabase database) throws SQLException {
            this.database = database;
            inicializarDatosBase();
            cargarDatos();
        }

        private void inicializarDatosBase() throws SQLException {
            try (Connection connection = database.openConnection()) {
                connection.setAutoCommit(false);
                asegurarUsuario(connection, "Administración", "admin", "Administrador", "admin123");
                asegurarUsuario(connection, "Corresponsal de prueba", "corresponsal",
                        "Corresponsal", "rep123");
                asegurarUsuario(connection, "Segundo corresponsal", "corresponsal2",
                        "Corresponsal", "rep234");
                asegurarUsuario(connection, "Fanático de prueba", "fan", "Fanatico", "fan123");
                for (String nombre : NOMBRES_EQUIPO) {
                    try (PreparedStatement statement = connection.prepareStatement(
                            "INSERT INTO EQUIPOS(nombre) VALUES (?) ON CONFLICT(nombre) DO NOTHING")) {
                        statement.setString(1, nombre);
                        statement.executeUpdate();
                    }
                }

                if (contarFilas(connection, "PARTIDOS") == 0) {
                    String fecha = LocalDate.now().plusDays(8)
                            .format(DateTimeFormatter.ISO_LOCAL_DATE) + " 18:00";
                    insertarPartido(connection, "Jornada 1", fecha, "Equipo Azul", "Equipo Rojo",
                            "corresponsal", "Jugador 1, Jugador 2", "Jugador 3, Jugador 4");
                    insertarPartido(connection, "Jornada 1", fecha, "Equipo Verde",
                            "Equipo Amarillo", "corresponsal2",
                            "Jugador 5, Jugador 6", "Jugador 7, Jugador 8");
                }
                connection.commit();
            }
        }

        private void asegurarUsuario(Connection connection, String nombre, String usuario,
                String rol, String contrasena) throws SQLException {
            try (PreparedStatement consulta = connection.prepareStatement(
                    "SELECT 1 FROM USUARIOS WHERE nombre_usuario = ?")) {
                consulta.setString(1, usuario);
                try (ResultSet resultado = consulta.executeQuery()) {
                    if (resultado.next()) {
                        return;
                    }
                }
            }
            try (PreparedStatement insercion = connection.prepareStatement("""
                    INSERT INTO USUARIOS(nombre_usuario, nombre_completo, rol, password_hash)
                    VALUES (?, ?, ?, ?)
                    """)) {
                insercion.setString(1, usuario);
                insercion.setString(2, nombre);
                insercion.setString(3, rol);
                insercion.setString(4, PasswordHasher.hash(contrasena));
                insercion.executeUpdate();
            }
        }

        private static int contarFilas(Connection connection, String tabla) throws SQLException {
            try (Statement statement = connection.createStatement();
                    ResultSet resultado = statement.executeQuery("SELECT COUNT(*) FROM " + tabla)) {
                resultado.next();
                return resultado.getInt(1);
            }
        }

        private long insertarPartido(Connection connection, String jornada, String fecha,
                String equipoLocal, String equipoVisitante, String corresponsal,
                String alineacionLocal, String alineacionVisitante) throws SQLException {
            long jornadaId;
            try (PreparedStatement insercion = connection.prepareStatement(
                    "INSERT INTO JORNADAS(nombre) VALUES (?) ON CONFLICT(nombre) DO NOTHING")) {
                insercion.setString(1, jornada);
                insercion.executeUpdate();
            }
            try (PreparedStatement consulta = connection.prepareStatement(
                    "SELECT jornada_id FROM JORNADAS WHERE nombre = ?")) {
                consulta.setString(1, jornada);
                try (ResultSet resultado = consulta.executeQuery()) {
                    resultado.next();
                    jornadaId = resultado.getLong(1);
                }
            }

            long equipoLocalId = obtenerEquipoId(connection, equipoLocal);
            long equipoVisitanteId = obtenerEquipoId(connection, equipoVisitante);
            long partidoId;
            try (PreparedStatement insercion = connection.prepareStatement("""
                    INSERT INTO PARTIDOS(
                        jornada_id, fecha_hora, equipo_local_id, equipo_visitante_id)
                    VALUES (?, ?, ?, ?)
                    """)) {
                insercion.setLong(1, jornadaId);
                insercion.setString(2, fecha);
                insercion.setLong(3, equipoLocalId);
                insercion.setLong(4, equipoVisitanteId);
                insercion.executeUpdate();
            }
            try (Statement consulta = connection.createStatement();
                    ResultSet resultado = consulta.executeQuery("SELECT last_insert_rowid()")) {
                resultado.next();
                partidoId = resultado.getLong(1);
            }

            try (PreparedStatement asignacion = connection.prepareStatement("""
                    INSERT INTO ASIGNACIONES(partido_id, nombre_usuario) VALUES (?, ?)
                    """)) {
                asignacion.setLong(1, partidoId);
                asignacion.setString(2, corresponsal);
                asignacion.executeUpdate();
            }
            insertarAlineacion(connection, partidoId, equipoLocalId,
                    nombresAlineacion(alineacionLocal));
            insertarAlineacion(connection, partidoId, equipoVisitanteId,
                    nombresAlineacion(alineacionVisitante));
            return partidoId;
        }

        private static void insertarAlineacion(Connection connection, long partidoId,
                long equipoId, List<String> jugadores) throws SQLException {
            int posicion = 1;
            for (String nombre : jugadores) {
                try (PreparedStatement insercion = connection.prepareStatement("""
                        INSERT INTO JUGADORES(equipo_id, nombre) VALUES (?, ?)
                        ON CONFLICT(equipo_id, nombre) DO NOTHING
                        """)) {
                    insercion.setLong(1, equipoId);
                    insercion.setString(2, nombre);
                    insercion.executeUpdate();
                }

                long jugadorId;
                try (PreparedStatement consulta = connection.prepareStatement("""
                        SELECT jugador_id FROM JUGADORES WHERE equipo_id = ? AND nombre = ?
                        """)) {
                    consulta.setLong(1, equipoId);
                    consulta.setString(2, nombre);
                    try (ResultSet resultado = consulta.executeQuery()) {
                        resultado.next();
                        jugadorId = resultado.getLong(1);
                    }
                }
                try (PreparedStatement alineacion = connection.prepareStatement("""
                        INSERT INTO ALINEACIONES(partido_id, equipo_id, jugador_id, posicion)
                        VALUES (?, ?, ?, ?)
                        """)) {
                    alineacion.setLong(1, partidoId);
                    alineacion.setLong(2, equipoId);
                    alineacion.setLong(3, jugadorId);
                    alineacion.setInt(4, posicion++);
                    alineacion.executeUpdate();
                }
            }
        }

        private static List<String> nombresAlineacion(String alineacion) {
            List<String> nombres = new ArrayList<>();
            Set<String> unicos = new LinkedHashSet<>();
            for (String nombre : alineacion.split(",")) {
                String limpio = nombre.trim();
                if (limpio.isEmpty() || !unicos.add(limpio)) {
                    throw new IllegalArgumentException(
                            "La alineación no puede tener nombres vacíos o repetidos.");
                }
                nombres.add(limpio);
            }
            return nombres;
        }

        private static long obtenerEquipoId(Connection connection, String nombre)
                throws SQLException {
            try (PreparedStatement consulta = connection.prepareStatement(
                    "SELECT equipo_id FROM EQUIPOS WHERE nombre = ?")) {
                consulta.setString(1, nombre);
                try (ResultSet resultado = consulta.executeQuery()) {
                    if (!resultado.next()) {
                        throw new SQLException("No existe el equipo " + nombre + ".");
                    }
                    return resultado.getLong(1);
                }
            }
        }

        private void cargarDatos() throws SQLException {
            try (Connection connection = database.openConnection()) {
                cargarUsuarios(connection);
                cargarEquipos(connection);
                cargarFavoritos(connection);
                cargarPartidos(connection);
            }
        }

        private void cargarUsuarios(Connection connection) throws SQLException {
            try (Statement statement = connection.createStatement();
                    ResultSet resultado = statement.executeQuery("""
                            SELECT nombre_usuario, nombre_completo, rol, password_hash
                            FROM USUARIOS
                            """)) {
                while (resultado.next()) {
                    String username = resultado.getString("nombre_usuario");
                    String nombre = resultado.getString("nombre_completo");
                    String rol = resultado.getString("rol");
                    String hash = resultado.getString("password_hash");
                    Usuario usuario = switch (rol) {
                        case "Administrador" -> new Administrador(nombre, username, hash, true);
                        case "Corresponsal" -> new Corresponsal(nombre, username, hash, true);
                        case "Fanatico" -> new Fanatico(nombre, username, hash, true);
                        default -> throw new SQLException("Rol inválido en la base de datos.");
                    };
                    usuarios.put(username, usuario);
                }
            }
        }

        private void cargarEquipos(Connection connection) throws SQLException {
            try (Statement statement = connection.createStatement();
                    ResultSet resultado = statement.executeQuery(
                            "SELECT nombre FROM EQUIPOS ORDER BY nombre")) {
                while (resultado.next()) {
                    Equipo equipo = new Equipo(resultado.getString("nombre"));
                    equipos.add(equipo);
                    equiposPorNombre.put(equipo.getNombre(), equipo);
                }
            }
        }

        private void cargarFavoritos(Connection connection) throws SQLException {
            Map<String, Set<String>> favoritos = new ConcurrentHashMap<>();
            try (Statement statement = connection.createStatement();
                    ResultSet resultado = statement.executeQuery("""
                            SELECT ef.nombre_usuario, e.nombre
                            FROM EQUIPOS_FAVORITOS ef
                            JOIN EQUIPOS e ON e.equipo_id = ef.equipo_id
                            """)) {
                while (resultado.next()) {
                    favoritos.computeIfAbsent(resultado.getString("nombre_usuario"),
                            ignorado -> new LinkedHashSet<>()).add(resultado.getString("nombre"));
                }
            }
            favoritos.forEach((username, nombres) -> {
                Usuario usuario = usuarios.get(username);
                if (usuario instanceof Fanatico fanatico) {
                    fanatico.guardarEquiposFavoritos(nombres);
                }
            });
        }

        private void cargarPartidos(Connection connection) throws SQLException {
            List<DatosPartido> filas = new ArrayList<>();
            try (Statement statement = connection.createStatement();
                    ResultSet resultado = statement.executeQuery("""
                            SELECT p.partido_id, j.nombre AS jornada, p.fecha_hora,
                                   el.equipo_id AS equipo_local_id, el.nombre AS equipo_local,
                                   ev.equipo_id AS equipo_visitante_id, ev.nombre AS equipo_visitante,
                                   a.nombre_usuario AS corresponsal,
                                   p.goles_local, p.goles_visitante
                            FROM PARTIDOS p
                            JOIN JORNADAS j ON j.jornada_id = p.jornada_id
                            JOIN EQUIPOS el ON el.equipo_id = p.equipo_local_id
                            JOIN EQUIPOS ev ON ev.equipo_id = p.equipo_visitante_id
                            JOIN ASIGNACIONES a ON a.partido_id = p.partido_id
                            ORDER BY p.partido_id
                            """)) {
                while (resultado.next()) {
                    filas.add(new DatosPartido(
                            resultado.getLong("partido_id"),
                            resultado.getString("jornada"),
                            resultado.getString("fecha_hora"),
                            resultado.getLong("equipo_local_id"),
                            resultado.getString("equipo_local"),
                            resultado.getLong("equipo_visitante_id"),
                            resultado.getString("equipo_visitante"),
                            resultado.getString("corresponsal"),
                            resultado.getInt("goles_local"),
                            resultado.getInt("goles_visitante")));
                }
            }

            for (DatosPartido fila : filas) {
                Partido partido = new Partido(fila.id(), fila.jornada(), fila.fechaHora(),
                        equiposPorNombre.get(fila.equipoLocal()),
                        equiposPorNombre.get(fila.equipoVisitante()), fila.corresponsal(),
                        cargarAlineacion(connection, fila.id(), fila.equipoLocalId()),
                        cargarAlineacion(connection, fila.id(), fila.equipoVisitanteId()),
                        fila.golesLocal(), fila.golesVisitante());
                cargarAcontecimientos(connection, partido);
                cargarMensajes(connection, partido);
                partidos.add(partido);
            }
        }

        private static String cargarAlineacion(Connection connection, long partidoId, long equipoId)
                throws SQLException {
            List<String> jugadores = new ArrayList<>();
            try (PreparedStatement consulta = connection.prepareStatement("""
                    SELECT j.nombre
                    FROM ALINEACIONES a
                    JOIN JUGADORES j ON j.jugador_id = a.jugador_id
                    WHERE a.partido_id = ? AND a.equipo_id = ?
                    ORDER BY a.posicion
                    """)) {
                consulta.setLong(1, partidoId);
                consulta.setLong(2, equipoId);
                try (ResultSet resultado = consulta.executeQuery()) {
                    while (resultado.next()) {
                        jugadores.add(resultado.getString("nombre"));
                    }
                }
            }
            return String.join(", ", jugadores);
        }

        private static void cargarAcontecimientos(Connection connection, Partido partido)
                throws SQLException {
            try (PreparedStatement consulta = connection.prepareStatement("""
                    SELECT tipo, minuto, descripcion, fecha_hora
                    FROM ACONTECIMIENTOS
                    WHERE partido_id = ?
                    ORDER BY minuto, acontecimiento_id
                    """)) {
                consulta.setLong(1, partido.getId());
                try (ResultSet resultado = consulta.executeQuery()) {
                    while (resultado.next()) {
                        partido.cargarAcontecimiento(new Acontecimiento(
                                resultado.getString("tipo"),
                                resultado.getInt("minuto"),
                                resultado.getString("descripcion"),
                                LocalDateTime.parse(resultado.getString("fecha_hora"))));
                    }
                }
            }
        }

        private static void cargarMensajes(Connection connection, Partido partido)
                throws SQLException {
            try (PreparedStatement consulta = connection.prepareStatement("""
                    SELECT u.nombre_completo, m.contenido, m.fecha_hora
                    FROM MENSAJES m
                    JOIN USUARIOS u ON u.nombre_usuario = m.nombre_usuario
                    WHERE m.partido_id = ?
                    ORDER BY m.mensaje_id
                    """)) {
                consulta.setLong(1, partido.getId());
                try (ResultSet resultado = consulta.executeQuery()) {
                    while (resultado.next()) {
                        partido.agregarMensaje(new Mensaje(
                                resultado.getString("nombre_completo"),
                                resultado.getString("contenido"),
                                LocalDateTime.parse(resultado.getString("fecha_hora"))));
                    }
                }
            }
        }

        private String[] ejecutar(String operacion, String[] argumentos) throws SQLException {
            return switch (operacion) {
                case "PING" -> new String[]{"FidESPN-1"};
                case "LOGIN" -> iniciarSesion(argumentos);
                case "REGISTER" -> crearPerfil(argumentos);
                case "TEAMS" -> equipos.stream().map(Equipo::getNombre).toArray(String[]::new);
                case "CORRESPONDENTS" -> corresponsales();
                case "MATCHES" -> consultarPartidos(argumentos);
                case "CREATE_MATCH" -> crearPartido(argumentos);
                case "EVENTS" -> consultarAcontecimientos(argumentos);
                case "REPORT_EVENT" -> reportarAcontecimiento(argumentos);
                case "FAVORITES" -> consultarFavoritos(argumentos);
                case "SAVE_FAVORITES" -> guardarFavoritos(argumentos);
                case "CHAT" -> consultarMensajes(argumentos);
                case "SEND_MESSAGE" -> enviarMensaje(argumentos);
                default -> throw new IllegalArgumentException("Operación desconocida.");
            };
        }

        private String[] iniciarSesion(String[] argumentos) {
            exigirCantidad(argumentos, 2);
            Usuario usuario = usuarios.get(argumentos[0]);
            if (usuario == null || !usuario.validarContrasena(argumentos[1])) {
                throw new IllegalArgumentException("Usuario o contraseña incorrectos.");
            }
            return new String[]{usuario.getNombreCompleto(), usuario.getRol()};
        }

        private synchronized String[] crearPerfil(String[] argumentos) throws SQLException {
            exigirCantidad(argumentos, 3);
            String nombre = argumentos[0].trim();
            String username = argumentos[1].trim();
            String clave = argumentos[2];
            if (nombre.isEmpty() || username.isEmpty() || clave.isBlank()) {
                throw new IllegalArgumentException("Complete todos los campos.");
            }
            if (usuarios.containsKey(username)) {
                throw new IllegalArgumentException("Ese nombre de usuario ya existe.");
            }

            Fanatico nuevo = new Fanatico(nombre, username, clave);
            try (Connection connection = database.openConnection()) {
                connection.setAutoCommit(false);
                try (PreparedStatement insercion = connection.prepareStatement("""
                        INSERT INTO USUARIOS(nombre_usuario, nombre_completo, rol, password_hash)
                        VALUES (?, ?, ?, ?)
                        """)) {
                    insercion.setString(1, username);
                    insercion.setString(2, nombre);
                    insercion.setString(3, nuevo.getRol());
                    insercion.setString(4, nuevo.getHashContrasena());
                    insercion.executeUpdate();
                }
                connection.commit();
            }
            usuarios.put(username, nuevo);
            return new String[]{"Perfil creado. Ya puede iniciar sesión."};
        }

        private String[] corresponsales() {
            return usuarios.values().stream()
                    .filter(Corresponsal.class::isInstance)
                    .map(Usuario::getNombreUsuario)
                    .sorted()
                    .toArray(String[]::new);
        }

        private String[] consultarPartidos(String[] argumentos) {
            exigirCantidad(argumentos, 1);
            Usuario usuario = exigirUsuario(argumentos[0]);
            Set<String> favoritos = usuario instanceof Fanatico fanatico
                    ? fanatico.getEquiposFavoritos() : Set.of();
            List<String> filas = new ArrayList<>();
            for (Partido partido : partidos) {
                boolean visible = usuario instanceof Administrador
                        || usuario instanceof Corresponsal
                                && partido.getCorresponsal().equals(usuario.getNombreUsuario())
                        || usuario instanceof Fanatico
                                && (favoritos.contains(partido.getEquipoLocal().getNombre())
                                || favoritos.contains(partido.getEquipoVisitante().getNombre()));
                if (visible) {
                    filas.addAll(List.of(
                            Long.toString(partido.getId()),
                            partido.getJornada(),
                            partido.getFechaHora(),
                            partido.getEquipoLocal().getNombre(),
                            partido.getEquipoVisitante().getNombre(),
                            partido.getCorresponsal(),
                            partido.getAlineacionLocal(),
                            partido.getAlineacionVisitante(),
                            Integer.toString(partido.getGolesLocal()),
                            Integer.toString(partido.getGolesVisitante())));
                }
            }
            return filas.toArray(String[]::new);
        }

        private synchronized String[] crearPartido(String[] argumentos) throws SQLException {
            exigirCantidad(argumentos, 8);
            exigirTipo(exigirUsuario(argumentos[0]), Administrador.class,
                    "Solo el administrador puede programar partidos.");
            String jornada = argumentos[1].trim();
            String fecha = argumentos[2].trim();
            String local = argumentos[3];
            String visitante = argumentos[4];
            String usernameCorresponsal = argumentos[5];
            String alineacionLocal = argumentos[6].trim();
            String alineacionVisitante = argumentos[7].trim();

            if (jornada.isEmpty() || alineacionLocal.isEmpty() || alineacionVisitante.isEmpty()) {
                throw new IllegalArgumentException("Complete jornada y ambas alineaciones.");
            }
            List<String> jugadoresLocales = nombresAlineacion(alineacionLocal);
            List<String> jugadoresVisitantes = nombresAlineacion(alineacionVisitante);
            try {
                LocalDateTime.parse(fecha, FECHA_PARTIDO);
            } catch (DateTimeParseException ex) {
                throw new IllegalArgumentException("La fecha debe tener el formato AAAA-MM-DD HH:MM.");
            }
            Equipo equipoLocal = buscarEquipo(local);
            Equipo equipoVisitante = buscarEquipo(visitante);
            if (equipoLocal == equipoVisitante) {
                throw new IllegalArgumentException("Seleccione dos equipos diferentes.");
            }
            exigirTipo(exigirUsuario(usernameCorresponsal), Corresponsal.class,
                    "Seleccione un corresponsal válido.");

            long partidoId;
            try (Connection connection = database.openConnection()) {
                connection.setAutoCommit(false);
                partidoId = insertarPartido(connection, jornada, fecha, local, visitante,
                        usernameCorresponsal, String.join(", ", jugadoresLocales),
                        String.join(", ", jugadoresVisitantes));
                connection.commit();
            }
            partidos.add(new Partido(partidoId, jornada, fecha, equipoLocal, equipoVisitante,
                    usernameCorresponsal, String.join(", ", jugadoresLocales),
                    String.join(", ", jugadoresVisitantes), 0, 0));
            return new String[]{"Partido agregado."};
        }

        private String[] consultarAcontecimientos(String[] argumentos) {
            exigirCantidad(argumentos, 2);
            Usuario usuario = exigirUsuario(argumentos[0]);
            Partido partido = buscarPartido(argumentos[1]);
            boolean puedeConsultar = usuario instanceof Administrador
                    || usuario instanceof Corresponsal
                            && partido.getCorresponsal().equals(usuario.getNombreUsuario())
                    || usuario instanceof Fanatico fanatico
                            && (fanatico.getEquiposFavoritos().contains(
                                    partido.getEquipoLocal().getNombre())
                            || fanatico.getEquiposFavoritos().contains(
                                    partido.getEquipoVisitante().getNombre()));
            if (!puedeConsultar) {
                throw new IllegalArgumentException("No tiene acceso a los acontecimientos de este partido.");
            }
            return partido.getAcontecimientos().stream()
                    .map(Acontecimiento::toString).toArray(String[]::new);
        }

        private synchronized String[] reportarAcontecimiento(String[] argumentos)
                throws SQLException {
            exigirCantidad(argumentos, 5);
            Partido partido = partidoAsignado(argumentos[0], argumentos[1]);
            int minuto;
            try {
                minuto = Integer.parseInt(argumentos[3]);
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException("El minuto debe ser un número.");
            }
            String descripcion = argumentos[4].trim();
            if (minuto < 0 || minuto > 130) {
                throw new IllegalArgumentException("El minuto debe estar entre 0 y 130.");
            }
            if (descripcion.isEmpty()) {
                throw new IllegalArgumentException("Escriba una descripción.");
            }
            String tipo = argumentos[2];
            if (!Set.of("Gol equipo local", "Gol equipo visitante", "Tarjeta amarilla",
                    "Tarjeta roja", "Situación relevante").contains(tipo)) {
                throw new IllegalArgumentException("Seleccione un tipo de acontecimiento válido.");
            }

            LocalDateTime fechaHora = LocalDateTime.now();
            try (Connection connection = database.openConnection()) {
                connection.setAutoCommit(false);
                try (PreparedStatement insercion = connection.prepareStatement("""
                        INSERT INTO ACONTECIMIENTOS(
                            partido_id, tipo, minuto, descripcion, fecha_hora)
                        VALUES (?, ?, ?, ?, ?)
                        """)) {
                    insercion.setLong(1, partido.getId());
                    insercion.setString(2, tipo);
                    insercion.setInt(3, minuto);
                    insercion.setString(4, descripcion);
                    insercion.setString(5, fechaHora.toString());
                    insercion.executeUpdate();
                }
                String columnaMarcador = switch (tipo) {
                    case "Gol equipo local" -> "goles_local";
                    case "Gol equipo visitante" -> "goles_visitante";
                    default -> null;
                };
                if (columnaMarcador != null) {
                    try (PreparedStatement actualizacion = connection.prepareStatement(
                            "UPDATE PARTIDOS SET " + columnaMarcador
                                    + " = " + columnaMarcador + " + 1 WHERE partido_id = ?")) {
                        actualizacion.setLong(1, partido.getId());
                        actualizacion.executeUpdate();
                    }
                }
                connection.commit();
            }
            partido.agregarAcontecimiento(new Acontecimiento(tipo, minuto, descripcion, fechaHora));
            return new String[]{"Acontecimiento publicado en el partido seleccionado."};
        }

        private String[] consultarFavoritos(String[] argumentos) {
            exigirCantidad(argumentos, 1);
            Usuario usuario = exigirTipo(exigirUsuario(argumentos[0]), Fanatico.class,
                    "Solo un fanático puede consultar sus favoritos.");
            return ((Fanatico) usuario).getEquiposFavoritos().toArray(String[]::new);
        }

        private synchronized String[] guardarFavoritos(String[] argumentos) throws SQLException {
            if (argumentos.length < 1) {
                throw new IllegalArgumentException("Solicitud inválida.");
            }
            Fanatico fanatico = exigirTipo(exigirUsuario(argumentos[0]), Fanatico.class,
                    "Solo un fanático puede guardar sus favoritos.");
            Set<String> favoritos = new LinkedHashSet<>();
            for (int i = 1; i < argumentos.length; i++) {
                favoritos.add(buscarEquipo(argumentos[i]).getNombre());
            }

            try (Connection connection = database.openConnection()) {
                connection.setAutoCommit(false);
                try (PreparedStatement borrar = connection.prepareStatement(
                        "DELETE FROM EQUIPOS_FAVORITOS WHERE nombre_usuario = ?")) {
                    borrar.setString(1, fanatico.getNombreUsuario());
                    borrar.executeUpdate();
                }
                try (PreparedStatement insertar = connection.prepareStatement("""
                        INSERT INTO EQUIPOS_FAVORITOS(nombre_usuario, equipo_id)
                        VALUES (?, ?)
                        """)) {
                    for (String nombreEquipo : favoritos) {
                        insertar.setString(1, fanatico.getNombreUsuario());
                        insertar.setLong(2, obtenerEquipoId(connection, nombreEquipo));
                        insertar.addBatch();
                    }
                    insertar.executeBatch();
                }
                connection.commit();
            }
            fanatico.guardarEquiposFavoritos(favoritos);
            return new String[]{"Equipos favoritos guardados."};
        }

        private String[] consultarMensajes(String[] argumentos) {
            exigirCantidad(argumentos, 2);
            exigirTipo(exigirUsuario(argumentos[0]), Fanatico.class,
                    "Solo un fanático puede consultar el chat.");
            Partido partido = buscarPartido(argumentos[1]);
            return partido.getMensajes().stream().map(Mensaje::toString).toArray(String[]::new);
        }

        private synchronized String[] enviarMensaje(String[] argumentos) throws SQLException {
            exigirCantidad(argumentos, 3);
            Usuario usuario = exigirTipo(exigirUsuario(argumentos[0]), Fanatico.class,
                    "Solo un fanático puede enviar mensajes.");
            Partido partido = buscarPartido(argumentos[1]);
            String contenido = argumentos[2].trim();
            if (contenido.isEmpty()) {
                throw new IllegalArgumentException("Escriba un mensaje antes de enviarlo.");
            }
            LocalDateTime fechaHora = LocalDateTime.now();
            try (Connection connection = database.openConnection()) {
                connection.setAutoCommit(false);
                try (PreparedStatement insercion = connection.prepareStatement("""
                        INSERT INTO MENSAJES(partido_id, nombre_usuario, contenido, fecha_hora)
                        VALUES (?, ?, ?, ?)
                        """)) {
                    insercion.setLong(1, partido.getId());
                    insercion.setString(2, usuario.getNombreUsuario());
                    insercion.setString(3, contenido);
                    insercion.setString(4, fechaHora.toString());
                    insercion.executeUpdate();
                }
                connection.commit();
            }
            partido.agregarMensaje(new Mensaje(usuario.getNombreCompleto(), contenido, fechaHora));
            return new String[]{"Mensaje enviado."};
        }

        private Partido partidoAsignado(String usuario, String id) {
            Corresponsal corresponsal = exigirTipo(exigirUsuario(usuario), Corresponsal.class,
                    "Solo un corresponsal puede reportar acontecimientos.");
            Partido partido = buscarPartido(id);
            if (!partido.getCorresponsal().equals(corresponsal.getNombreUsuario())) {
                throw new IllegalArgumentException("El partido no está asignado a este corresponsal.");
            }
            return partido;
        }

        private Partido buscarPartido(String id) {
            long idPartido;
            try {
                idPartido = Long.parseLong(id);
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException("El partido seleccionado no es válido.");
            }
            return partidos.stream().filter(partido -> partido.getId() == idPartido)
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Partido no encontrado."));
        }

        private Equipo buscarEquipo(String nombre) {
            Equipo equipo = equiposPorNombre.get(nombre);
            if (equipo == null) {
                throw new IllegalArgumentException("Seleccione un equipo válido.");
            }
            return equipo;
        }

        private Usuario exigirUsuario(String nombreUsuario) {
            Usuario usuario = usuarios.get(nombreUsuario);
            if (usuario == null) {
                throw new IllegalArgumentException("Usuario no encontrado.");
            }
            return usuario;
        }

        private static <T extends Usuario> T exigirTipo(
                Usuario usuario, Class<T> tipo, String mensaje) {
            if (!tipo.isInstance(usuario)) {
                throw new IllegalArgumentException(mensaje);
            }
            return tipo.cast(usuario);
        }

        private static void exigirCantidad(String[] argumentos, int esperada) {
            if (argumentos.length != esperada) {
                throw new IllegalArgumentException("Solicitud inválida.");
            }
        }

        private record DatosPartido(
                long id,
                String jornada,
                String fechaHora,
                long equipoLocalId,
                String equipoLocal,
                long equipoVisitanteId,
                String equipoVisitante,
                String corresponsal,
                int golesLocal,
                int golesVisitante) {
        }
    }
}
