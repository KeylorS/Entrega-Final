package cr.fidespn;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public class Acontecimiento {
    private final String tipo;
    private final int minuto;
    private final String descripcion;
    private final LocalDateTime fechaHora;

    public Acontecimiento(String tipo, int minuto, String descripcion) {
        this(tipo, minuto, descripcion, LocalDateTime.now());
    }

    public Acontecimiento(String tipo, int minuto, String descripcion, LocalDateTime fechaHora) {
        this.tipo = tipo;
        this.minuto = minuto;
        this.descripcion = descripcion;
        this.fechaHora = fechaHora;
    }

    public String getTipo() {
        return tipo;
    }

    public int getMinuto() {
        return minuto;
    }

    public String getDescripcion() {
        return descripcion;
    }

    public LocalDateTime getFechaHora() {
        return fechaHora;
    }

    @Override
    public String toString() {
        return minuto + "'  " + tipo + " — " + descripcion + "  ("
                + fechaHora.format(DateTimeFormatter.ofPattern("HH:mm")) + ")";
    }
}
