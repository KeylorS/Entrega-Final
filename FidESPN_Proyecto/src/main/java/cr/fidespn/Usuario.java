package cr.fidespn;

public abstract class Usuario {
    private final String nombreCompleto;
    private final String nombreUsuario;
    private final String hashContrasena;

    protected Usuario(String nombreCompleto, String nombreUsuario, String contrasena) {
        this(nombreCompleto, nombreUsuario, PasswordHasher.hash(contrasena), true);
    }

    protected Usuario(String nombreCompleto, String nombreUsuario,
            String hashContrasena, boolean hashAlmacenado) {
        this.nombreCompleto = nombreCompleto;
        this.nombreUsuario = nombreUsuario;
        this.hashContrasena = hashAlmacenado
                ? hashContrasena : PasswordHasher.hash(hashContrasena);
    }

    public String getNombreCompleto() {
        return nombreCompleto;
    }

    public String getNombreUsuario() {
        return nombreUsuario;
    }

    public boolean validarContrasena(String contrasenaIngresada) {
        return PasswordHasher.verify(contrasenaIngresada, hashContrasena);
    }

    String getHashContrasena() {
        return hashContrasena;
    }

    public abstract String getRol();
}
