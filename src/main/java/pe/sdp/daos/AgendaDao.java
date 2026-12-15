package pe.sdp.daos;

import pe.sdp.util.Formato;
import pe.sdp.util.Mapas;

import java.math.BigDecimal;
import java.sql.*;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.util.*;

/**
 * RRPP fase 2: agenda de casino de Lima y mapa.
 *  · Eventos FIJOS (se repiten cada semana, o una vez al mes: "el primer sábado") y ÚNICOS (una fecha).
 *  · Se cruzan con lo de SDP (ensayos, talleres y visitas formales) para ver choques de horario.
 *  · Coordenadas sacadas del link de Google Maps (Mapas) para el mapa de OpenStreetMap.
 */
public class AgendaDao extends BaseDao {

    public static final String[] DIAS = {"", "Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo"};
    /** Dónde se ponen los eventos de SDP en el mapa (la PUCP), si no se configura otra cosa. */
    public static final double[] PUCP = {-12.069472, -77.079442};

    private static LocalDate hoy() { return LocalDate.now(Formato.ZONA); }

    public static String repeticionTexto(String tipo, Integer dia, Integer semanaMes) {
        if (!"FIJO".equals(tipo) || dia == null || dia < 1 || dia > 7) return "";
        String d = DIAS[dia].toLowerCase(Formato.ES);
        if (semanaMes == null || semanaMes == 0) return "Todos los " + (d.endsWith("s") ? d : d + "s");
        String n = switch (semanaMes) { case 1 -> "primer"; case 2 -> "segundo"; case 3 -> "tercer"; case 4 -> "cuarto"; default -> "último"; };
        return "El " + n + " " + d + " de cada mes";
    }

    private static Map<String, Object> evento(ResultSet rs) throws SQLException {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", rs.getInt("id"));
        m.put("nombre", rs.getString("nombre"));
        String tipo = rs.getString("tipo");
        m.put("tipo", tipo);
        Integer dia = entero(rs, "dia_semana"), sem = entero(rs, "semana_mes");
        m.put("diaSemana", dia); m.put("semanaMes", sem);
        m.put("repeticion", repeticionTexto(tipo, dia, sem));
        LocalDate f = fecha(rs, "fecha");
        m.put("fecha", f); m.put("fechaIso", f == null ? "" : f.toString());
        m.put("fechaTexto", f == null ? "" : Formato.capital(Formato.fechaLarga(f)));
        LocalTime hi = hora(rs, "hora_inicio"), hf = hora(rs, "hora_fin");
        m.put("horaInicio", hi); m.put("horaFin", hf);
        m.put("horaInicioIso", hi == null ? "" : hi.toString()); m.put("horaFinIso", hf == null ? "" : hf.toString());
        m.put("horario", horario(hi, hf));
        for (String[] k : new String[][]{{"lugar", "lugar"}, {"linkMapa", "link_mapa"}, {"organizador", "organizador"}, {"costo", "costo"},
                                         {"linkInfo", "link_info"}, {"notas", "notas"}, {"contacto", "contacto"}})
            m.put(k[0], rs.getString(k[1]));
        m.put("idContacto", entero(rs, "id_contacto"));
        BigDecimal lat = rs.getBigDecimal("lat"), lng = rs.getBigDecimal("lng");
        if (lat == null || lng == null) { lat = rs.getBigDecimal("c_lat"); lng = rs.getBigDecimal("c_lng"); }   // sin link propio: donde está la rueda
        m.put("lat", lat); m.put("lng", lng); m.put("ubicado", lat != null && lng != null);
        m.put("activo", rs.getBoolean("activo"));
        return m;
    }

    static String horario(LocalTime a, LocalTime b) {
        if (a == null) return "Hora por confirmar";
        return Formato.hora(a) + (b == null ? "" : " – " + Formato.hora(b));
    }

    private static final String EV_SQL = "SELECT e.*, c.nombre AS contacto, c.lat AS c_lat, c.lng AS c_lng FROM rrpp_evento e LEFT JOIN rrpp_contacto c ON c.id=e.id_contacto ";

    /** Todos los eventos (para la lista de RRPP): fijos primero, luego únicos por fecha. */
    public List<Map<String, Object>> eventos(boolean inactivos) throws SQLException {
        List<Map<String, Object>> l = new ArrayList<>();
        try (Connection c = getConnection(); Statement st = c.createStatement(); ResultSet rs = st.executeQuery(EV_SQL +
                (inactivos ? "" : "WHERE e.activo=1 AND (e.tipo='FIJO' OR e.fecha >= CURDATE() - INTERVAL 7 DAY) ") +
                "ORDER BY e.tipo='UNICO', e.dia_semana, e.fecha, e.hora_inicio, e.nombre")) {
            while (rs.next()) l.add(evento(rs));
        }
        return l;
    }

    public Map<String, Object> evento(int id) throws SQLException {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(EV_SQL + "WHERE e.id=?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) { return rs.next() ? evento(rs) : null; }
        }
    }

    public int crear(Map<String, Object> d, int yo) throws SQLException {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(
                "INSERT INTO rrpp_evento (nombre, tipo, dia_semana, semana_mes, fecha, hora_inicio, hora_fin, lugar, link_mapa, lat, lng, id_contacto, " +
                "organizador, costo, link_info, notas, creado_por) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)", Statement.RETURN_GENERATED_KEYS)) {
            llenar(ps, d); ps.setInt(17, yo); ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) { rs.next(); return rs.getInt(1); }
        }
    }

    public void actualizar(int id, Map<String, Object> d) throws SQLException {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(
                "UPDATE rrpp_evento SET nombre=?, tipo=?, dia_semana=?, semana_mes=?, fecha=?, hora_inicio=?, hora_fin=?, lugar=?, link_mapa=?, lat=?, lng=?, " +
                "id_contacto=?, organizador=?, costo=?, link_info=?, notas=? WHERE id=?")) {
            llenar(ps, d); ps.setInt(17, id); ps.executeUpdate();
        }
    }

    private static void llenar(PreparedStatement ps, Map<String, Object> d) throws SQLException {
        ps.setString(1, (String) d.get("nombre"));
        ps.setString(2, (String) d.get("tipo"));
        setEntero(ps, 3, (Integer) d.get("diaSemana"));
        setEntero(ps, 4, (Integer) d.get("semanaMes"));
        setFecha(ps, 5, (LocalDate) d.get("fecha"));
        int i = 6;
        for (String k : new String[]{"horaInicio", "horaFin"}) {
            LocalTime h = (LocalTime) d.get(k);
            if (h == null) ps.setNull(i++, Types.TIME); else ps.setTime(i++, Time.valueOf(h));
        }
        setTexto(ps, 8, (String) d.get("lugar"));
        setTexto(ps, 9, (String) d.get("linkMapa"));
        double[] xy = (double[]) d.get("coords");
        if (xy == null) { ps.setNull(10, Types.DECIMAL); ps.setNull(11, Types.DECIMAL); }
        else { ps.setBigDecimal(10, BigDecimal.valueOf(xy[0])); ps.setBigDecimal(11, BigDecimal.valueOf(xy[1])); }
        setEntero(ps, 12, (Integer) d.get("idContacto"));
        setTexto(ps, 13, (String) d.get("organizador"));
        setTexto(ps, 14, (String) d.get("costo"));
        setTexto(ps, 15, (String) d.get("linkInfo"));
        setTexto(ps, 16, (String) d.get("notas"));
    }

    public void activar(int id, boolean activo) throws SQLException {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement("UPDATE rrpp_evento SET activo=? WHERE id=?")) {
            ps.setBoolean(1, activo); ps.setInt(2, id); ps.executeUpdate();
        }
    }

    public void eliminar(int id) throws SQLException {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement("DELETE FROM rrpp_evento WHERE id=?")) {
            ps.setInt(1, id); ps.executeUpdate();
        }
    }

    // ======================================================================
    //  La semana: eventos de Lima + lo de SDP, con cruces
    // ======================================================================

    /** ¿Cae este evento fijo en la fecha d? */
    static boolean caeEn(Integer dia, Integer semanaMes, LocalDate d) {
        if (dia == null || d.getDayOfWeek().getValue() != dia) return false;
        if (semanaMes == null || semanaMes == 0) return true;
        if (semanaMes >= 5) return d.plusWeeks(1).getMonthValue() != d.getMonthValue();      // el último del mes
        return (d.getDayOfMonth() - 1) / 7 + 1 == semanaMes;
    }

    private static boolean existe(Connection c, String tabla) throws SQLException {
        try (ResultSet rs = c.getMetaData().getTables(c.getCatalog(), null, tabla, null)) { return rs.next(); }
    }

    private static Map<String, Object> ocurrencia(LocalDate f, LocalTime hi, LocalTime hf, String nombre, String lugar, boolean sdp, String origen,
                                                  Integer id, String url, BigDecimal lat, BigDecimal lng) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("fecha", f); m.put("horaInicio", hi); m.put("horaFin", hf); m.put("horario", horario(hi, hf));
        m.put("nombre", nombre); m.put("lugar", lugar); m.put("sdp", sdp); m.put("origen", origen); m.put("id", id); m.put("url", url);
        m.put("lat", lat); m.put("lng", lng);
        m.put("cruces", new ArrayList<String>());
        return m;
    }

    /** Todo lo que pasa entre desde y hasta (inclusive), ordenado por fecha y hora, con los cruces marcados. */
    public List<Map<String, Object>> ocurrencias(LocalDate desde, LocalDate hasta) throws SQLException {
        List<Map<String, Object>> l = new ArrayList<>();
        try (Connection c = getConnection()) {
            // eventos de Lima
            try (PreparedStatement ps = c.prepareStatement(EV_SQL + "WHERE e.activo=1 AND (e.tipo='FIJO' OR e.fecha BETWEEN ? AND ?)")) {
                setFecha(ps, 1, desde); setFecha(ps, 2, hasta);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> e = evento(rs);
                        List<LocalDate> dias = new ArrayList<>();
                        if ("UNICO".equals(e.get("tipo"))) dias.add((LocalDate) e.get("fecha"));
                        else for (LocalDate d = desde; !d.isAfter(hasta); d = d.plusDays(1))
                            if (caeEn((Integer) e.get("diaSemana"), (Integer) e.get("semanaMes"), d)) dias.add(d);
                        for (LocalDate d : dias) {
                            Map<String, Object> o = ocurrencia(d, (LocalTime) e.get("horaInicio"), (LocalTime) e.get("horaFin"), (String) e.get("nombre"),
                                    (String) e.get("lugar"), false, "FIJO".equals(e.get("tipo")) ? "Fijo" : "Único", (Integer) e.get("id"),
                                    "/agenda/evento?id=" + e.get("id"), (BigDecimal) e.get("lat"), (BigDecimal) e.get("lng"));
                            o.put("costo", e.get("costo")); o.put("organizador", e.get("organizador")); o.put("linkInfo", e.get("linkInfo"));
                            o.put("linkMapa", e.get("linkMapa")); o.put("repeticion", e.get("repeticion"));
                            l.add(o);
                        }
                    }
                }
            }
            BigDecimal plat = BigDecimal.valueOf(PUCP[0]), plng = BigDecimal.valueOf(PUCP[1]);
            // ensayos de SDP (programados o ya hechos)
            try (PreparedStatement ps = c.prepareStatement("SELECT id_ensayo, tipo, fecha, hora_inicio, hora_fin, lugar FROM ensayo " +
                    "WHERE estado IN ('PROGRAMADO','CERRADO') AND fecha BETWEEN ? AND ?")) {
                setFecha(ps, 1, desde); setFecha(ps, 2, hasta);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        String t = rs.getString("tipo");
                        String nom = "Ensayo " + switch (t) { case "COMPETENCIA" -> "de competencia"; case "NIVELACION" -> "de nivelación"; case "EXHIBICION" -> "de exhibición"; default -> "general"; };
                        l.add(ocurrencia(fecha(rs, "fecha"), hora(rs, "hora_inicio"), hora(rs, "hora_fin"), nom + " (SDP)", rs.getString("lugar"), true, "Ensayo",
                                rs.getInt("id_ensayo"), null, plat, plng));
                    }
                }
            }
            // talleres del jueves
            try (PreparedStatement ps = c.prepareStatement("SELECT id_taller, numero, fecha, hora_inicio, hora_fin, lugar FROM taller " +
                    "WHERE estado IN ('PROGRAMADO','REALIZADO') AND fecha BETWEEN ? AND ?")) {
                setFecha(ps, 1, desde); setFecha(ps, 2, hasta);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Integer n = entero(rs, "numero");
                        l.add(ocurrencia(fecha(rs, "fecha"), hora(rs, "hora_inicio"), hora(rs, "hora_fin"), "Taller" + (n == null ? "" : " " + n) + " (SDP)",
                                rs.getString("lugar"), true, "Taller", rs.getInt("id_taller"), null, plat, plng));
                    }
                }
            }
            // visitas formales convocadas
            try (PreparedStatement ps = c.prepareStatement("SELECT v.id, v.titulo, v.fecha, v.hora, v.lugar, k.lat, k.lng FROM rrpp_visita v " +
                    "LEFT JOIN rrpp_contacto k ON k.id=v.id_contacto WHERE v.estado IN ('CONVOCADA','REALIZADA') AND v.fecha BETWEEN ? AND ?")) {
                setFecha(ps, 1, desde); setFecha(ps, 2, hasta);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next())
                        l.add(ocurrencia(fecha(rs, "fecha"), hora(rs, "hora"), null, "Visita: " + rs.getString("titulo") + " (SDP)", rs.getString("lugar"), true,
                                "Visita", rs.getInt("id"), "/visitas", rs.getBigDecimal("lat"), rs.getBigDecimal("lng")));
                }
            }
            // eventos de SDP (Logística): chocolatada, aniversario, presentaciones...
            if (existe(c, "log_evento"))
                try (PreparedStatement ps = c.prepareStatement("SELECT id, nombre, fecha, hora, lugar FROM log_evento " +
                        "WHERE estado IN ('PLANIFICADO','REALIZADO') AND fecha BETWEEN ? AND ?")) {
                    setFecha(ps, 1, desde); setFecha(ps, 2, hasta);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next())
                            l.add(ocurrencia(fecha(rs, "fecha"), hora(rs, "hora"), null, rs.getString("nombre") + " (SDP)", rs.getString("lugar"), true,
                                    "Evento", rs.getInt("id"), null, plat, plng));
                    }
                }
        }
        l.sort(Comparator.comparing((Map<String, Object> m) -> (LocalDate) m.get("fecha"))
                .thenComparing(m -> (LocalTime) m.get("horaInicio"), Comparator.nullsLast(Comparator.naturalOrder())));
        marcarCruces(l);
        return l;
    }

    /**
     * Un evento de Lima "se cruza" con uno de SDP si es el mismo día y los horarios se pisan.
     * Sin hora de fin se asume 3 horas; si alguno no tiene hora, basta con que sea el mismo día.
     */
    @SuppressWarnings("unchecked")
    static void marcarCruces(List<Map<String, Object>> l) {
        for (Map<String, Object> a : l) {
            if (Boolean.TRUE.equals(a.get("sdp"))) continue;
            for (Map<String, Object> b : l) {
                if (!Boolean.TRUE.equals(b.get("sdp")) || !a.get("fecha").equals(b.get("fecha"))) continue;
                LocalTime ai = (LocalTime) a.get("horaInicio"), bi = (LocalTime) b.get("horaInicio");
                boolean choca = true;
                if (ai != null && bi != null) {
                    LocalTime af = a.get("horaFin") != null ? (LocalTime) a.get("horaFin") : fin(ai);
                    LocalTime bf = b.get("horaFin") != null ? (LocalTime) b.get("horaFin") : fin(bi);
                    choca = ai.isBefore(bf) && bi.isBefore(af);
                }
                if (choca) {
                    ((List<String>) a.get("cruces")).add((String) b.get("nombre"));
                    ((List<String>) b.get("cruces")).add((String) a.get("nombre"));
                }
            }
        }
        for (Map<String, Object> m : l) m.put("cruce", !((List<String>) m.get("cruces")).isEmpty());
    }

    private static LocalTime fin(LocalTime a) { return a.isAfter(LocalTime.of(20, 59)) ? LocalTime.MAX : a.plusHours(3); }

    /** Lunes de la semana de d. */
    public static LocalDate lunes(LocalDate d) { return d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)); }

    // ======================================================================
    //  Mapa: contactos del directorio con coordenadas
    // ======================================================================

    /** Contactos (ruedas, academias…) con o sin ubicación. {id, nombre, categoria, ubicacion, horario, linkMapa, lat, lng, instagram} */
    public List<Map<String, Object>> contactosMapa() throws SQLException {
        List<Map<String, Object>> l = new ArrayList<>();
        try (Connection c = getConnection(); Statement st = c.createStatement(); ResultSet rs = st.executeQuery(
                "SELECT id, nombre, categoria, ubicacion, horario, link_mapa, lat, lng, instagram, estado FROM rrpp_contacto " +
                "ORDER BY FIELD(categoria,'RUEDA','ACADEMIA','CENTRO_FEDERADO','H_T','AUTORIDAD','PROVEEDOR','OTRO'), nombre")) {
            while (rs.next()) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", rs.getInt("id")); m.put("nombre", rs.getString("nombre"));
                m.put("categoria", rs.getString("categoria")); m.put("categoriaTexto", RrppDao.categoriaTexto(rs.getString("categoria")));
                m.put("ubicacion", rs.getString("ubicacion")); m.put("horario", rs.getString("horario"));
                m.put("linkMapa", rs.getString("link_mapa")); m.put("instagram", rs.getString("instagram"));
                m.put("estado", rs.getString("estado"));
                BigDecimal lat = rs.getBigDecimal("lat"), lng = rs.getBigDecimal("lng");
                m.put("lat", lat); m.put("lng", lng); m.put("ubicado", lat != null && lng != null);
                l.add(m);
            }
        }
        return l;
    }

    /** Pone (o quita) las coordenadas de un contacto según su link de Google Maps. Devuelve si quedó ubicado. */
    public boolean ubicarContacto(int id, String linkMapa) throws SQLException {
        double[] xy = Mapas.coordenadas(linkMapa);
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement("UPDATE rrpp_contacto SET lat=?, lng=? WHERE id=?")) {
            if (xy == null) { ps.setNull(1, Types.DECIMAL); ps.setNull(2, Types.DECIMAL); }
            else { ps.setBigDecimal(1, BigDecimal.valueOf(xy[0])); ps.setBigDecimal(2, BigDecimal.valueOf(xy[1])); }
            ps.setInt(3, id); ps.executeUpdate();
        }
        return xy != null;
    }

    /** Intenta ubicar los contactos que tienen link pero no coordenadas. Devuelve {ubicados, sinPoder}. */
    public int[] ubicarFaltantes() throws SQLException {
        int ok = 0, no = 0;
        for (Map<String, Object> m : contactosMapa()) {
            if (Boolean.TRUE.equals(m.get("ubicado")) || m.get("linkMapa") == null) continue;
            if (ubicarContacto((Integer) m.get("id"), (String) m.get("linkMapa"))) ok++; else no++;
        }
        return new int[]{ok, no};
    }

    /** Lo próximo (para el resumen de RRPP / Inicio): eventos de Lima de hoy a 6 días. */
    public List<Map<String, Object>> proximosDeLima(int dias) throws SQLException {
        List<Map<String, Object>> l = new ArrayList<>();
        for (Map<String, Object> o : ocurrencias(hoy(), hoy().plusDays(dias))) if (!Boolean.TRUE.equals(o.get("sdp"))) l.add(o);
        return l;
    }
}
