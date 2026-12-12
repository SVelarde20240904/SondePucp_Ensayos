package pe.sdp.daos;

import pe.sdp.util.Formato;

import java.sql.*;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;

/**
 * Convocatorias de grabación de Comunica: publican el TikTok a grabar (referencia, indicaciones, cuándo y dónde)
 * y cualquier miembro se apunta desde Inicio. Se cierra sola al pasar la fecha de cierre o al llenarse los cupos.
 */
public class GrabacionDao extends BaseDao {

    public static final List<String> ESTADOS = List.of("ABIERTA", "CERRADA", "GRABADA", "CANCELADA");

    private static LocalDate hoy() { return LocalDate.now(Formato.ZONA); }

    public static String estadoTexto(String e) {
        return switch (e == null ? "" : e) {
            case "ABIERTA" -> "Abierta"; case "CERRADA" -> "Inscripciones cerradas"; case "GRABADA" -> "Ya se grabó"; case "CANCELADA" -> "Cancelada"; default -> e;
        };
    }

    private static final String SELECT = "SELECT g.*, p.titulo AS proyecto, c.nombre AS creador, " +
            "(SELECT COUNT(*) FROM com_grabacion_inscrito i WHERE i.id_grabacion=g.id) AS inscritos, " +
            "(SELECT nota FROM com_grabacion_inscrito i WHERE i.id_grabacion=g.id AND i.id_miembro=?) AS mi_nota, " +
            "EXISTS (SELECT 1 FROM com_grabacion_inscrito i WHERE i.id_grabacion=g.id AND i.id_miembro=?) AS apuntado " +
            "FROM com_grabacion g LEFT JOIN com_proyecto p ON p.id=g.id_proyecto LEFT JOIN miembro c ON c.id_miembro=g.creado_por ";

    private static Map<String, Object> fila(ResultSet rs) throws SQLException {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", rs.getInt("id"));
        m.put("titulo", rs.getString("titulo"));
        m.put("linkReferencia", rs.getString("link_referencia"));
        m.put("indicaciones", rs.getString("indicaciones"));
        LocalDate f = fecha(rs, "fecha");
        LocalTime h = hora(rs, "hora");
        m.put("fecha", f);
        m.put("fechaIso", f == null ? "" : f.toString());
        m.put("horaIso", h == null ? "" : h.toString());
        m.put("cuando", f == null ? "Fecha por definir" : Formato.capital(Formato.fechaLarga(f)) + (h == null ? "" : " · " + Formato.hora(h)));
        m.put("lugar", rs.getString("lugar"));
        Integer cupos = entero(rs, "cupos");
        m.put("cupos", cupos);
        LocalDate cierre = fecha(rs, "cierre");
        m.put("cierreIso", cierre == null ? "" : cierre.toString());
        m.put("cierreTexto", cierre == null ? "" : Formato.diaMes(cierre));
        String estado = rs.getString("estado");
        int inscritos = rs.getInt("inscritos");
        m.put("inscritos", inscritos);
        boolean lleno = cupos != null && inscritos >= cupos;
        boolean vencida = cierre != null && hoy().isAfter(cierre);
        // "abierta" de verdad: estado ABIERTA, sin pasar el cierre ni la fecha de grabación
        boolean abierta = "ABIERTA".equals(estado) && !vencida && (f == null || !hoy().isAfter(f));
        m.put("estado", estado);
        m.put("estadoTexto", "ABIERTA".equals(estado) && !abierta ? "Inscripciones cerradas" : estadoTexto(estado));
        m.put("abierta", abierta);
        m.put("lleno", lleno);
        m.put("idProyecto", entero(rs, "id_proyecto"));
        m.put("proyecto", rs.getString("proyecto"));
        m.put("creador", rs.getString("creador"));
        m.put("apuntado", rs.getBoolean("apuntado"));
        m.put("miNota", rs.getString("mi_nota"));
        return m;
    }

    /** Para Comunica: las vigentes (abiertas o cerradas sin grabar) y, si todas = true, también las pasadas. */
    public List<Map<String, Object>> lista(int yo, boolean todas) throws SQLException {
        List<Map<String, Object>> l = new ArrayList<>();
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(SELECT +
                (todas ? "" : "WHERE g.estado IN ('ABIERTA','CERRADA') ") +
                "ORDER BY FIELD(g.estado,'ABIERTA','CERRADA','GRABADA','CANCELADA'), g.fecha IS NULL, g.fecha DESC, g.id DESC")) {
            ps.setInt(1, yo); ps.setInt(2, yo);
            try (ResultSet rs = ps.executeQuery()) { while (rs.next()) l.add(fila(rs)); }
        }
        return l;
    }

    /** Para Inicio: las que siguen abiertas (o en las que ya estoy apuntado y aún no se graban). */
    public List<Map<String, Object>> paraInicio(int yo) throws SQLException {
        List<Map<String, Object>> l = new ArrayList<>();
        for (Map<String, Object> g : lista(yo, false)) {
            LocalDate f = (LocalDate) g.get("fecha");
            boolean pasada = f != null && hoy().isAfter(f);
            if (!pasada && (Boolean.TRUE.equals(g.get("abierta")) || Boolean.TRUE.equals(g.get("apuntado")))) l.add(g);
        }
        return l;
    }

    public Map<String, Object> una(int id, int yo) throws SQLException {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(SELECT + "WHERE g.id=?")) {
            ps.setInt(1, yo); ps.setInt(2, yo); ps.setInt(3, id);
            try (ResultSet rs = ps.executeQuery()) { return rs.next() ? fila(rs) : null; }
        }
    }

    /** Quiénes se apuntaron: {id, nombre, rol (L/F), nivel, nota, fechaTexto}. */
    public List<Map<String, Object>> inscritos(int id) throws SQLException {
        List<Map<String, Object>> l = new ArrayList<>();
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(
                "SELECT m.id_miembro, m.nombre, m.rol_baile, n.nivel, i.nota, i.fecha FROM com_grabacion_inscrito i " +
                "JOIN miembro m ON m.id_miembro=i.id_miembro LEFT JOIN v_nivel_miembro n ON n.id_miembro=m.id_miembro WHERE i.id_grabacion=? ORDER BY i.fecha")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", rs.getInt(1)); m.put("nombre", rs.getString(2));
                    String rol = rs.getString(3);
                    m.put("rol", rol == null ? "" : ("LEADER".equals(rol) ? "Leader" : "Follower"));
                    m.put("nivel", rs.getString(4)); m.put("nota", rs.getString(5));
                    m.put("fechaTexto", Formato.ddmmHora(rs.getTimestamp(6).toLocalDateTime()));
                    l.add(m);
                }
            }
        }
        return l;
    }

    public int crear(Map<String, Object> d, int yo) throws SQLException {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(
                "INSERT INTO com_grabacion (titulo, link_referencia, indicaciones, fecha, hora, lugar, cupos, cierre, id_proyecto, creado_por) VALUES (?,?,?,?,?,?,?,?,?,?)",
                Statement.RETURN_GENERATED_KEYS)) {
            llenar(ps, d);
            ps.setInt(10, yo);
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) { rs.next(); return rs.getInt(1); }
        }
    }

    public void actualizar(int id, Map<String, Object> d) throws SQLException {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(
                "UPDATE com_grabacion SET titulo=?, link_referencia=?, indicaciones=?, fecha=?, hora=?, lugar=?, cupos=?, cierre=?, id_proyecto=? WHERE id=?")) {
            llenar(ps, d);
            ps.setInt(10, id);
            ps.executeUpdate();
        }
    }

    private static void llenar(PreparedStatement ps, Map<String, Object> d) throws SQLException {
        ps.setString(1, (String) d.get("titulo"));
        setTexto(ps, 2, (String) d.get("linkReferencia"));
        setTexto(ps, 3, (String) d.get("indicaciones"));
        setFecha(ps, 4, (LocalDate) d.get("fecha"));
        LocalTime h = (LocalTime) d.get("hora");
        if (h == null) ps.setNull(5, Types.TIME); else ps.setTime(5, Time.valueOf(h));
        setTexto(ps, 6, (String) d.get("lugar"));
        setEntero(ps, 7, (Integer) d.get("cupos"));
        setFecha(ps, 8, (LocalDate) d.get("cierre"));
        setEntero(ps, 9, (Integer) d.get("idProyecto"));
    }

    public void cambiarEstado(int id, String estado) throws SQLException {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement("UPDATE com_grabacion SET estado=? WHERE id=?")) {
            ps.setString(1, estado); ps.setInt(2, id); ps.executeUpdate();
        }
    }

    public void eliminar(int id) throws SQLException {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement("DELETE FROM com_grabacion WHERE id=?")) {
            ps.setInt(1, id); ps.executeUpdate();
        }
    }

    /**
     * Apuntarse (con una nota corta, ej. "puedo de follower"). Revisa los cupos dentro de la misma transacción.
     * Devuelve null si se pudo, o el motivo si no.
     */
    public String apuntar(int id, int yo, String nota) throws SQLException {
        try (Connection c = getConnection()) {
            c.setAutoCommit(false);
            try {
                Integer cupos; String estado; LocalDate cierre, fecha;
                try (PreparedStatement ps = c.prepareStatement("SELECT cupos, estado, cierre, fecha FROM com_grabacion WHERE id=? FOR UPDATE")) {
                    ps.setInt(1, id);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) { c.rollback(); return "Esa convocatoria ya no existe."; }
                        cupos = entero(rs, "cupos"); estado = rs.getString("estado"); cierre = fecha(rs, "cierre"); fecha = fecha(rs, "fecha");
                    }
                }
                if (!"ABIERTA".equals(estado) || (cierre != null && hoy().isAfter(cierre)) || (fecha != null && hoy().isAfter(fecha))) {
                    c.rollback(); return "Las inscripciones de esa grabación ya cerraron.";
                }
                boolean ya;
                try (PreparedStatement ps = c.prepareStatement("SELECT 1 FROM com_grabacion_inscrito WHERE id_grabacion=? AND id_miembro=?")) {
                    ps.setInt(1, id); ps.setInt(2, yo);
                    try (ResultSet rs = ps.executeQuery()) { ya = rs.next(); }
                }
                if (!ya && cupos != null) {
                    try (PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM com_grabacion_inscrito WHERE id_grabacion=?")) {
                        ps.setInt(1, id);
                        try (ResultSet rs = ps.executeQuery()) { rs.next(); if (rs.getInt(1) >= cupos) { c.rollback(); return "Ya se llenaron los cupos 😅"; } }
                    }
                }
                try (PreparedStatement ps = c.prepareStatement("INSERT INTO com_grabacion_inscrito (id_grabacion, id_miembro, nota) VALUES (?,?,?) " +
                        "ON DUPLICATE KEY UPDATE nota=VALUES(nota)")) {
                    ps.setInt(1, id); ps.setInt(2, yo); setTexto(ps, 3, nota); ps.executeUpdate();
                }
                c.commit();
                return null;
            } catch (SQLException e) { c.rollback(); throw e; }
        }
    }

    public void desapuntar(int id, int idMiembro) throws SQLException {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement("DELETE FROM com_grabacion_inscrito WHERE id_grabacion=? AND id_miembro=?")) {
            ps.setInt(1, id); ps.setInt(2, idMiembro); ps.executeUpdate();
        }
    }

    /** Abiertas en las que todavía no estoy (para Pendientes). */
    public List<Map<String, Object>> abiertasSinMi(int yo) throws SQLException {
        List<Map<String, Object>> l = new ArrayList<>();
        for (Map<String, Object> g : lista(yo, false))
            if (Boolean.TRUE.equals(g.get("abierta")) && !Boolean.TRUE.equals(g.get("apuntado")) && !Boolean.TRUE.equals(g.get("lleno"))) l.add(g);
        return l;
    }
}
