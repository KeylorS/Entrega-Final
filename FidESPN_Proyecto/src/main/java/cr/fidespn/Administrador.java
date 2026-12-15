package cr.fidespn;

public class Administrador extends Usuario {
    public Administrador(String nombreCompleto, String nombreUsuario, String contrasena) {
        super(nombreCompleto, nombreUsuario, contrasena);
    }

    Administrador(String nombreCompleto, String nombreUsuario,
            String hashContrasena, boolean hashAlmacenado) {
        super(nombreCompleto, nombreUsuario, hashContrasena, hashAlmacenado);
    }

    @Override
    public String getRol() {
        return "Administrador";
    }
}
