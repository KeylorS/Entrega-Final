package cr.fidespn;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class Partido {
    private final long id;
    private final String jornada;
    private final String fechaHora;
    private final Equipo equipoLocal;
    private final Equipo equipoVisitante;
    private final String corresponsal;
    private final String alineacionLocal;
    private final String alineacionVisitante;
    private final List<Acontecimiento> acontecimientos;
    private final List<Mensaje> mensajes;
    private int golesLocal;
    private int golesVisitante;

    public Partido(String jornada, String fechaHora, Equipo equipoLocal,
            Equipo equipoVisitante, String corresponsal, String alineacionLocal,
            String alineacionVisitante) {
        this(0, jornada, fechaHora, equipoLocal, equipoVisitante, corresponsal,
                alineacionLocal, alineacionVisitante, 0, 0);
    }

    public Partido(long id, String jornada, String fechaHora, Equipo equipoLocal,
            Equipo equipoVisitante, String corresponsal, String alineacionLocal,
            String alineacionVisitante, int golesLocal, int golesVisitante) {
        this.id = id;
        this.jornada = jornada;
        this.fechaHora = fechaHora;
        this.equipoLocal = equipoLocal;
        this.equipoVisitante = equipoVisitante;
        this.corresponsal = corresponsal;
        this.alineacionLocal = alineacionLocal;
        this.alineacionVisitante = alineacionVisitante;
        this.acontecimientos = new ArrayList<>();
        this.mensajes = new ArrayList<>();
        this.golesLocal = golesLocal;
        this.golesVisitante = golesVisitante;
    }

    public long getId() {
        return id;
    }

    public String getJornada() {
        return jornada;
    }

    public String getFechaHora() {
        return fechaHora;
    }

    public Equipo getEquipoLocal() {
        return equipoLocal;
    }

    public Equipo getEquipoVisitante() {
        return equipoVisitante;
    }

    public String getCorresponsal() {
        return corresponsal;
    }

    public String getAlineacionLocal() {
        return alineacionLocal;
    }

    public String getAlineacionVisitante() {
        return alineacionVisitante;
    }

    public synchronized int getGolesLocal() {
        return golesLocal;
    }

    public synchronized int getGolesVisitante() {
        return golesVisitante;
    }

    public synchronized String getMarcador() {
        return golesLocal + " - " + golesVisitante;
    }

    public synchronized List<Acontecimiento> getAcontecimientos() {
        return Collections.unmodifiableList(new ArrayList<>(acontecimientos));
    }

    public synchronized List<Mensaje> getMensajes() {
        return Collections.unmodifiableList(new ArrayList<>(mensajes));
    }

    public synchronized void agregarAcontecimiento(Acontecimiento acontecimiento) {
        acontecimientos.add(acontecimiento);
        acontecimientos.sort(java.util.Comparator.comparingInt(Acontecimiento::getMinuto));
        if ("Gol equipo local".equals(acontecimiento.getTipo())) {
            golesLocal++;
        } else if ("Gol equipo visitante".equals(acontecimiento.getTipo())) {
            golesVisitante++;
        }
    }

    synchronized void cargarAcontecimiento(Acontecimiento acontecimiento) {
        acontecimientos.add(acontecimiento);
        acontecimientos.sort(java.util.Comparator.comparingInt(Acontecimiento::getMinuto));
    }

    public synchronized void agregarMensaje(Mensaje mensaje) {
        mensajes.add(mensaje);
    }

    @Override
    public String toString() {
        return jornada + " | " + fechaHora + " | "
                + equipoLocal + " " + getMarcador() + " " + equipoVisitante;
    }
}
