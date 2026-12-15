package cr.fidespn;

public class Corresponsal extends Usuario {
    public Corresponsal(String nombreCompleto, String nombreUsuario, String contrasena) {
        super(nombreCompleto, nombreUsuario, contrasena);
    }

    Corresponsal(String nombreCompleto, String nombreUsuario,
            String hashContrasena, boolean hashAlmacenado) {
        super(nombreCompleto, nombreUsuario, hashContrasena, hashAlmacenado);
    }

    @Override
    public String getRol() {
        return "Corresponsal";
    }
}
