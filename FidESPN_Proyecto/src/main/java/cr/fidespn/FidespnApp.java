package cr.fidespn;

import java.io.IOException;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.Timer;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;

public class FidespnApp extends JFrame {
    private static final Color AZUL = new Color(18, 60, 105);
    private static final Color CELESTE = new Color(38, 115, 168);
    private static final Color FONDO = new Color(244, 247, 250);

    private final CardLayout cardLayout;
    private final JPanel cards;
    private final FidespnClient client;
    private Usuario usuarioActual;
    private JPanel panelSesion;
    private JTextField usuarioField;
    private JPasswordField contrasenaField;
    private DefaultTableModel adminModel;
    private JComboBox<Partido> partidosCorresponsal;
    private JComboBox<String> tipoAcontecimiento;
    private JTextField minutoField;
    private JTextField descripcionField;
    private JTextArea listaAcontecimientos;
    private Map<String, JCheckBox> favoritosChecks;
    private DefaultListModel<Partido> partidosFanModel;
    private JList<Partido> partidosFanList;
    private JLabel marcadorFan;
    private JTextArea acontecimientosFan;
    private JTextArea chatFan;
    private JTextField mensajeField;
    private Timer fanRefreshTimer;

    public FidespnApp(FidespnClient client) {
        super("FidESPN | Seguimiento de partidos");
        this.client = client;
        this.cardLayout = new CardLayout();
        this.cards = new JPanel(cardLayout);
        prepararVentana();
        cards.add(crearPantallaInicio(), "inicio");
        setContentPane(cards);
        cardLayout.show(cards, "inicio");
    }

    private void prepararVentana() {
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(950, 650));
        setSize(1100, 760);
        setLocationRelativeTo(null);
    }

    private JPanel crearPantallaInicio() {
        JPanel panel = new JPanel(new BorderLayout(20, 20));
        panel.setBackground(FONDO);
        panel.setBorder(BorderFactory.createEmptyBorder(35, 45, 35, 45));

        JLabel titulo = new JLabel("FidESPN", SwingConstants.CENTER);
        titulo.setFont(new Font("SansSerif", Font.BOLD, 34));
        titulo.setForeground(AZUL);
        JLabel subtitulo = new JLabel("Seguimiento de partidos de fútbol", SwingConstants.CENTER);
        subtitulo.setFont(new Font("SansSerif", Font.PLAIN, 17));

        JPanel encabezado = new JPanel(new BorderLayout(5, 5));
        encabezado.setOpaque(false);
        encabezado.add(titulo, BorderLayout.CENTER);
        encabezado.add(subtitulo, BorderLayout.SOUTH);
        panel.add(encabezado, BorderLayout.NORTH);

        JPanel formulario = new JPanel(new GridBagLayout());
        formulario.setBackground(Color.WHITE);
        formulario.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(210, 220, 230)),
                BorderFactory.createEmptyBorder(24, 28, 24, 28)));
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(7, 7, 7, 7);
        c.fill = GridBagConstraints.HORIZONTAL;
        c.gridx = 0;
        c.gridy = 0;
        formulario.add(new JLabel("Usuario"), c);
        c.gridx = 1;
        usuarioField = new JTextField(22);
        formulario.add(usuarioField, c);
        c.gridx = 0;
        c.gridy++;
        formulario.add(new JLabel("Contraseña"), c);
        c.gridx = 1;
        contrasenaField = new JPasswordField(22);
        formulario.add(contrasenaField, c);
        c.gridx = 0;
        c.gridy++;
        c.gridwidth = 2;
        JButton ingresar = boton("Ingresar");
        ingresar.addActionListener(event -> iniciarSesion());
        formulario.add(ingresar, c);
        c.gridy++;
        JButton crearPerfil = botonClaro("Crear perfil de fanático");
        crearPerfil.addActionListener(event -> crearPerfilFanatico());
        formulario.add(crearPerfil, c);
        c.gridy++;
        JLabel cuentas = new JLabel("<html><center>Cuentas de prueba:<br>"
                + "admin / admin123 &nbsp; | &nbsp; corresponsal / rep123"
                + " &nbsp; | &nbsp; corresponsal2 / rep234"
                + " &nbsp; | &nbsp; fan / fan123</center></html>", SwingConstants.CENTER);
        cuentas.setForeground(new Color(80, 95, 110));
        formulario.add(cuentas, c);
        panel.add(formulario, BorderLayout.CENTER);

        JLabel pie = new JLabel("Proyecto académico · datos temporales mientras el servidor está activo",
                SwingConstants.CENTER);
        pie.setForeground(new Color(90, 105, 120));
        panel.add(pie, BorderLayout.SOUTH);
        return panel;
    }

    private void iniciarSesion() {
        String nombre = usuarioField.getText().trim();
        String contrasena = new String(contrasenaField.getPassword());
        try {
            usuarioActual = client.iniciarSesion(nombre, contrasena);
            mostrarPanelSegunRol();
        } catch (IOException | IllegalArgumentException ex) {
            mostrarError("No se pudo ingresar", ex);
        }
    }

    private void crearPerfilFanatico() {
        JTextField nombre = new JTextField(18);
        JTextField usuario = new JTextField(18);
        JPasswordField contrasena = new JPasswordField(18);
        JPanel formulario = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(5, 5, 5, 5);
        c.anchor = GridBagConstraints.WEST;
        c.gridx = 0;
        c.gridy = 0;
        formulario.add(new JLabel("Nombre completo:"), c);
        c.gridx = 1;
        formulario.add(nombre, c);
        c.gridx = 0;
        c.gridy++;
        formulario.add(new JLabel("Usuario:"), c);
        c.gridx = 1;
        formulario.add(usuario, c);
        c.gridx = 0;
        c.gridy++;
        formulario.add(new JLabel("Contraseña:"), c);
        c.gridx = 1;
        formulario.add(contrasena, c);

        int resultado = JOptionPane.showConfirmDialog(this, formulario,
                "Crear perfil de fanático", JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE);
        if (resultado != JOptionPane.OK_OPTION) {
            return;
        }

        String nombreCompleto = nombre.getText().trim();
        String nombreUsuario = usuario.getText().trim();
        String clave = new String(contrasena.getPassword());
        if (nombreCompleto.isEmpty() || nombreUsuario.isEmpty() || clave.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Complete todos los campos.");
            return;
        }
        try {
            client.crearPerfil(nombreCompleto, nombreUsuario, clave);
            JOptionPane.showMessageDialog(this, "Perfil creado. Ya puede iniciar sesión.");
        } catch (IOException | IllegalArgumentException ex) {
            mostrarError("No se pudo crear el perfil", ex);
        }
    }

    private void mostrarPanelSegunRol() {
        if (panelSesion != null) {
            cards.remove(panelSesion);
        }
        if (usuarioActual instanceof Administrador) {
            panelSesion = crearPanelAdministrador();
        } else if (usuarioActual instanceof Corresponsal) {
            panelSesion = crearPanelCorresponsal();
        } else {
            panelSesion = crearPanelFanatico((Fanatico) usuarioActual);
        }
        cards.add(panelSesion, "sesion");
        cardLayout.show(cards, "sesion");
    }

    private JPanel crearPanelAdministrador() {
        JPanel panel = panelConEncabezado("Administración de partidos");
        JPanel contenido = new JPanel(new BorderLayout(12, 12));
        contenido.setBackground(FONDO);
        contenido.setBorder(BorderFactory.createEmptyBorder(18, 24, 24, 24));

        JPanel formulario = new JPanel(new GridBagLayout());
        formulario.setBackground(Color.WHITE);
        formulario.setBorder(BorderFactory.createTitledBorder("Registrar partido"));
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(5, 7, 5, 7);
        c.fill = GridBagConstraints.HORIZONTAL;
        c.gridx = 0;
        c.gridy = 0;
        formulario.add(new JLabel("Jornada:"), c);
        c.gridx = 1;
        JTextField jornada = new JTextField("Jornada 1", 16);
        formulario.add(jornada, c);
        c.gridx = 2;
        formulario.add(new JLabel("Fecha y hora (AAAA-MM-DD HH:MM):"), c);
        c.gridx = 3;
        JTextField fecha = new JTextField(LocalDate.now().plusDays(8)
                .format(DateTimeFormatter.ofPattern("yyyy-MM-dd")) + " 18:00", 18);
        formulario.add(fecha, c);

        c.gridx = 0;
        c.gridy++;
        formulario.add(new JLabel("Equipo local:"), c);
        c.gridx = 1;
        List<Equipo> equiposDisponibles = obtenerEquipos();
        JComboBox<Equipo> local = new JComboBox<>(equiposDisponibles.toArray(Equipo[]::new));
        formulario.add(local, c);
        c.gridx = 2;
        formulario.add(new JLabel("Equipo visitante:"), c);
        c.gridx = 3;
        JComboBox<Equipo> visitante = new JComboBox<>(equiposDisponibles.toArray(Equipo[]::new));
        if (visitante.getItemCount() > 1) {
            visitante.setSelectedIndex(1);
        }
        formulario.add(visitante, c);

        c.gridx = 0;
        c.gridy++;
        formulario.add(new JLabel("Alineación local:"), c);
        c.gridx = 1;
        JTextField alineacionLocal = new JTextField(16);
        formulario.add(alineacionLocal, c);
        c.gridx = 2;
        formulario.add(new JLabel("Alineación visitante:"), c);
        c.gridx = 3;
        JTextField alineacionVisitante = new JTextField(16);
        formulario.add(alineacionVisitante, c);

        c.gridx = 0;
        c.gridy++;
        formulario.add(new JLabel("Corresponsal:"), c);
        c.gridx = 1;
        JComboBox<String> corresponsal = new JComboBox<>(obtenerCorresponsales().toArray(String[]::new));
        formulario.add(corresponsal, c);
        c.gridx = 3;
        JButton guardar = boton("Guardar partido");
        guardar.addActionListener(event -> {
            String valorJornada = jornada.getText().trim();
            String valorFecha = fecha.getText().trim();
            Equipo equipoLocal = (Equipo) local.getSelectedItem();
            Equipo equipoVisitante = (Equipo) visitante.getSelectedItem();
            try {
                if (equipoLocal == null || equipoVisitante == null
                        || corresponsal.getSelectedItem() == null) {
                    throw new IllegalArgumentException("No hay equipos o corresponsales disponibles.");
                }
                client.programarPartido(usuarioActual.getNombreUsuario(), valorJornada, valorFecha,
                        equipoLocal.getNombre(), equipoVisitante.getNombre(),
                        (String) corresponsal.getSelectedItem(),
                        alineacionLocal.getText().trim(), alineacionVisitante.getText().trim());
                actualizarTablaAdministrador();
                JOptionPane.showMessageDialog(this, "Partido agregado.");
            } catch (IOException | IllegalArgumentException ex) {
                mostrarError("No se pudo programar el partido", ex);
            }
        });
        formulario.add(guardar, c);
        contenido.add(formulario, BorderLayout.NORTH);

        adminModel = new DefaultTableModel(
                new Object[]{"Jornada", "Fecha y hora", "Partido", "Corresponsal"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        JTable tabla = new JTable(adminModel);
        tabla.setRowHeight(25);
        contenido.add(new JScrollPane(tabla), BorderLayout.CENTER);
        actualizarTablaAdministrador();
        panel.add(contenido, BorderLayout.CENTER);
        return panel;
    }

    private void actualizarTablaAdministrador() {
        if (adminModel == null) {
            return;
        }
        try {
            adminModel.setRowCount(0);
            for (Partido partido : client.consultarPartidos(usuarioActual.getNombreUsuario())) {
                adminModel.addRow(new Object[]{partido.getJornada(), partido.getFechaHora(),
                    partido.getEquipoLocal() + " vs. " + partido.getEquipoVisitante(),
                    partido.getCorresponsal()});
            }
        } catch (IOException | IllegalArgumentException ex) {
            mostrarError("No se pudo actualizar la lista de partidos", ex);
        }
    }

    private List<Equipo> obtenerEquipos() {
        try {
            return client.consultarEquipos().stream().map(Equipo::new).toList();
        } catch (IOException | IllegalArgumentException ex) {
            mostrarError("No se pudieron consultar los equipos", ex);
            return List.of();
        }
    }

    private List<String> obtenerCorresponsales() {
        try {
            return client.consultarCorresponsales();
        } catch (IOException | IllegalArgumentException ex) {
            mostrarError("No se pudieron consultar los corresponsales", ex);
            return List.of();
        }
    }

    private JPanel crearPanelCorresponsal() {
        JPanel panel = panelConEncabezado("Partidos asignados y reportes");
        JPanel contenido = new JPanel(new BorderLayout(12, 12));
        contenido.setBackground(FONDO);
        contenido.setBorder(BorderFactory.createEmptyBorder(18, 24, 24, 24));

        JPanel acciones = new JPanel(new GridBagLayout());
        acciones.setBackground(Color.WHITE);
        acciones.setBorder(BorderFactory.createTitledBorder("Publicar acontecimiento"));
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(6, 7, 6, 7);
        c.fill = GridBagConstraints.HORIZONTAL;
        c.gridx = 0;
        c.gridy = 0;
        acciones.add(new JLabel("Partido:"), c);
        c.gridx = 1;
        partidosCorresponsal = new JComboBox<>();
        partidosCorresponsal.addActionListener(event -> actualizarAcontecimientosCorresponsal());
        acciones.add(partidosCorresponsal, c);
        c.gridx = 0;
        c.gridy++;
        acciones.add(new JLabel("Tipo:"), c);
        c.gridx = 1;
        tipoAcontecimiento = new JComboBox<>(new String[]{
            "Gol equipo local", "Gol equipo visitante", "Tarjeta amarilla",
            "Tarjeta roja", "Situación relevante"});
        acciones.add(tipoAcontecimiento, c);
        c.gridx = 0;
        c.gridy++;
        acciones.add(new JLabel("Minuto:"), c);
        c.gridx = 1;
        minutoField = new JTextField("1", 8);
        acciones.add(minutoField, c);
        c.gridx = 0;
        c.gridy++;
        acciones.add(new JLabel("Descripción:"), c);
        c.gridx = 1;
        descripcionField = new JTextField(24);
        acciones.add(descripcionField, c);
        c.gridx = 1;
        c.gridy++;
        JButton publicar = boton("Publicar actualización");
        publicar.addActionListener(event -> publicarAcontecimiento());
        acciones.add(publicar, c);
        contenido.add(acciones, BorderLayout.NORTH);

        listaAcontecimientos = new JTextArea();
        listaAcontecimientos.setEditable(false);
        listaAcontecimientos.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        listaAcontecimientos.setBorder(BorderFactory.createTitledBorder("Acontecimientos del partido"));
        contenido.add(new JScrollPane(listaAcontecimientos), BorderLayout.CENTER);
        cargarPartidosCorresponsal();
        panel.add(contenido, BorderLayout.CENTER);
        return panel;
    }

    private void cargarPartidosCorresponsal() {
        partidosCorresponsal.removeAllItems();
        try {
            for (Partido partido : client.consultarPartidos(usuarioActual.getNombreUsuario())) {
                partidosCorresponsal.addItem(partido);
            }
        } catch (IOException | IllegalArgumentException ex) {
            mostrarError("No se pudieron consultar los partidos asignados", ex);
        }
        if (partidosCorresponsal.getItemCount() == 0) {
            listaAcontecimientos.setText("No hay partidos asignados a este usuario.");
        }
        actualizarAcontecimientosCorresponsal();
    }

    private void actualizarAcontecimientosCorresponsal() {
        if (listaAcontecimientos == null || partidosCorresponsal == null) {
            return;
        }
        Partido partido = (Partido) partidosCorresponsal.getSelectedItem();
        if (partido == null) {
            listaAcontecimientos.setText("No hay partidos asignados a este usuario.");
            return;
        }
        try {
            listaAcontecimientos.setText(unirLineas(client.consultarAcontecimientos(
                    usuarioActual.getNombreUsuario(), partido.getId()),
                    "Todavía no hay acontecimientos reportados."));
        } catch (IOException | IllegalArgumentException ex) {
            mostrarError("No se pudieron consultar los acontecimientos", ex);
        }
    }

    private void publicarAcontecimiento() {
        Partido partido = (Partido) partidosCorresponsal.getSelectedItem();
        if (partido == null) {
            JOptionPane.showMessageDialog(this, "No hay un partido asignado para seleccionar.");
            return;
        }
        try {
            client.reportarAcontecimiento(usuarioActual.getNombreUsuario(), partido.getId(),
                    (String) tipoAcontecimiento.getSelectedItem(), minutoField.getText().trim(),
                    descripcionField.getText().trim());
            descripcionField.setText("");
            actualizarAcontecimientosCorresponsal();
            JOptionPane.showMessageDialog(this,
                    "Acontecimiento publicado en el partido seleccionado.");
        } catch (IOException | IllegalArgumentException ex) {
            mostrarError("No se pudo publicar el acontecimiento", ex);
        }
    }

    private JPanel crearPanelFanatico(Fanatico fanatico) {
        JPanel panel = panelConEncabezado("Partidos de interés");
        JPanel contenido = new JPanel(new BorderLayout(12, 12));
        contenido.setBackground(FONDO);
        contenido.setBorder(BorderFactory.createEmptyBorder(15, 20, 20, 20));

        JPanel selector = new JPanel(new BorderLayout(8, 8));
        selector.setBackground(Color.WHITE);
        selector.setBorder(BorderFactory.createTitledBorder("Mis equipos favoritos"));
        JPanel checksPanel = new JPanel();
        checksPanel.setOpaque(false);
        favoritosChecks = new java.util.LinkedHashMap<>();
        Set<String> favoritosGuardados = new LinkedHashSet<>();
        try {
            favoritosGuardados.addAll(client.consultarFavoritos(fanatico.getNombreUsuario()));
        } catch (IOException | IllegalArgumentException ex) {
            mostrarError("No se pudieron consultar los equipos favoritos", ex);
        }
        for (Equipo equipo : obtenerEquipos()) {
            JCheckBox check = new JCheckBox(equipo.getNombre());
            check.setOpaque(false);
            check.setSelected(favoritosGuardados.contains(equipo.getNombre()));
            favoritosChecks.put(equipo.getNombre(), check);
            checksPanel.add(check);
        }
        selector.add(checksPanel, BorderLayout.CENTER);
        JButton guardarFavoritos = botonClaro("Guardar favoritos y filtrar");
        guardarFavoritos.addActionListener(event -> guardarFavoritos(fanatico));
        selector.add(guardarFavoritos, BorderLayout.EAST);
        contenido.add(selector, BorderLayout.NORTH);

        partidosFanModel = new DefaultListModel<>();
        partidosFanList = new JList<>(partidosFanModel);
        partidosFanList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        partidosFanList.addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting()) {
                actualizarDetallePartidoFanatico();
            }
        });
        JPanel listaPanel = new JPanel(new BorderLayout());
        listaPanel.setBorder(BorderFactory.createTitledBorder("Partidos"));
        listaPanel.add(new JScrollPane(partidosFanList), BorderLayout.CENTER);

        JPanel detalle = new JPanel(new BorderLayout(8, 8));
        detalle.setBorder(BorderFactory.createTitledBorder("Minuto a minuto y chat"));
        marcadorFan = new JLabel("Seleccione un partido", SwingConstants.CENTER);
        marcadorFan.setFont(new Font("SansSerif", Font.BOLD, 18));
        detalle.add(marcadorFan, BorderLayout.NORTH);

        acontecimientosFan = new JTextArea();
        acontecimientosFan.setEditable(false);
        acontecimientosFan.setRows(8);
        acontecimientosFan.setBorder(BorderFactory.createTitledBorder("Acontecimientos"));
        detalle.add(new JScrollPane(acontecimientosFan), BorderLayout.CENTER);

        JPanel chatPanel = new JPanel(new BorderLayout(4, 4));
        chatFan = new JTextArea();
        chatFan.setEditable(false);
        chatFan.setRows(5);
        chatFan.setBorder(BorderFactory.createTitledBorder("Chat de este partido"));
        chatPanel.add(new JScrollPane(chatFan), BorderLayout.CENTER);
        JPanel enviarPanel = new JPanel(new BorderLayout(5, 5));
        mensajeField = new JTextField();
        enviarPanel.add(mensajeField, BorderLayout.CENTER);
        JButton enviar = boton("Enviar");
        enviar.addActionListener(event -> enviarMensaje(fanatico));
        enviarPanel.add(enviar, BorderLayout.EAST);
        chatPanel.add(enviarPanel, BorderLayout.SOUTH);
        detalle.add(chatPanel, BorderLayout.SOUTH);

        JPanel centro = new JPanel(new BorderLayout(10, 10));
        centro.setOpaque(false);
        listaPanel.setPreferredSize(new Dimension(320, 400));
        centro.add(listaPanel, BorderLayout.WEST);
        centro.add(detalle, BorderLayout.CENTER);
        contenido.add(centro, BorderLayout.CENTER);
        panel.add(contenido, BorderLayout.CENTER);
        actualizarPartidosFanatico(fanatico);
        fanRefreshTimer = new Timer(2500, event -> actualizarPartidosFanatico(fanatico));
        fanRefreshTimer.start();
        return panel;
    }

    private void guardarFavoritos(Fanatico fanatico) {
        List<String> favoritos = new ArrayList<>();
        for (Map.Entry<String, JCheckBox> entrada : favoritosChecks.entrySet()) {
            if (entrada.getValue().isSelected()) {
                favoritos.add(entrada.getKey());
            }
        }
        try {
            client.guardarFavoritos(fanatico.getNombreUsuario(), favoritos);
            actualizarPartidosFanatico(fanatico);
        } catch (IOException | IllegalArgumentException ex) {
            mostrarError("No se pudieron guardar los favoritos", ex);
        }
    }

    private void actualizarPartidosFanatico(Fanatico fanatico) {
        Partido seleccionado = partidosFanList.getSelectedValue();
        long idSeleccionado = seleccionado == null ? -1 : seleccionado.getId();
        try {
            List<Partido> partidos = client.consultarPartidos(fanatico.getNombreUsuario());
            partidosFanModel.clear();
            int indiceSeleccionado = -1;
            for (Partido partido : partidos) {
                partidosFanModel.addElement(partido);
                if (partido.getId() == idSeleccionado) {
                    indiceSeleccionado = partidosFanModel.size() - 1;
                }
            }
            if (partidosFanModel.isEmpty()) {
                marcadorFan.setText("Elija y guarde al menos un equipo favorito.");
                acontecimientosFan.setText("");
                chatFan.setText("");
            } else {
                partidosFanList.setSelectedIndex(
                        indiceSeleccionado >= 0 ? indiceSeleccionado : 0);
            }
        } catch (IOException | IllegalArgumentException ex) {
            if (fanRefreshTimer != null) {
                fanRefreshTimer.stop();
            }
            mostrarError("No se pudieron actualizar los partidos de interés", ex);
        }
    }

    private void actualizarDetallePartidoFanatico() {
        if (partidosFanList == null) {
            return;
        }
        Partido partido = partidosFanList.getSelectedValue();
        if (partido == null) {
            return;
        }
        marcadorFan.setText(partido.getEquipoLocal() + "  " + partido.getMarcador()
                + "  " + partido.getEquipoVisitante());
        try {
            acontecimientosFan.setText(unirLineas(client.consultarAcontecimientos(
                    usuarioActual.getNombreUsuario(), partido.getId()),
                    "Todavía no hay acontecimientos reportados."));
            actualizarChat(partido);
        } catch (IOException | IllegalArgumentException ex) {
            if (fanRefreshTimer != null) {
                fanRefreshTimer.stop();
            }
            mostrarError("No se pudieron actualizar los detalles del partido", ex);
        }
    }

    private void actualizarChat(Partido partido) {
        if (chatFan == null) {
            return;
        }
        try {
            chatFan.setText(unirLineas(client.consultarMensajes(
                    usuarioActual.getNombreUsuario(), partido.getId()),
                    "Todavía no hay mensajes."));
        } catch (IOException | IllegalArgumentException ex) {
            if (fanRefreshTimer != null) {
                fanRefreshTimer.stop();
            }
            mostrarError("No se pudo actualizar el chat", ex);
        }
    }

    private void enviarMensaje(Fanatico fanatico) {
        Partido partido = partidosFanList.getSelectedValue();
        String contenido = mensajeField.getText().trim();
        if (partido == null) {
            JOptionPane.showMessageDialog(this, "Seleccione un partido para abrir su chat.");
            return;
        }
        if (contenido.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Escriba un mensaje antes de enviarlo.");
            return;
        }
        try {
            client.enviarMensaje(fanatico.getNombreUsuario(), partido.getId(), contenido);
            mensajeField.setText("");
            actualizarChat(partido);
        } catch (IOException | IllegalArgumentException ex) {
            mostrarError("No se pudo enviar el mensaje", ex);
        }
    }

    private JPanel panelConEncabezado(String titulo) {
        JPanel panel = new JPanel(new BorderLayout());
        JLabel nombre = new JLabel("  " + titulo + "  ·  " + usuarioActual.getNombreCompleto());
        nombre.setOpaque(true);
        nombre.setBackground(AZUL);
        nombre.setForeground(Color.WHITE);
        nombre.setFont(new Font("SansSerif", Font.BOLD, 17));
        nombre.setBorder(BorderFactory.createEmptyBorder(15, 12, 15, 12));
        JButton salir = botonClaro("Cerrar sesión");
        salir.addActionListener(event -> cerrarSesion());
        JPanel barra = new JPanel(new BorderLayout());
        barra.add(nombre, BorderLayout.CENTER);
        barra.add(salir, BorderLayout.EAST);
        panel.add(barra, BorderLayout.NORTH);
        return panel;
    }

    private void cerrarSesion() {
        if (fanRefreshTimer != null) {
            fanRefreshTimer.stop();
            fanRefreshTimer = null;
        }
        usuarioActual = null;
        if (panelSesion != null) {
            cards.remove(panelSesion);
            panelSesion = null;
        }
        cardLayout.show(cards, "inicio");
    }

    private JButton boton(String texto) {
        JButton boton = new JButton(texto);
        boton.setBackground(AZUL);
        boton.setForeground(Color.WHITE);
        boton.setFocusPainted(false);
        return boton;
    }

    private JButton botonClaro(String texto) {
        JButton boton = new JButton(texto);
        boton.setBackground(CELESTE);
        boton.setForeground(Color.WHITE);
        boton.setFocusPainted(false);
        return boton;
    }

    private String unirLineas(List<String> lineas, String vacio) {
        return lineas.isEmpty() ? vacio : String.join("\n", lineas) + "\n";
    }

    private void mostrarError(String titulo, Exception error) {
        String detalle = error.getMessage() == null
                ? "Ocurrió un error inesperado." : error.getMessage();
        JOptionPane.showMessageDialog(this, detalle, titulo, JOptionPane.ERROR_MESSAGE);
    }

    public static void main(String[] args) {
        int puerto = Integer.getInteger("fidespn.port", FidespnClient.PUERTO_PREDETERMINADO);
        try {
            FidespnServer.iniciarLocalSiHaceFalta(puerto);
            FidespnClient client = new FidespnClient(puerto);
            client.comprobarServidor();
            SwingUtilities.invokeLater(() -> new FidespnApp(client).setVisible(true));
        } catch (IOException ex) {
            SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(null,
                    ex.getMessage(), "No se pudo iniciar FidESPN", JOptionPane.ERROR_MESSAGE));
        }
    }
}
