package cr.fidespn;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

public class Fanatico extends Usuario {
    private final Set<String> equiposFavoritos;

    public Fanatico(String nombreCompleto, String nombreUsuario, String contrasena) {
        super(nombreCompleto, nombreUsuario, contrasena);
        this.equiposFavoritos = new LinkedHashSet<>();
    }

    Fanatico(String nombreCompleto, String nombreUsuario,
            String hashContrasena, boolean hashAlmacenado) {
        super(nombreCompleto, nombreUsuario, hashContrasena, hashAlmacenado);
        this.equiposFavoritos = new LinkedHashSet<>();
    }

    @Override
    public String getRol() {
        return "Fanatico";
    }

    public synchronized Set<String> getEquiposFavoritos() {
        return Collections.unmodifiableSet(new LinkedHashSet<>(equiposFavoritos));
    }

    public synchronized void guardarEquiposFavoritos(Set<String> equipos) {
        equiposFavoritos.clear();
        equiposFavoritos.addAll(equipos);
    }
}
