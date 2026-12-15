package cr.fidespn;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;

public final class FidespnClient {
    public static final int PUERTO_PREDETERMINADO = 5050;
    private static final int TIEMPO_ESPERA_MS = 3000;

    private final InetAddress direccion;
    private final int puerto;

    public FidespnClient(int puerto) throws IOException {
        this.direccion = InetAddress.getLoopbackAddress();
        this.puerto = puerto;
    }

    public void comprobarServidor() throws IOException {
        String[] respuesta = solicitar("PING");
        if (respuesta.length != 1 || !"FidESPN-1".equals(respuesta[0])) {
            throw new IOException("El puerto " + puerto + " está ocupado por otro servicio.");
        }
    }

    public Usuario iniciarSesion(String usuario, String contrasena) throws IOException {
        String[] respuesta = solicitar("LOGIN", usuario, contrasena);
        if (respuesta.length != 2) {
            throw new IOException("Respuesta inválida del servidor al iniciar sesión.");
        }
        return switch (respuesta[1]) {
            case "Administrador" -> new Administrador(respuesta[0], usuario, contrasena);
            case "Corresponsal" -> new Corresponsal(respuesta[0], usuario, contrasena);
            case "Fanatico" -> new Fanatico(respuesta[0], usuario, contrasena);
            default -> throw new IOException("El servidor devolvió un rol desconocido.");
        };
    }

    public void crearPerfil(String nombre, String usuario, String contrasena) throws IOException {
        solicitar("REGISTER", nombre, usuario, contrasena);
    }

    public List<String> consultarEquipos() throws IOException {
        return List.of(solicitar("TEAMS"));
    }

    public List<String> consultarCorresponsales() throws IOException {
        return List.of(solicitar("CORRESPONDENTS"));
    }

    public List<Partido> consultarPartidos(String usuario) throws IOException {
        String[] respuesta = solicitar("MATCHES", usuario);
        final int camposPorPartido = 10;
        if (respuesta.length % camposPorPartido != 0) {
            throw new IOException("Respuesta inválida del servidor al consultar partidos.");
        }
        List<Partido> partidos = new ArrayList<>();
        for (int i = 0; i < respuesta.length; i += camposPorPartido) {
            try {
                partidos.add(new Partido(
                        Long.parseLong(respuesta[i]),
                        respuesta[i + 1],
                        respuesta[i + 2],
                        new Equipo(respuesta[i + 3]),
                        new Equipo(respuesta[i + 4]),
                        respuesta[i + 5],
                        respuesta[i + 6],
                        respuesta[i + 7],
                        Integer.parseInt(respuesta[i + 8]),
                        Integer.parseInt(respuesta[i + 9])));
            } catch (NumberFormatException ex) {
                throw new IOException("El servidor devolvió datos de partido inválidos.", ex);
            }
        }
        return partidos;
    }

    public void programarPartido(String usuario, String jornada, String fechaHora,
            String equipoLocal, String equipoVisitante, String corresponsal,
            String alineacionLocal, String alineacionVisitante) throws IOException {
        solicitar("CREATE_MATCH", usuario, jornada, fechaHora, equipoLocal, equipoVisitante,
                corresponsal, alineacionLocal, alineacionVisitante);
    }

    public List<String> consultarAcontecimientos(String usuario, long partidoId)
            throws IOException {
        return List.of(solicitar("EVENTS", usuario, Long.toString(partidoId)));
    }

    public void reportarAcontecimiento(String usuario, long partidoId, String tipo,
            String minuto, String descripcion) throws IOException {
        solicitar("REPORT_EVENT", usuario, Long.toString(partidoId), tipo, minuto, descripcion);
    }

    public List<String> consultarFavoritos(String usuario) throws IOException {
        return List.of(solicitar("FAVORITES", usuario));
    }

    public void guardarFavoritos(String usuario, List<String> favoritos) throws IOException {
        String[] argumentos = new String[favoritos.size() + 1];
        argumentos[0] = usuario;
        for (int i = 0; i < favoritos.size(); i++) {
            argumentos[i + 1] = favoritos.get(i);
        }
        solicitar("SAVE_FAVORITES", argumentos);
    }

    public List<String> consultarMensajes(String usuario, long partidoId) throws IOException {
        return List.of(solicitar("CHAT", usuario, Long.toString(partidoId)));
    }

    public void enviarMensaje(String usuario, long partidoId, String contenido)
            throws IOException {
        solicitar("SEND_MESSAGE", usuario, Long.toString(partidoId), contenido);
    }

    private String[] solicitar(String operacion, String... argumentos) throws IOException {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(direccion, puerto), TIEMPO_ESPERA_MS);
            socket.setSoTimeout(TIEMPO_ESPERA_MS);
            DataOutputStream salida = new DataOutputStream(socket.getOutputStream());
            salida.writeUTF(operacion);
            salida.writeInt(argumentos.length);
            for (String argumento : argumentos) {
                salida.writeUTF(argumento);
            }
            salida.flush();

            DataInputStream entrada = new DataInputStream(socket.getInputStream());
            boolean correcta = entrada.readBoolean();
            int cantidad = entrada.readInt();
            if (cantidad < 0 || cantidad > 10000) {
                throw new IOException("Respuesta inválida del servidor.");
            }
            String[] respuesta = new String[cantidad];
            for (int i = 0; i < cantidad; i++) {
                respuesta[i] = entrada.readUTF();
            }
            if (!correcta) {
                throw new IllegalArgumentException(
                        respuesta.length == 0 ? "La solicitud no pudo completarse." : respuesta[0]);
            }
            return respuesta;
        } catch (EOFException ex) {
            throw new IOException("El servidor cerró la conexión sin completar la respuesta.", ex);
        }
    }
}
