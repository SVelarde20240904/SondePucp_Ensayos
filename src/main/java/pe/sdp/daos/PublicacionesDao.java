package pe.sdp.daos;

import pe.sdp.util.Formato;

import java.sql.*;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Comunica fase 3: calendario de publicaciones y métricas.
 *  - Calendario del mes: proyectos (por fecha de publicación o la fecha objetivo), saludos de cumpleaños, grabaciones
 *    y lo que pasa en SDP para cubrir (talleres, eventos de Logística, visitas de RRPP).
 *  - Métricas: publicaciones por mes y tipo, a tiempo vs. tarde, saludos el mismo día, fotos de talleres/eventos en 48 h,
 *    seguidores por red y las publicaciones con más vistas (los números de cada publicación se anotan a mano).
 *  - Cada taller o evento realizado (desde que existe la fase 3) crea solo su proyecto "Fotos de…" para publicar en 48 h.
 */
public class PublicacionesDao extends BaseDao {

    public static final List<String> REDES_SEGUIDORES = List.of("INSTAGRAM", "TIKTOK", "TELEGRAM");
    /** Plazo para publicar las fotos de un taller o evento (Piloto 04 de Talleres). */
    public static final int HORAS_FOTOS = 48;

    private static LocalDate hoy() { return LocalDate.now(Formato.ZONA); }

    // ======================================================================
    // proyectos "Fotos de…" automáticos
    // ======================================================================

    private static volatile LocalDate ultimaRevision;

    /** Una vez al día: los talleres y eventos ya realizados que no tienen su proyecto de fotos, lo reciben. */
    public void generarFotosSiHaceFalta() throws SQLException {
        LocalDate h = hoy();
        if (h.equals(ultimaRevision)) return;
        generarFotos();
        ultimaRevision = h;
    }

    public void generarFotos() throws SQLException {
        try (Connection c = getConnection(); Statement st = c.createStatement()) {
            String desde;
            try (ResultSet rs = st.executeQuery("SELECT valor FROM config WHERE clave='comunica.fotos_desde'")) {
                if (!rs.next()) return;
                desde = rs.getString(1);
            }
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO com_proyecto (titulo, tipo, red, estado, descripcion, etiquetas, fecha_objetivo, id_taller) " +
                    "SELECT CONCAT('Fotos del taller', IFNULL(CONCAT(' ', t.numero), ''), ' (', DATE_FORMAT(t.fecha, '%d/%m'), ')'), 'POST', 'INSTAGRAM', 'EN_DESARROLLO', " +
                    "'Publicar las fotos del taller en las 48 horas siguientes.', 'fotos, taller', DATE_ADD(t.fecha, INTERVAL 2 DAY), t.id_taller " +
                    "FROM taller t WHERE t.estado='REALIZADO' AND t.fecha >= ? AND NOT EXISTS (SELECT 1 FROM com_proyecto p WHERE p.id_taller=t.id_taller)")) {
                ps.setString(1, desde); ps.executeUpdate();
            }
            if (existe(c, "log_evento"))
                try (PreparedStatement ps = c.prepareStatement(
                        "INSERT INTO com_proyecto (titulo, tipo, red, estado, descripcion, etiquetas, fecha_objetivo, id_evento) " +
                        "SELECT LEFT(CONCAT('Fotos: ', e.nombre), 120), 'POST', 'INSTAGRAM', 'EN_DESARROLLO', " +
                        "'Publicar las fotos del evento en las 48 horas siguientes.', 'fotos, evento', DATE_ADD(e.fecha, INTERVAL 2 DAY), e.id " +
                        "FROM log_evento e WHERE e.estado='REALIZADO' AND e.fecha >= ? AND NOT EXISTS (SELECT 1 FROM com_proyecto p WHERE p.id_evento=e.id)")) {
                    ps.setString(1, desde); ps.executeUpdate();
                }
        }
    }

    private static boolean existe(Connection c, String tabla) throws SQLException {
        try (ResultSet rs = c.getMetaData().getTables(c.getCatalog(), null, tabla, null)) { return rs.next(); }
    }

    /** Proyectos de fotos sin responsable que vencen mañana o ya vencieron (para el team en Pendientes). */
    public List<Map<String, Object>> fotosSinResponsable() throws SQLException {
        List<Map<String, Object>> l = new ArrayList<>();
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(
                "SELECT id, titulo, fecha_objetivo FROM com_proyecto WHERE (id_taller IS NOT NULL OR id_evento IS NOT NULL) AND id_responsable IS NULL " +
                "AND estado='EN_DESARROLLO' AND fecha_objetivo <= ? ORDER BY fecha_objetivo")) {
            setFecha(ps, 1, hoy().plusDays(1));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    LocalDate f = fecha(rs, "fecha_objetivo");
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", rs.getInt("id")); m.put("titulo", rs.getString("titulo"));
                    m.put("fechaTexto", Formato.ddmm(f)); m.put("vencido", f.isBefore(hoy()));
                    l.add(m);
                }
            }
        }
        return l;
    }

    // ======================================================================
    // calendario
    // ======================================================================

    private static Map<String, Object> item(String clase, String icono, String texto, String url, String tono, String detalle) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("clase", clase); m.put("icono", icono); m.put("texto", texto); m.put("url", url); m.put("tono", tono); m.put("detalle", detalle);
        return m;
    }

    /** Todo lo del mes por día (solo días con algo). */
    public Map<LocalDate, List<Map<String, Object>>> calendario(YearMonth ym) throws SQLException {
        Map<LocalDate, List<Map<String, Object>>> dias = new TreeMap<>();
        LocalDate d1 = ym.atDay(1), d2 = ym.atEndOfMonth(), h = hoy();
        try (Connection c = getConnection()) {
            // proyectos: publicados en su fecha de publicación; los demás (no ideas ni archivados) en su fecha objetivo
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT p.id, p.titulo, p.tipo, p.red, p.estado, p.fecha_objetivo, p.fecha_publicacion, r.nombre AS responsable FROM com_proyecto p " +
                    "LEFT JOIN miembro r ON r.id_miembro=p.id_responsable WHERE (p.estado='PUBLICADO' AND p.fecha_publicacion BETWEEN ? AND ?) " +
                    "OR (p.estado='EN_DESARROLLO' AND p.fecha_objetivo BETWEEN ? AND ?)")) {
                setFecha(ps, 1, d1); setFecha(ps, 2, d2); setFecha(ps, 3, d1); setFecha(ps, 4, d2);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        boolean pub = "PUBLICADO".equals(rs.getString("estado"));
                        LocalDate f = pub ? fecha(rs, "fecha_publicacion") : fecha(rs, "fecha_objetivo");
                        String tono = pub ? "ok" : (f.isBefore(h) ? "bad" : "info");
                        String det = ComunicaDao.tipoTexto(rs.getString("tipo")) + " · " + ComunicaDao.redTexto(rs.getString("red"))
                                + (pub ? " · publicado" : (f.isBefore(h) ? " · se pasó la fecha" : " · por publicar"))
                                + (rs.getString("responsable") == null ? "" : " · " + rs.getString("responsable"));
                        dias.computeIfAbsent(f, k -> new ArrayList<>()).add(item("proyecto", ComunicaDao.tipoIcono(rs.getString("tipo")), rs.getString("titulo"),
                                "/comunica/proyecto?id=" + rs.getInt("id"), tono, det));
                    }
                }
            }
            // saludos de cumpleaños
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT s.id, s.fecha, s.estado, m.nombre, m.apodo FROM com_saludo s JOIN miembro m ON m.id_miembro=s.id_miembro " +
                    "WHERE s.fecha BETWEEN ? AND ? AND s.estado<>'OMITIDO'")) {
                setFecha(ps, 1, d1); setFecha(ps, 2, d2);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        LocalDate f = fecha(rs, "fecha");
                        String est = rs.getString("estado"), apodo = rs.getString("apodo");
                        boolean pub = "PUBLICADO".equals(est);
                        dias.computeIfAbsent(f, k -> new ArrayList<>()).add(item("saludo", "🎂",
                                "Cumple de " + (apodo != null && !apodo.isBlank() ? apodo : rs.getString("nombre").split(" ")[0]),
                                "/comunica/saludo?id=" + rs.getInt("id"), pub ? "ok" : (f.isBefore(h) ? "bad" : "warn"),
                                "Saludo · " + ComunicaDao.estadoSaludoTexto(est)));
                    }
                }
            }
            // grabaciones
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT id, titulo, fecha, estado FROM com_grabacion WHERE fecha BETWEEN ? AND ? AND estado<>'CANCELADA'")) {
                setFecha(ps, 1, d1); setFecha(ps, 2, d2);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next())
                        dias.computeIfAbsent(fecha(rs, "fecha"), k -> new ArrayList<>()).add(item("grabacion", "🎬", rs.getString("titulo"),
                                "/comunica/grabacion?id=" + rs.getInt("id"), "GRABADA".equals(rs.getString("estado")) ? "ok" : "info", "Grabación"));
                }
            }
            // lo que pasa en SDP (para cubrir con fotos y videos)
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT numero, fecha FROM taller WHERE estado IN ('PROGRAMADO','REALIZADO') AND fecha BETWEEN ? AND ?")) {
                setFecha(ps, 1, d1); setFecha(ps, 2, d2);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Integer n = entero(rs, "numero");
                        dias.computeIfAbsent(fecha(rs, "fecha"), k -> new ArrayList<>()).add(item("sdp", "🎓", "Taller" + (n == null ? "" : " " + n),
                                null, "neutral", "En SDP · para cubrir"));
                    }
                }
            }
            if (existe(c, "log_evento"))
                try (PreparedStatement ps = c.prepareStatement("SELECT nombre, fecha FROM log_evento WHERE estado<>'CANCELADO' AND fecha BETWEEN ? AND ?")) {
                    setFecha(ps, 1, d1); setFecha(ps, 2, d2);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next())
                            dias.computeIfAbsent(fecha(rs, "fecha"), k -> new ArrayList<>()).add(item("sdp", "📦", rs.getString("nombre"), null, "neutral", "Evento de SDP · para cubrir"));
                    }
                }
            if (existe(c, "rrpp_visita"))
                try (PreparedStatement ps = c.prepareStatement("SELECT titulo, fecha FROM rrpp_visita WHERE estado IN ('CONVOCADA','REALIZADA') AND fecha BETWEEN ? AND ?")) {
                    setFecha(ps, 1, d1); setFecha(ps, 2, d2);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next())
                            dias.computeIfAbsent(fecha(rs, "fecha"), k -> new ArrayList<>()).add(item("sdp", "🚌", "Visita: " + rs.getString("titulo"), null, "neutral", "Visita formal · para cubrir"));
                    }
                }
        }
        // en cada día: primero lo de SDP, luego saludos, grabaciones y proyectos
        List<String> orden = List.of("sdp", "saludo", "grabacion", "proyecto");
        for (List<Map<String, Object>> l : dias.values()) l.sort(Comparator.comparingInt(m -> orden.indexOf(m.get("clase"))));
        return dias;
    }

    /** Proyectos en desarrollo sin fecha objetivo (no salen en el calendario). */
    public List<Map<String, Object>> sinFecha() throws SQLException {
        List<Map<String, Object>> l = new ArrayList<>();
        try (Connection c = getConnection(); Statement st = c.createStatement(); ResultSet rs = st.executeQuery(
                "SELECT p.id, p.titulo, p.tipo, r.nombre AS responsable FROM com_proyecto p LEFT JOIN miembro r ON r.id_miembro=p.id_responsable " +
                "WHERE p.estado='EN_DESARROLLO' AND p.fecha_objetivo IS NULL ORDER BY p.id")) {
            while (rs.next()) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", rs.getInt("id")); m.put("titulo", rs.getString("titulo")); m.put("icono", ComunicaDao.tipoIcono(rs.getString("tipo")));
                m.put("responsable", rs.getString("responsable"));
                l.add(m);
            }
        }
        return l;
    }

    // ======================================================================
    // métricas
    // ======================================================================

    /** Todo para la página de métricas en el periodo [desde, hoy]. */
    public Map<String, Object> metricas(LocalDate desde) throws SQLException {
        Map<String, Object> r = new LinkedHashMap<>();
        LocalDate h = hoy();
        try (Connection c = getConnection()) {
            // publicaciones por mes (todos los meses del periodo, aunque estén en 0)
            Map<YearMonth, Integer> porMes = new LinkedHashMap<>();
            for (YearMonth ym = YearMonth.from(desde); !ym.isAfter(YearMonth.from(h)); ym = ym.plusMonths(1)) porMes.put(ym, 0);
            int publicadas = 0, conFecha = 0, aTiempo = 0;
            Map<String, Integer> porTipo = new LinkedHashMap<>(), porRed = new LinkedHashMap<>();
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT tipo, red, fecha_objetivo, fecha_publicacion FROM com_proyecto WHERE estado IN ('PUBLICADO','ARCHIVADO') AND fecha_publicacion BETWEEN ? AND ?")) {
                setFecha(ps, 1, desde); setFecha(ps, 2, h);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        LocalDate fp = fecha(rs, "fecha_publicacion"), fo = fecha(rs, "fecha_objetivo");
                        publicadas++;
                        porMes.merge(YearMonth.from(fp), 1, Integer::sum);
                        porTipo.merge(ComunicaDao.tipoTexto(rs.getString("tipo")), 1, Integer::sum);
                        porRed.merge(ComunicaDao.redTexto(rs.getString("red")), 1, Integer::sum);
                        if (fo != null) { conFecha++; if (!fp.isAfter(fo)) aTiempo++; }
                    }
                }
            }
            r.put("porMes", porMes); r.put("porTipo", ordenar(porTipo)); r.put("porRed", ordenar(porRed));
            r.put("publicadas", publicadas); r.put("conFecha", conFecha); r.put("aTiempo", aTiempo);
            r.put("pctATiempo", conFecha == 0 ? null : Math.round(100.0 * aTiempo / conFecha));
            // vencidos ahora (en desarrollo con la fecha pasada)
            try (PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM com_proyecto WHERE estado='EN_DESARROLLO' AND fecha_objetivo < ?")) {
                setFecha(ps, 1, h);
                try (ResultSet rs = ps.executeQuery()) { rs.next(); r.put("vencidos", rs.getInt(1)); }
            }

            // saludos de cumpleaños: el mismo día (o antes), tarde, sin publicar
            int sTotal = 0, sDia = 0, sTarde = 0, sNo = 0;
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT fecha, estado, fecha_publicado FROM com_saludo WHERE fecha BETWEEN ? AND ? AND estado<>'OMITIDO'")) {
                setFecha(ps, 1, desde); setFecha(ps, 2, h);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        sTotal++;
                        LocalDate f = fecha(rs, "fecha"), fp = fecha(rs, "fecha_publicado");
                        if (!"PUBLICADO".equals(rs.getString("estado"))) sNo++;
                        else if (fp == null || !fp.isAfter(f)) sDia++;
                        else sTarde++;
                    }
                }
            }
            r.put("saludosTotal", sTotal); r.put("saludosDia", sDia); r.put("saludosTarde", sTarde); r.put("saludosNo", sNo);
            r.put("pctSaludos", sTotal == 0 ? null : Math.round(100.0 * sDia / sTotal));

            // fotos de talleres y eventos en 48 h
            List<Map<String, Object>> fotos = new ArrayList<>();
            int fTotal = 0, fOk = 0;
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT p.id, p.titulo, p.estado, p.fecha_publicacion, COALESCE(t.fecha, e.fecha) AS base FROM com_proyecto p " +
                    "LEFT JOIN taller t ON t.id_taller=p.id_taller LEFT JOIN log_evento e ON e.id=p.id_evento " +
                    "WHERE (p.id_taller IS NOT NULL OR p.id_evento IS NOT NULL) AND COALESCE(t.fecha, e.fecha) BETWEEN ? AND ? ORDER BY base DESC")) {
                setFecha(ps, 1, desde); setFecha(ps, 2, h);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        LocalDate base = fecha(rs, "base"), fp = fecha(rs, "fecha_publicacion");
                        boolean pub = fp != null && !"EN_DESARROLLO".equals(rs.getString("estado")) && !"IDEA".equals(rs.getString("estado"));
                        long dias = pub ? ChronoUnit.DAYS.between(base, fp) : -1;
                        boolean ok = pub && dias <= HORAS_FOTOS / 24;
                        boolean corre = !pub && !h.isAfter(base.plusDays(HORAS_FOTOS / 24));
                        if (!corre) { fTotal++; if (ok) fOk++; }
                        Map<String, Object> m = new LinkedHashMap<>();
                        m.put("id", rs.getInt("id")); m.put("titulo", rs.getString("titulo")); m.put("baseTexto", Formato.ddmm(base));
                        m.put("estadoTexto", pub ? (ok ? (dias == 0 ? "El mismo día" : "A las " + dias * 24 + " h") : "Tarde (" + dias + " días)") : (corre ? "Corre el plazo" : "Sin publicar"));
                        m.put("tono", pub ? (ok ? "ok" : "warn") : (corre ? "info" : "bad"));
                        fotos.add(m);
                    }
                }
            }
            r.put("fotos", fotos); r.put("fotosTotal", fTotal); r.put("fotosOk", fOk);
            r.put("pctFotos", fTotal == 0 ? null : Math.round(100.0 * fOk / fTotal));

            // publicaciones con más vistas (y promedio por tipo) según los números anotados
            List<Map<String, Object>> top = new ArrayList<>();
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT id, titulo, tipo, red, fecha_publicacion, m_vistas, m_likes, m_comentarios, m_compartidos, m_guardados FROM com_proyecto " +
                    "WHERE fecha_publicacion BETWEEN ? AND ? AND (m_vistas IS NOT NULL OR m_likes IS NOT NULL) " +
                    "ORDER BY COALESCE(m_vistas,0) DESC, COALESCE(m_likes,0) DESC LIMIT 10")) {
                setFecha(ps, 1, desde); setFecha(ps, 2, h);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> m = new LinkedHashMap<>();
                        m.put("id", rs.getInt("id")); m.put("titulo", rs.getString("titulo"));
                        m.put("icono", ComunicaDao.tipoIcono(rs.getString("tipo"))); m.put("red", ComunicaDao.redTexto(rs.getString("red")));
                        m.put("fechaTexto", Formato.ddmm(fecha(rs, "fecha_publicacion")));
                        for (String k : List.of("vistas", "likes", "comentarios", "compartidos", "guardados")) m.put(k, entero(rs, "m_" + k));
                        top.add(m);
                    }
                }
            }
            r.put("top", top);
            Map<String, Integer> vistasTipo = new LinkedHashMap<>();
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT tipo, ROUND(AVG(m_vistas)) FROM com_proyecto WHERE fecha_publicacion BETWEEN ? AND ? AND m_vistas IS NOT NULL GROUP BY tipo ORDER BY 2 DESC")) {
                setFecha(ps, 1, desde); setFecha(ps, 2, h);
                try (ResultSet rs = ps.executeQuery()) { while (rs.next()) vistasTipo.put(ComunicaDao.tipoTexto(rs.getString(1)), rs.getInt(2)); }
            }
            r.put("vistasTipo", vistasTipo);
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT COUNT(*) FROM com_proyecto WHERE fecha_publicacion BETWEEN ? AND ? AND estado='PUBLICADO' AND m_vistas IS NULL AND m_likes IS NULL")) {
                setFecha(ps, 1, desde); setFecha(ps, 2, h);
                try (ResultSet rs = ps.executeQuery()) { rs.next(); r.put("sinNumeros", rs.getInt(1)); }
            }
        }
        r.put("seguidores", seguidores());
        return r;
    }

    private static List<Map<String, Object>> ordenar(Map<String, Integer> m) {
        List<Map<String, Object>> l = new ArrayList<>();
        m.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).forEach(e -> { Map<String, Object> x = new LinkedHashMap<>(); x.put("k", e.getKey()); x.put("v", e.getValue()); l.add(x); });
        return l;
    }

    // ---------- seguidores ----------

    /** Por red: lista de {fecha, fechaTexto, seguidores, cambio} en orden de fecha. */
    public Map<String, List<Map<String, Object>>> seguidores() throws SQLException {
        Map<String, List<Map<String, Object>>> m = new LinkedHashMap<>();
        try (Connection c = getConnection(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT red, fecha, seguidores FROM com_seguidores ORDER BY FIELD(red,'INSTAGRAM','TIKTOK','TELEGRAM'), fecha")) {
            while (rs.next()) {
                List<Map<String, Object>> l = m.computeIfAbsent(rs.getString("red"), k -> new ArrayList<>());
                int n = rs.getInt("seguidores");
                Map<String, Object> x = new LinkedHashMap<>();
                LocalDate f = fecha(rs, "fecha");
                x.put("fecha", f.toString()); x.put("fechaTexto", Formato.ddmm(f)); x.put("fechaLarga", Formato.ddmmyyyy(f)); x.put("seguidores", n);
                x.put("cambio", l.isEmpty() ? null : n - (Integer) l.get(l.size() - 1).get("seguidores"));
                l.add(x);
            }
        }
        return m;
    }

    public void guardarSeguidores(String red, LocalDate fecha, int n, int yo) throws SQLException {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(
                "INSERT INTO com_seguidores (red, fecha, seguidores, registrado_por) VALUES (?,?,?,?) ON DUPLICATE KEY UPDATE seguidores=VALUES(seguidores), registrado_por=VALUES(registrado_por)")) {
            ps.setString(1, red); setFecha(ps, 2, fecha); ps.setInt(3, n); ps.setInt(4, yo); ps.executeUpdate();
        }
    }

    public void borrarSeguidores(String red, LocalDate fecha) throws SQLException {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement("DELETE FROM com_seguidores WHERE red=? AND fecha=?")) {
            ps.setString(1, red); setFecha(ps, 2, fecha); ps.executeUpdate();
        }
    }

    /** ¿Ya se anotaron los seguidores de este mes? */
    public boolean seguidoresDelMes() throws SQLException {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement("SELECT 1 FROM com_seguidores WHERE fecha >= ? LIMIT 1")) {
            setFecha(ps, 1, YearMonth.from(hoy()).atDay(1));
            try (ResultSet rs = ps.executeQuery()) { return rs.next(); }
        }
    }

    // ---------- números de una publicación ----------

    public void guardarMetricas(int id, Integer vistas, Integer likes, Integer comentarios, Integer compartidos, Integer guardados, LocalDate fechaPublicacion) throws SQLException {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(
                "UPDATE com_proyecto SET m_vistas=?, m_likes=?, m_comentarios=?, m_compartidos=?, m_guardados=?, metricas_fecha=?, " +
                "fecha_publicacion=COALESCE(?, fecha_publicacion) WHERE id=?")) {
            setEntero(ps, 1, vistas); setEntero(ps, 2, likes); setEntero(ps, 3, comentarios); setEntero(ps, 4, compartidos); setEntero(ps, 5, guardados);
            setFecha(ps, 6, hoy()); setFecha(ps, 7, fechaPublicacion); ps.setInt(8, id); ps.executeUpdate();
        }
    }
}
