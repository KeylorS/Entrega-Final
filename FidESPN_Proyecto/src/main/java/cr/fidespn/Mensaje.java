package cr.fidespn;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public class Mensaje {
    private final String autor;
    private final String contenido;
    private final LocalDateTime fechaHora;

    public Mensaje(String autor, String contenido) {
        this(autor, contenido, LocalDateTime.now());
    }

    public Mensaje(String autor, String contenido, LocalDateTime fechaHora) {
        this.autor = autor;
        this.contenido = contenido;
        this.fechaHora = fechaHora;
    }

    @Override
    public String toString() {
        return fechaHora.format(DateTimeFormatter.ofPattern("HH:mm"))
                + "  " + autor + ": " + contenido;
    }
}
