package pe.sdp.daos;

import pe.sdp.util.Formato;

import java.sql.*;
import java.time.LocalDate;
import java.util.*;

/**
 * Banco de fotos de Comunica: cada miembro sube (si quiere) una foto seria y una divertida y una descripción desde Mi perfil;
 * Comunica las aprueba. Talleristas: quiénes han dictado talleres y si ya salieron en la historia destacada.
 */
public class FotoDao extends BaseDao {

    public static final List<String> ESTADOS = List.of("PENDIENTE", "APROBADA", "RECHAZADA");

    private static Map<String, Object> fila(ResultSet rs) throws SQLException {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", rs.getInt("id_miembro"));
        m.put("nombre", rs.getString("nombre"));
        m.put("nombreCompleto", rs.getString("nombre_completo"));
        String apodo = rs.getString("apodo");
        m.put("apodo", apodo == null || apodo.isBlank() ? null : apodo);
        m.put("iniciales", Formato.iniciales(rs.getString("nombre")));
        m.put("descripcion", rs.getString("descripcion"));
        m.put("estado", rs.getString("estado"));
        m.put("estadoTexto", estadoTexto(rs.getString("estado")));
        m.put("nota", rs.getString("nota"));
        m.put("seria", rs.getBoolean("tiene_seria"));
        m.put("divertida", rs.getBoolean("tiene_divertida"));
        Timestamp f = rs.getTimestamp("fecha_envio");
        m.put("fechaTexto", f == null ? "" : Formato.ddmmyyyy(f.toLocalDateTime().toLocalDate()));
        m.put("revisadoPor", rs.getString("revisor"));
        return m;
    }

    public static String estadoTexto(String e) {
        return e == null ? "Sin enviar" : switch (e) { case "APROBADA" -> "Aprobada"; case "RECHAZADA" -> "Hay que cambiarla"; default -> "Por revisar"; };
    }

    private static final String SELECT = "SELECT f.id_miembro, m.nombre, m.nombre_completo, m.apodo, f.descripcion, f.estado, f.nota, f.fecha_envio, " +
            "f.foto_seria IS NOT NULL AS tiene_seria, f.foto_divertida IS NOT NULL AS tiene_divertida, r.nombre AS revisor " +
            "FROM com_foto f JOIN miembro m ON m.id_miembro=f.id_miembro LEFT JOIN miembro r ON r.id_miembro=f.revisado_por ";

    /** Lo que mandé (o null si nunca mandé nada). */
    public Map<String, Object> mia(int id) throws SQLException {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(SELECT + "WHERE f.id_miembro=?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) { return rs.next() ? fila(rs) : null; }
        }
    }

    /** Todas las fotos (de los activos), las por revisar primero. estado null = todas. */
    public List<Map<String, Object>> todas(String estado) throws SQLException {
        List<Map<String, Object>> l = new ArrayList<>();
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(SELECT + "WHERE m.estado='ACTIVO'" +
                (estado == null ? "" : " AND f.estado=?") + " ORDER BY FIELD(f.estado,'PENDIENTE','RECHAZADA','APROBADA'), f.fecha_envio DESC")) {
            if (estado != null) ps.setString(1, estado);
            try (ResultSet rs = ps.executeQuery()) { while (rs.next()) l.add(fila(rs)); }
        }
        return l;
    }

    public int porRevisar() throws SQLException {
        try (Connection c = getConnection(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM com_foto f JOIN miembro m ON m.id_miembro=f.id_miembro WHERE f.estado='PENDIENTE' AND m.estado='ACTIVO'")) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    /**
     * Guarda lo que mandó el miembro. Una foto null se deja como estaba (salvo que se pida quitarla).
     * Cualquier cambio vuelve a "Por revisar". Si no queda nada (sin fotos ni descripción), se borra la fila.
     */
    public void guardar(int id, byte[] seria, byte[] divertida, String descripcion, boolean quitarSeria, boolean quitarDivertida) throws SQLException {
        try (Connection c = getConnection()) {
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO com_foto (id_miembro, descripcion) VALUES (?,?) " +
                    "ON DUPLICATE KEY UPDATE descripcion=VALUES(descripcion), estado='PENDIENTE', nota=NULL, revisado_por=NULL, fecha_revision=NULL, fecha_envio=NOW()")) {
                ps.setInt(1, id); setTexto(ps, 2, descripcion); ps.executeUpdate();
            }
            for (Object[] x : new Object[][]{{"foto_seria", seria, quitarSeria}, {"foto_divertida", divertida, quitarDivertida}}) {
                if (x[1] == null && !(Boolean) x[2]) continue;
                try (PreparedStatement ps = c.prepareStatement("UPDATE com_foto SET " + x[0] + "=? WHERE id_miembro=?")) {
                    if (x[1] == null) ps.setNull(1, Types.BLOB); else ps.setBytes(1, (byte[]) x[1]);
                    ps.setInt(2, id); ps.executeUpdate();
                }
            }
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM com_foto WHERE id_miembro=? AND foto_seria IS NULL AND foto_divertida IS NULL AND descripcion IS NULL")) {
                ps.setInt(1, id); ps.executeUpdate();
            }
        }
    }

    public byte[] imagen(int id, boolean seria) throws SQLException {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(
                "SELECT " + (seria ? "foto_seria" : "foto_divertida") + " FROM com_foto WHERE id_miembro=?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) { return rs.next() ? rs.getBytes(1) : null; }
        }
    }

    public boolean revisar(int id, String estado, String nota, int yo) throws SQLException {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(
                "UPDATE com_foto SET estado=?, nota=?, revisado_por=?, fecha_revision=NOW() WHERE id_miembro=?")) {
            ps.setString(1, estado); setTexto(ps, 2, nota); ps.setInt(3, yo); ps.setInt(4, id);
            return ps.executeUpdate() > 0;
        }
    }

    // ======================================================================
    //  Talleristas
    // ======================================================================

    /** Ciclos que tienen talleres (para el filtro), del más reciente al más antiguo. */
    public List<String> ciclos() throws SQLException {
        List<String> l = new ArrayList<>();
        try (Connection c = getConnection(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT DISTINCT ciclo FROM taller ORDER BY ciclo DESC")) {
            while (rs.next()) l.add(rs.getString(1));
        }
        return l;
    }

    /**
     * Miembros activos que han sido talleristas (sin contar cuando no se presentaron ni talleres cancelados), con cuántos
     * talleres dictaron, su foto y si ya salieron en la historia destacada. Los que faltan en la destacada van primero.
     */
    public List<Map<String, Object>> talleristas(String ciclo) throws SQLException {
        List<Map<String, Object>> l = new ArrayList<>();
        String sql = "SELECT m.id_miembro, m.nombre, m.apodo, COUNT(DISTINCT t.id_taller) AS talleres, MAX(t.fecha) AS ultimo, " +
                "GROUP_CONCAT(DISTINCT tp.nivel ORDER BY FIELD(tp.nivel,'PRINCIPIANTE','BASICO','INTRO_RUEDA','RUEDA_BASICA') SEPARATOR ',') AS niveles, " +
                "f.estado AS foto_estado, f.foto_seria IS NOT NULL AS seria, f.foto_divertida IS NOT NULL AS divertida, f.descripcion, " +
                "d.fecha AS destacada, dm.nombre AS destacada_por " +
                "FROM taller_persona tp JOIN taller t ON t.id_taller=tp.id_taller JOIN miembro m ON m.id_miembro=tp.id_miembro " +
                "LEFT JOIN com_foto f ON f.id_miembro=m.id_miembro LEFT JOIN com_destacada d ON d.id_miembro=m.id_miembro " +
                "LEFT JOIN miembro dm ON dm.id_miembro=d.marcado_por " +
                "WHERE tp.funcion='TALLERISTA' AND t.estado<>'CANCELADO' AND (tp.asistencia IS NULL OR tp.asistencia<>'NO_SE_PRESENTO') " +
                "AND m.estado='ACTIVO'" + (ciclo == null ? "" : " AND t.ciclo=?") +
                " GROUP BY m.id_miembro, m.nombre, m.apodo, f.estado, f.foto_seria IS NOT NULL, f.foto_divertida IS NOT NULL, f.descripcion, d.fecha, dm.nombre " +
                "ORDER BY d.fecha IS NOT NULL, talleres DESC, m.nombre";
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            if (ciclo != null) ps.setString(1, ciclo);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", rs.getInt("id_miembro"));
                    m.put("nombre", rs.getString("nombre"));
                    String apodo = rs.getString("apodo");
                    m.put("apodo", apodo == null || apodo.isBlank() ? null : apodo);
                    m.put("iniciales", Formato.iniciales(rs.getString("nombre")));
                    m.put("talleres", rs.getInt("talleres"));
                    LocalDate u = fecha(rs, "ultimo");
                    m.put("ultimoTexto", u == null ? "" : Formato.ddmmyyyy(u));
                    List<String> niv = new ArrayList<>();
                    String nv = rs.getString("niveles");
                    if (nv != null) for (String n : nv.split(",")) niv.add(pe.sdp.beans.Taller.nombreNivel(n));
                    m.put("niveles", String.join(" · ", niv));
                    String fe = rs.getString("foto_estado");
                    m.put("fotoEstado", fe);
                    m.put("fotoEstadoTexto", estadoTexto(fe));
                    m.put("seria", rs.getBoolean("seria"));
                    m.put("divertida", rs.getBoolean("divertida"));
                    m.put("descripcion", rs.getString("descripcion"));
                    LocalDate d = fecha(rs, "destacada");
                    m.put("destacada", d != null);
                    m.put("destacadaTexto", d == null ? "" : Formato.ddmmyyyy(d));
                    m.put("destacadaPor", rs.getString("destacada_por"));
                    l.add(m);
                }
            }
        }
        return l;
    }

    public void marcarDestacada(int id, boolean si, int yo) throws SQLException {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(si
                ? "INSERT INTO com_destacada (id_miembro, fecha, marcado_por) VALUES (?, ?, ?) ON DUPLICATE KEY UPDATE fecha=VALUES(fecha), marcado_por=VALUES(marcado_por)"
                : "DELETE FROM com_destacada WHERE id_miembro=?")) {
            ps.setInt(1, id);
            if (si) { setFecha(ps, 2, LocalDate.now(Formato.ZONA)); ps.setInt(3, yo); }
            ps.executeUpdate();
        }
    }
}
