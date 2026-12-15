package pe.sdp.daos;

import pe.sdp.util.Formato;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;

/**
 * Logística: inventario de las cosas de SDP (dónde se guardan y quién las tiene ahora), eventos de SDP enlazados a la
 * caja de Finanzas (lo que salió del casillero, gastos e ingresos que aprueba Finanzas) y planes de trabajo con tareas.
 */
public class LogisticaDao extends BaseDao {

    public static final List<String> CATEGORIAS_ITEM = List.of("SONIDO", "CABLES", "DECORACION", "VESTUARIO", "MERCH", "COCINA", "PAPELERIA", "LIMPIEZA", "OTROS");
    public static final List<String> ESTADOS_ITEM = List.of("BUENO", "REGULAR", "MALOGRADO", "PERDIDO", "DE_BAJA");
    public static final List<String> TIPOS_EVENTO = List.of("SOCIAL", "BENEFICO", "PRESENTACION", "TALLER_ESPECIAL", "INTERNO", "OTRO");
    public static final List<String> ESTADOS_EVENTO = List.of("PLANIFICADO", "REALIZADO", "CANCELADO");
    /** Tareas que casi todo evento necesita (se agregan al crear su plan de trabajo si se pide). */
    public static final List<String> TAREAS_EVENTO = List.of(
            "Reservar el lugar y confirmar la fecha", "Armar el presupuesto y avisar a Finanzas", "Hacer las compras (guardar boletas o capturas)",
            "Separar lo que sale del casillero (parlante, cables, decoración)", "Armar y desarmar el día del evento",
            "Pasarle fotos a Comunica", "Devolver todo al casillero", "Registrar gastos e ingresos en la web");

    public static String categoriaItemTexto(String c) {
        return switch (c == null ? "" : c) {
            case "SONIDO" -> "Sonido"; case "CABLES" -> "Cables y extensiones"; case "DECORACION" -> "Decoración"; case "VESTUARIO" -> "Vestuario";
            case "MERCH" -> "Merch"; case "COCINA" -> "Cocina y comida"; case "PAPELERIA" -> "Papelería"; case "LIMPIEZA" -> "Limpieza"; default -> "Otros";
        };
    }
    public static String iconoItem(String c) {
        return switch (c == null ? "" : c) {
            case "SONIDO" -> "🔊"; case "CABLES" -> "🔌"; case "DECORACION" -> "🎈"; case "VESTUARIO" -> "👕"; case "MERCH" -> "📌";
            case "COCINA" -> "🍫"; case "PAPELERIA" -> "📝"; case "LIMPIEZA" -> "🧹"; default -> "📦";
        };
    }
    public static String estadoItemTexto(String e) {
        return switch (e == null ? "" : e) {
            case "BUENO" -> "Bueno"; case "REGULAR" -> "Regular"; case "MALOGRADO" -> "Malogrado"; case "PERDIDO" -> "Perdido"; default -> "Dado de baja";
        };
    }
    public static String tipoEventoTexto(String t) {
        return switch (t == null ? "" : t) {
            case "SOCIAL" -> "Social"; case "BENEFICO" -> "Benéfico"; case "PRESENTACION" -> "Presentación"; case "TALLER_ESPECIAL" -> "Taller especial";
            case "INTERNO" -> "Interno"; default -> "Otro";
        };
    }
    public static String estadoEventoTexto(String e) {
        return switch (e == null ? "" : e) { case "PLANIFICADO" -> "Planificado"; case "REALIZADO" -> "Realizado"; default -> "Cancelado"; };
    }

    private static LocalDate hoy() { return LocalDate.now(Formato.ZONA); }
    private static BigDecimal cero(BigDecimal v) { return v == null ? BigDecimal.ZERO : v; }

    // ======================================================================
    // personas
    // ======================================================================

    /** El team Logística (para encargados y responsables). */
    public List<Map<String, Object>> equipo() throws SQLException {
        return personas("SELECT m.id_miembro, m.nombre FROM miembro m JOIN miembro_team mt ON mt.id_miembro=m.id_miembro JOIN team t ON t.id_team=mt.id_team " +
                        "WHERE t.codigo='LOGISTICA' AND m.estado='ACTIVO' ORDER BY m.nombre");
    }

    /** Todos los activos (cualquiera puede llevarse el parlante o tener una tarea). */
    public List<Map<String, Object>> activos() throws SQLException {
        return personas("SELECT id_miembro, nombre FROM miembro WHERE estado='ACTIVO' ORDER BY nombre");
    }

    private List<Map<String, Object>> personas(String sql) throws SQLException {
        List<Map<String, Object>> l = new ArrayList<>();
        try (Connection c = getConnection(); Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) { Map<String, Object> m = new LinkedHashMap<>(); m.put("id", rs.getInt(1)); m.put("nombre", rs.getString(2)); l.add(m); }
        }
        return l;
    }

    public boolean esActivo(int id) throws SQLException {
        return existe("SELECT 1 FROM miembro WHERE id_miembro=? AND estado='ACTIVO'", id);
    }

    /** ¿Tiene ese permiso por alguno de sus roles? (para Pendientes, que no ve la sesión) */
    public boolean tienePermiso(int id, String codigo) throws SQLException {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(
                "SELECT 1 FROM miembro_rol r JOIN rol_permiso rp ON rp.id_rol=r.id_rol JOIN permiso p ON p.id_permiso=rp.id_permiso WHERE r.id_miembro=? AND p.codigo=?")) {
            ps.setInt(1, id); ps.setString(2, codigo);
            try (ResultSet rs = ps.executeQuery()) { return rs.next(); }
        }
    }

    private boolean existe(String sql, int id) throws SQLException {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) { return rs.next(); }
        }
    }

    // ======================================================================
    // inventario
    // ======================================================================

    private static final String ITEM_SQL = "SELECT i.*, m.nombre AS custodio, " +
            "(SELECT e.nombre FROM log_evento_item ei JOIN log_evento e ON e.id=ei.id_evento WHERE ei.id_item=i.id AND ei.devuelto=0 " +
            " AND e.estado<>'CANCELADO' ORDER BY e.fecha DESC LIMIT 1) AS en_evento, " +
            "(SELECT ei.id_evento FROM log_evento_item ei JOIN log_evento e ON e.id=ei.id_evento WHERE ei.id_item=i.id AND ei.devuelto=0 " +
            " AND e.estado<>'CANCELADO' ORDER BY e.fecha DESC LIMIT 1) AS id_en_evento " +
            "FROM log_item i LEFT JOIN miembro m ON m.id_miembro=i.id_custodio ";

    private Map<String, Object> item(ResultSet rs) throws SQLException {
        Map<String, Object> m = new LinkedHashMap<>();
        String cat = rs.getString("categoria"), est = rs.getString("estado");
        m.put("id", rs.getInt("id")); m.put("nombre", rs.getString("nombre"));
        m.put("categoria", cat); m.put("categoriaTexto", categoriaItemTexto(cat)); m.put("icono", iconoItem(cat));
        m.put("cantidad", rs.getInt("cantidad")); m.put("ubicacion", rs.getString("ubicacion"));
        m.put("estado", est); m.put("estadoTexto", estadoItemTexto(est));
        m.put("tono", switch (est) { case "BUENO" -> "ok"; case "REGULAR" -> "warn"; case "DE_BAJA" -> "neutral"; default -> "bad"; });
        m.put("idCustodio", entero(rs, "id_custodio")); m.put("custodio", rs.getString("custodio"));
        LocalDateTime desde = fechaHora(rs, "custodio_desde");
        m.put("desdeTexto", desde == null ? "" : Formato.ddmm(desde.toLocalDate()));
        m.put("dias", desde == null ? 0 : (int) java.time.temporal.ChronoUnit.DAYS.between(desde.toLocalDate(), hoy()));
        m.put("seLleva", rs.getBoolean("se_lleva"));
        BigDecimal v = rs.getBigDecimal("valor");
        m.put("valor", v); m.put("valorTexto", v == null ? "" : Formato.soles(v));
        m.put("notas", rs.getString("notas"));
        m.put("enEvento", rs.getString("en_evento")); m.put("idEnEvento", entero(rs, "id_en_evento"));
        return m;
    }

    /** El inventario (sin lo dado de baja, salvo que se pida), por categoría y nombre. */
    public List<Map<String, Object>> items(String categoria, boolean bajas) throws SQLException {
        List<Map<String, Object>> l = new ArrayList<>();
        String sql = ITEM_SQL + "WHERE 1=1 " + (bajas ? "" : "AND i.estado <> 'DE_BAJA' ") + (categoria == null ? "" : "AND i.categoria=? ") +
                     "ORDER BY FIELD(i.categoria,'SONIDO','CABLES','DECORACION','VESTUARIO','MERCH','COCINA','PAPELERIA','LIMPIEZA','OTROS'), i.nombre";
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            if (categoria != null) ps.setString(1, categoria);
            try (ResultSet rs = ps.executeQuery()) { while (rs.next()) l.add(item(rs)); }
        }
        return l;
    }

    public Map<String, Object> item(int id) throws SQLException {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(ITEM_SQL + "WHERE i.id=?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) { return rs.next() ? item(rs) : null; }
        }
    }

    /** Lo que alguien tiene ahora (en su casa, en su mochila...). */
    public List<Map<String, Object>> queTiene(int idMiembro) throws SQLException {
        List<Map<String, Object>> l = new ArrayList<>();
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(ITEM_SQL + "WHERE i.id_custodio=? ORDER BY i.custodio_desde")) {
            ps.setInt(1, idMiembro);
            try (ResultSet rs = ps.executeQuery()) { while (rs.next()) l.add(item(rs)); }
        }
        return l;
    }

    /** Todo lo que está en manos de alguien, del que lo tiene hace más tiempo al más reciente. */
    public List<Map<String, Object>> enManos() throws SQLException {
        List<Map<String, Object>> l = new ArrayList<>();
        try (Connection c = getConnection(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery(ITEM_SQL + "WHERE i.id_custodio IS NOT NULL ORDER BY i.custodio_desde")) {
            while (rs.next()) l.add(item(rs));
        }
        return l;
    }

    /** Las cosas marcadas "se lleva después del taller/ensayo" que hoy están en el casillero o con alguien. */
    public List<Map<String, Object>> quePuedenLlevarse() throws SQLException {
        List<Map<String, Object>> l = new ArrayList<>();
        try (Connection c = getConnection(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery(ITEM_SQL + "WHERE i.se_lleva=1 AND i.estado NOT IN ('PERDIDO','DE_BAJA') ORDER BY i.nombre")) {
            while (rs.next()) l.add(item(rs));
        }
        return l;
    }

    /** {total, unidades, enManos, malogrados, perdidos, valor} sin contar lo dado de baja. */
    public Map<String, Object> resumenInventario() throws SQLException {
        Map<String, Object> m = new LinkedHashMap<>();
        try (Connection c = getConnection(); Statement st = c.createStatement(); ResultSet rs = st.executeQuery(
                "SELECT COUNT(*), COALESCE(SUM(cantidad),0), SUM(id_custodio IS NOT NULL), SUM(estado='MALOGRADO'), SUM(estado='PERDIDO'), " +
                "COALESCE(SUM(valor*cantidad),0) FROM log_item WHERE estado<>'DE_BAJA'")) {
            rs.next();
            m.put("total", rs.getInt(1)); m.put("unidades", rs.getInt(2)); m.put("enManos", rs.getInt(3));
            m.put("malogrados", rs.getInt(4)); m.put("perdidos", rs.getInt(5)); m.put("valor", Formato.soles(rs.getBigDecimal(6)));
        }
        return m;
    }

    /** Historial de una cosa: quién se la llevó, cuándo volvió, a qué evento fue, cambios de estado. */
    public List<Map<String, Object>> historialItem(int id) throws SQLException {
        List<Map<String, Object>> l = new ArrayList<>();
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(
                "SELECT h.*, m.nombre AS miembro, r.nombre AS registrador, e.nombre AS evento FROM log_item_mov h " +
                "LEFT JOIN miembro m ON m.id_miembro=h.id_miembro LEFT JOIN miembro r ON r.id_miembro=h.registrado_por " +
                "LEFT JOIN log_evento e ON e.id=h.id_evento WHERE h.id_item=? ORDER BY h.fecha DESC, h.id DESC LIMIT 60")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> m = new LinkedHashMap<>();
                    String t = rs.getString("tipo"), quien = rs.getString("miembro"), ev = rs.getString("evento");
                    m.put("fecha", Formato.ddmmHora(fechaHora(rs, "fecha")));
                    m.put("texto", switch (t) {
                        case "ALTA" -> "Se agregó al inventario";
                        case "SE_LLEVA" -> "Se lo lleva " + (quien == null ? "alguien" : quien);
                        case "DEVUELVE" -> "Volvió al casillero" + (quien == null ? "" : " (lo tenía " + quien + ")");
                        case "A_EVENTO" -> "Salió para " + (ev == null ? "un evento" : ev);
                        case "VUELVE_EVENTO" -> "Volvió de " + (ev == null ? "un evento" : ev);
                        case "ESTADO" -> "Cambió de estado";
                        case "CANTIDAD" -> "Cambió la cantidad";
                        default -> "Se dio de baja";
                    });
                    m.put("detalle", rs.getString("detalle")); m.put("registrador", rs.getString("registrador"));
                    m.put("tipo", t);
                    l.add(m);
                }
            }
        }
        return l;
    }

    private static void mov(Connection c, int idItem, String tipo, Integer idMiembro, Integer idEvento, String detalle, int yo) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO log_item_mov (id_item, fecha, tipo, id_miembro, id_evento, detalle, registrado_por) VALUES (?,?,?,?,?,?,?)")) {
            ps.setInt(1, idItem); setFechaHora(ps, 2, LocalDateTime.now(Formato.ZONA)); ps.setString(3, tipo); setEntero(ps, 4, idMiembro);
            setEntero(ps, 5, idEvento); setTexto(ps, 6, detalle); ps.setInt(7, yo); ps.executeUpdate();
        }
    }

    /** d: nombre, categoria, cantidad, ubicacion, estado, seLleva, valor, notas */
    public int crearItem(Map<String, Object> d, int yo) throws SQLException {
        try (Connection c = getConnection()) {
            int id;
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO log_item (nombre, categoria, cantidad, ubicacion, estado, se_lleva, valor, notas, creado_por) " +
                    "VALUES (?,?,?,?,?,?,?,?,?)", Statement.RETURN_GENERATED_KEYS)) {
                llenarItem(ps, d); ps.setInt(9, yo); ps.executeUpdate();
                try (ResultSet rs = ps.getGeneratedKeys()) { rs.next(); id = rs.getInt(1); }
            }
            mov(c, id, "ALTA", null, null, d.get("cantidad") + " · " + estadoItemTexto((String) d.get("estado")), yo);
            return id;
        }
    }

    public void actualizarItem(int id, Map<String, Object> d, int yo) throws SQLException {
        Map<String, Object> antes = item(id);
        if (antes == null) return;
        try (Connection c = getConnection()) {
            try (PreparedStatement ps = c.prepareStatement("UPDATE log_item SET nombre=?, categoria=?, cantidad=?, ubicacion=?, estado=?, se_lleva=?, valor=?, notas=? WHERE id=?")) {
                llenarItem(ps, d); ps.setInt(9, id); ps.executeUpdate();
            }
            if (!Objects.equals(antes.get("estado"), d.get("estado")))
                mov(c, id, "DE_BAJA".equals(d.get("estado")) ? "BAJA" : "ESTADO", null, null,
                        estadoItemTexto((String) antes.get("estado")) + " → " + estadoItemTexto((String) d.get("estado")), yo);
            if (!Objects.equals(antes.get("cantidad"), d.get("cantidad")))
                mov(c, id, "CANTIDAD", null, null, antes.get("cantidad") + " → " + d.get("cantidad"), yo);
            // lo que se da de baja o se pierde ya no lo tiene nadie
            if ("DE_BAJA".equals(d.get("estado")) || "PERDIDO".equals(d.get("estado")))
                try (PreparedStatement ps = c.prepareStatement("UPDATE log_item SET id_custodio=NULL, custodio_desde=NULL WHERE id=?")) { ps.setInt(1, id); ps.executeUpdate(); }
        }
    }

    private static void llenarItem(PreparedStatement ps, Map<String, Object> d) throws SQLException {
        ps.setString(1, (String) d.get("nombre")); ps.setString(2, (String) d.get("categoria")); ps.setInt(3, (Integer) d.get("cantidad"));
        setTexto(ps, 4, (String) d.get("ubicacion")); ps.setString(5, (String) d.get("estado")); ps.setBoolean(6, Boolean.TRUE.equals(d.get("seLleva")));
        ps.setBigDecimal(7, (BigDecimal) d.get("valor")); setTexto(ps, 8, (String) d.get("notas"));
    }

    /** Alguien se lleva la cosa (después del taller, para un ensayo...). Si otro la tenía, se la pasa. */
    public void llevar(int idItem, int idMiembro, String detalle, int yo) throws SQLException {
        try (Connection c = getConnection()) {
            Integer antes = null;
            try (PreparedStatement ps = c.prepareStatement("SELECT id_custodio FROM log_item WHERE id=?")) {
                ps.setInt(1, idItem);
                try (ResultSet rs = ps.executeQuery()) { if (!rs.next()) return; antes = entero(rs, "id_custodio"); }
            }
            if (Objects.equals(antes, idMiembro)) return;
            try (PreparedStatement ps = c.prepareStatement("UPDATE log_item SET id_custodio=?, custodio_desde=? WHERE id=?")) {
                ps.setInt(1, idMiembro); setFechaHora(ps, 2, LocalDateTime.now(Formato.ZONA)); ps.setInt(3, idItem); ps.executeUpdate();
            }
            mov(c, idItem, "SE_LLEVA", idMiembro, null, detalle, yo);
        }
    }

    /** Vuelve al casillero (o a su lugar de siempre). */
    public void devolver(int idItem, String detalle, int yo) throws SQLException {
        try (Connection c = getConnection()) {
            Integer antes;
            try (PreparedStatement ps = c.prepareStatement("SELECT id_custodio FROM log_item WHERE id=?")) {
                ps.setInt(1, idItem);
                try (ResultSet rs = ps.executeQuery()) { if (!rs.next()) return; antes = entero(rs, "id_custodio"); }
            }
            if (antes == null) return;
            try (PreparedStatement ps = c.prepareStatement("UPDATE log_item SET id_custodio=NULL, custodio_desde=NULL WHERE id=?")) { ps.setInt(1, idItem); ps.executeUpdate(); }
            mov(c, idItem, "DEVUELVE", antes, null, detalle, yo);
        }
    }

    public void eliminarItem(int id) throws SQLException {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement("DELETE FROM log_item WHERE id=?")) { ps.setInt(1, id); ps.executeUpdate(); }
    }

    // ======================================================================
    // eventos
    // ======================================================================

    private static final String EV_SQL = "SELECT e.*, m.nombre AS encargado, " +
            "(SELECT COALESCE(SUM(monto),0) FROM caja_movimiento k WHERE k.id_evento=e.id AND k.tipo='GASTO') AS gastado, " +
            "(SELECT COALESCE(SUM(monto),0) FROM caja_movimiento k WHERE k.id_evento=e.id AND k.tipo='INGRESO') AS ingresado, " +
            "(SELECT COUNT(*) FROM log_evento_mov x WHERE x.id_evento=e.id AND x.estado='PENDIENTE') AS por_aprobar, " +
            "(SELECT COUNT(*) FROM log_evento_item ei WHERE ei.id_evento=e.id) AS cosas, " +
            "(SELECT COUNT(*) FROM log_evento_item ei WHERE ei.id_evento=e.id AND ei.devuelto=0) AS sin_volver " +
            "FROM log_evento e LEFT JOIN miembro m ON m.id_miembro=e.id_encargado ";

    private Map<String, Object> evento(ResultSet rs) throws SQLException {
        Map<String, Object> m = new LinkedHashMap<>();
        LocalDate f = fecha(rs, "fecha");
        LocalTime h = hora(rs, "hora");
        String tipo = rs.getString("tipo"), est = rs.getString("estado");
        m.put("id", rs.getInt("id")); m.put("nombre", rs.getString("nombre"));
        m.put("tipo", tipo); m.put("tipoTexto", tipoEventoTexto(tipo));
        m.put("fecha", f); m.put("fechaTexto", Formato.fechaLarga(f)); m.put("fechaCorta", Formato.ddmm(f));
        m.put("hora", h); m.put("horaTexto", Formato.hora(h)); m.put("horaInput", h == null ? "" : h.toString());
        m.put("lugar", rs.getString("lugar")); m.put("descripcion", rs.getString("descripcion"));
        m.put("estado", est); m.put("estadoTexto", estadoEventoTexto(est));
        m.put("tono", switch (est) { case "REALIZADO" -> "ok"; case "CANCELADO" -> "neutral"; default -> "info"; });
        m.put("idEncargado", entero(rs, "id_encargado")); m.put("encargado", rs.getString("encargado"));
        BigDecimal pres = rs.getBigDecimal("presupuesto"), meta = rs.getBigDecimal("meta_ingreso");
        BigDecimal gas = cero(rs.getBigDecimal("gastado")), ing = cero(rs.getBigDecimal("ingresado"));
        m.put("presupuesto", pres); m.put("presupuestoTexto", pres == null ? "" : Formato.soles(pres));
        m.put("metaIngreso", meta); m.put("metaIngresoTexto", meta == null ? "" : Formato.soles(meta));
        m.put("gastado", gas); m.put("gastadoTexto", Formato.soles(gas));
        m.put("ingresado", ing); m.put("ingresadoTexto", Formato.soles(ing));
        BigDecimal bal = ing.subtract(gas);
        m.put("balance", bal); m.put("balanceTexto", (bal.signum() < 0 ? "− " : "") + Formato.soles(bal.abs()));
        m.put("balanceTono", bal.signum() > 0 ? "ok" : (bal.signum() < 0 ? "bad" : "neutral"));
        // cuánto del presupuesto se usó (para la barra)
        m.put("pctPresupuesto", pres == null || pres.signum() <= 0 ? null : gas.multiply(BigDecimal.valueOf(100)).divide(pres, 0, RoundingMode.HALF_UP).intValue());
        m.put("pasado", f.isBefore(hoy()));
        m.put("porAprobar", rs.getInt("por_aprobar")); m.put("cosas", rs.getInt("cosas")); m.put("sinVolver", rs.getInt("sin_volver"));
        return m;
    }

    /** Próximos (desde hoy, sin cancelados) o todos, del más cercano/reciente. */
    public List<Map<String, Object>> eventos(boolean todos) throws SQLException {
        List<Map<String, Object>> l = new ArrayList<>();
        String sql = EV_SQL + (todos ? "ORDER BY e.fecha DESC" : "WHERE e.estado='PLANIFICADO' OR (e.fecha >= ? AND e.estado <> 'CANCELADO') ORDER BY e.fecha");
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            if (!todos) setFecha(ps, 1, hoy());
            try (ResultSet rs = ps.executeQuery()) { while (rs.next()) l.add(evento(rs)); }
        }
        return l;
    }

    public Map<String, Object> evento(int id) throws SQLException {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(EV_SQL + "WHERE e.id=?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) { return rs.next() ? evento(rs) : null; }
        }
    }

    /** Para los selects (enlazar planes o movimientos de caja): {id, nombre} de los últimos eventos. */
    public List<Map<String, Object>> eventosCortos() throws SQLException {
        List<Map<String, Object>> l = new ArrayList<>();
        try (Connection c = getConnection(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT id, nombre, fecha FROM log_evento WHERE estado<>'CANCELADO' ORDER BY fecha DESC LIMIT 40")) {
            while (rs.next()) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", rs.getInt(1)); m.put("nombre", rs.getString(2) + " (" + Formato.ddmm(fecha(rs, "fecha")) + ")");
                l.add(m);
            }
        }
        return l;
    }

    /**
     * d: nombre, tipo, fecha, hora, lugar, descripcion, idEncargado, presupuesto, metaIngreso.
     * Los movimientos de caja que ya tenían ese nombre de proyecto (ej. "Chocolatada") quedan enlazados al evento.
     */
    public int crearEvento(Map<String, Object> d, int yo) throws SQLException {
        try (Connection c = getConnection()) {
            int id;
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO log_evento (nombre, tipo, fecha, hora, lugar, descripcion, id_encargado, presupuesto, meta_ingreso, creado_por) " +
                    "VALUES (?,?,?,?,?,?,?,?,?,?)", Statement.RETURN_GENERATED_KEYS)) {
                llenarEvento(ps, d); ps.setInt(10, yo); ps.executeUpdate();
                try (ResultSet rs = ps.getGeneratedKeys()) { rs.next(); id = rs.getInt(1); }
            }
            try (PreparedStatement ps = c.prepareStatement("UPDATE caja_movimiento SET id_evento=? WHERE id_evento IS NULL AND LOWER(TRIM(proyecto))=LOWER(TRIM(?))")) {
                ps.setInt(1, id); ps.setString(2, (String) d.get("nombre")); ps.executeUpdate();
            }
            return id;
        }
    }

    public void actualizarEvento(int id, Map<String, Object> d) throws SQLException {
        try (Connection c = getConnection()) {
            try (PreparedStatement ps = c.prepareStatement("UPDATE log_evento SET nombre=?, tipo=?, fecha=?, hora=?, lugar=?, descripcion=?, id_encargado=?, " +
                    "presupuesto=?, meta_ingreso=? WHERE id=?")) {
                llenarEvento(ps, d); ps.setInt(10, id); ps.executeUpdate();
            }
            // en la caja el proyecto se llama como el evento
            try (PreparedStatement ps = c.prepareStatement("UPDATE caja_movimiento SET proyecto=? WHERE id_evento=?")) {
                ps.setString(1, recortar((String) d.get("nombre"), 80)); ps.setInt(2, id); ps.executeUpdate();
            }
        }
    }

    private static void llenarEvento(PreparedStatement ps, Map<String, Object> d) throws SQLException {
        ps.setString(1, (String) d.get("nombre")); ps.setString(2, (String) d.get("tipo")); setFecha(ps, 3, (LocalDate) d.get("fecha"));
        ps.setTime(4, d.get("hora") == null ? null : Time.valueOf((LocalTime) d.get("hora")));
        setTexto(ps, 5, (String) d.get("lugar")); setTexto(ps, 6, (String) d.get("descripcion")); setEntero(ps, 7, (Integer) d.get("idEncargado"));
        ps.setBigDecimal(8, (BigDecimal) d.get("presupuesto")); ps.setBigDecimal(9, (BigDecimal) d.get("metaIngreso"));
    }

    public void estadoEvento(int id, String estado) throws SQLException {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement("UPDATE log_evento SET estado=? WHERE id=?")) {
            ps.setString(1, estado); ps.setInt(2, id); ps.executeUpdate();
        }
    }

    /** Borra el evento: lo que salió del casillero vuelve, los movimientos de caja se quedan (sin evento). */
    public void eliminarEvento(int id, int yo) throws SQLException {
        for (Map<String, Object> it : itemsEvento(id)) if (!Boolean.TRUE.equals(it.get("devuelto"))) devolverDeEvento(id, (Integer) it.get("id"), yo);
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement("DELETE FROM log_evento WHERE id=?")) { ps.setInt(1, id); ps.executeUpdate(); }
    }

    /** Lo que salió del casillero para el evento. */
    public List<Map<String, Object>> itemsEvento(int idEvento) throws SQLException {
        List<Map<String, Object>> l = new ArrayList<>();
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(
                "SELECT ei.*, i.nombre, i.categoria, i.cantidad AS total FROM log_evento_item ei JOIN log_item i ON i.id=ei.id_item " +
                "WHERE ei.id_evento=? ORDER BY ei.devuelto, i.nombre")) {
            ps.setInt(1, idEvento);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", rs.getInt("id_item")); m.put("nombre", rs.getString("nombre")); m.put("icono", iconoItem(rs.getString("categoria")));
                    m.put("cantidad", rs.getInt("cantidad")); m.put("total", rs.getInt("total"));
                    m.put("devuelto", rs.getBoolean("devuelto")); m.put("nota", rs.getString("nota"));
                    l.add(m);
                }
            }
        }
        return l;
    }

    public void sacarParaEvento(int idEvento, int idItem, int cantidad, String nota, int yo) throws SQLException {
        try (Connection c = getConnection()) {
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO log_evento_item (id_evento, id_item, cantidad, nota) VALUES (?,?,?,?) " +
                    "ON DUPLICATE KEY UPDATE cantidad=VALUES(cantidad), nota=VALUES(nota), devuelto=0")) {
                ps.setInt(1, idEvento); ps.setInt(2, idItem); ps.setInt(3, cantidad); setTexto(ps, 4, nota); ps.executeUpdate();
            }
            mov(c, idItem, "A_EVENTO", null, idEvento, cantidad > 1 ? cantidad + " unidades" : null, yo);
        }
    }

    public void devolverDeEvento(int idEvento, int idItem, int yo) throws SQLException {
        try (Connection c = getConnection()) {
            int n;
            try (PreparedStatement ps = c.prepareStatement("UPDATE log_evento_item SET devuelto=1 WHERE id_evento=? AND id_item=? AND devuelto=0")) {
                ps.setInt(1, idEvento); ps.setInt(2, idItem); n = ps.executeUpdate();
            }
            if (n > 0) mov(c, idItem, "VUELVE_EVENTO", null, idEvento, null, yo);
        }
    }

    public void quitarDeEvento(int idEvento, int idItem) throws SQLException {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement("DELETE FROM log_evento_item WHERE id_evento=? AND id_item=?")) {
            ps.setInt(1, idEvento); ps.setInt(2, idItem); ps.executeUpdate();
        }
    }

    // ---------- gastos e ingresos del evento ----------

    private static final String MOV_SQL = "SELECT x.*, e.nombre AS evento, r.nombre AS registrador, v.nombre AS revisor FROM log_evento_mov x " +
            "JOIN log_evento e ON e.id=x.id_evento LEFT JOIN miembro r ON r.id_miembro=x.registrado_por LEFT JOIN miembro v ON v.id_miembro=x.revisado_por ";

    private Map<String, Object> movEvento(ResultSet rs) throws SQLException {
        Map<String, Object> m = new LinkedHashMap<>();
        String est = rs.getString("estado");
        LocalDate f = fecha(rs, "fecha");
        m.put("id", rs.getInt("id")); m.put("idEvento", rs.getInt("id_evento")); m.put("evento", rs.getString("evento"));
        m.put("tipo", rs.getString("tipo")); m.put("fecha", f); m.put("fechaTexto", Formato.ddmmyyyy(f));
        m.put("categoria", rs.getString("categoria")); m.put("concepto", rs.getString("concepto"));
        m.put("monto", rs.getBigDecimal("monto")); m.put("montoTexto", Formato.soles(rs.getBigDecimal("monto")));
        m.put("pagadoPor", rs.getString("pagado_por")); m.put("comprobante", rs.getString("comprobante"));
        m.put("estado", est); m.put("estadoTexto", switch (est) { case "APROBADO" -> "En la caja"; case "RECHAZADO" -> "Rechazado"; default -> "Por aprobar"; });
        m.put("tono", switch (est) { case "APROBADO" -> "ok"; case "RECHAZADO" -> "bad"; default -> "warn"; });
        m.put("nota", rs.getString("nota_revision")); m.put("idCaja", entero(rs, "id_caja"));
        m.put("registrador", rs.getString("registrador")); m.put("idRegistrador", entero(rs, "registrado_por"));
        m.put("revisor", rs.getString("revisor"));
        return m;
    }

    public List<Map<String, Object>> movsEvento(int idEvento) throws SQLException {
        List<Map<String, Object>> l = new ArrayList<>();
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(MOV_SQL + "WHERE x.id_evento=? AND x.estado<>'APROBADO' ORDER BY x.fecha DESC, x.id DESC")) {
            ps.setInt(1, idEvento);
            try (ResultSet rs = ps.executeQuery()) { while (rs.next()) l.add(movEvento(rs)); }
        }
        return l;
    }

    public Map<String, Object> movEvento(int id) throws SQLException {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(MOV_SQL + "WHERE x.id=?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) { return rs.next() ? movEvento(rs) : null; }
        }
    }

    /** Lo que espera a Finanzas, del más antiguo al más nuevo. */
    public List<Map<String, Object>> porAprobar() throws SQLException {
        List<Map<String, Object>> l = new ArrayList<>();
        try (Connection c = getConnection(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery(MOV_SQL + "WHERE x.estado='PENDIENTE' ORDER BY x.fecha_registro")) {
            while (rs.next()) l.add(movEvento(rs));
        }
        return l;
    }

    public int cuantosPorAprobar() throws SQLException {
        try (Connection c = getConnection(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM log_evento_mov WHERE estado='PENDIENTE'")) { rs.next(); return rs.getInt(1); }
    }

    public void registrarMov(int idEvento, String tipo, LocalDate fecha, String categoria, String concepto, BigDecimal monto,
                             String pagadoPor, String comprobante, int yo) throws SQLException {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(
                "INSERT INTO log_evento_mov (id_evento, tipo, fecha, categoria, concepto, monto, pagado_por, comprobante, registrado_por) VALUES (?,?,?,?,?,?,?,?,?)")) {
            ps.setInt(1, idEvento); ps.setString(2, tipo); setFecha(ps, 3, fecha); ps.setString(4, categoria); ps.setString(5, concepto);
            ps.setBigDecimal(6, monto); setTexto(ps, 7, pagadoPor); setTexto(ps, 8, comprobante); ps.setInt(9, yo); ps.executeUpdate();
        }
    }

    public void borrarMov(int id) throws SQLException {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement("DELETE FROM log_evento_mov WHERE id=? AND estado<>'APROBADO'")) {
            ps.setInt(1, id); ps.executeUpdate();
        }
    }

    /** Finanzas lo aprueba: pasa a la caja como movimiento del evento. Devuelve false si ya no estaba pendiente. */
    public boolean aprobar(int idMov, int yo) throws SQLException {
        try (Connection c = getConnection()) {
            c.setAutoCommit(false);
            try {
                Map<String, Object> x = null;
                try (PreparedStatement ps = c.prepareStatement("SELECT x.*, e.nombre FROM log_evento_mov x JOIN log_evento e ON e.id=x.id_evento " +
                        "WHERE x.id=? AND x.estado='PENDIENTE' FOR UPDATE")) {
                    ps.setInt(1, idMov);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            x = new HashMap<>();
                            x.put("idEvento", rs.getInt("id_evento")); x.put("tipo", rs.getString("tipo")); x.put("fecha", fecha(rs, "fecha"));
                            x.put("categoria", rs.getString("categoria")); x.put("concepto", rs.getString("concepto")); x.put("monto", rs.getBigDecimal("monto"));
                            x.put("pagadoPor", rs.getString("pagado_por")); x.put("nombre", rs.getString("nombre"));
                        }
                    }
                }
                if (x == null) { c.rollback(); return false; }
                String concepto = (String) x.get("concepto");
                if (x.get("pagadoPor") != null) concepto += ("GASTO".equals(x.get("tipo")) ? " · pagó " : " · recibió ") + x.get("pagadoPor");
                int idCaja;
                try (PreparedStatement ps = c.prepareStatement("INSERT INTO caja_movimiento (fecha, tipo, categoria, concepto, monto, proyecto, registrado_por, id_evento) " +
                        "VALUES (?,?,?,?,?,?,?,?)", Statement.RETURN_GENERATED_KEYS)) {
                    setFecha(ps, 1, (LocalDate) x.get("fecha")); ps.setString(2, (String) x.get("tipo")); ps.setString(3, (String) x.get("categoria"));
                    ps.setString(4, recortar(concepto, 200)); ps.setBigDecimal(5, (BigDecimal) x.get("monto"));
                    ps.setString(6, recortar((String) x.get("nombre"), 80)); ps.setInt(7, yo); ps.setInt(8, (Integer) x.get("idEvento"));
                    ps.executeUpdate();
                    try (ResultSet rs = ps.getGeneratedKeys()) { rs.next(); idCaja = rs.getInt(1); }
                }
                try (PreparedStatement ps = c.prepareStatement("UPDATE log_evento_mov SET estado='APROBADO', id_caja=?, revisado_por=?, fecha_revision=NOW(), nota_revision=NULL WHERE id=?")) {
                    ps.setInt(1, idCaja); ps.setInt(2, yo); ps.setInt(3, idMov); ps.executeUpdate();
                }
                c.commit();
                return true;
            } catch (SQLException e) { c.rollback(); throw e; }
            finally { c.setAutoCommit(true); }
        }
    }

    public void rechazar(int idMov, String nota, int yo) throws SQLException {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(
                "UPDATE log_evento_mov SET estado='RECHAZADO', nota_revision=?, revisado_por=?, fecha_revision=NOW() WHERE id=? AND estado='PENDIENTE'")) {
            ps.setString(1, nota); ps.setInt(2, yo); ps.setInt(3, idMov); ps.executeUpdate();
        }
    }

    /** Lo que ya está en la caja para el evento. */
    public List<Map<String, Object>> cajaEvento(int idEvento) throws SQLException {
        return cajaMovs("WHERE k.id_evento=? ORDER BY k.fecha DESC, k.id DESC", idEvento);
    }

    /** Movimientos de caja de los 60 días alrededor del evento que no son de ningún evento (para que Finanzas los enlace). */
    public List<Map<String, Object>> cajaSinEvento(LocalDate cerca) throws SQLException {
        List<Map<String, Object>> l = new ArrayList<>();
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(
                "SELECT k.*, NULL AS nombre FROM caja_movimiento k WHERE k.id_evento IS NULL AND k.fecha BETWEEN ? AND ? ORDER BY k.fecha DESC, k.id DESC LIMIT 40")) {
            setFecha(ps, 1, cerca.minusDays(30)); setFecha(ps, 2, cerca.plusDays(30));
            try (ResultSet rs = ps.executeQuery()) { while (rs.next()) l.add(cajaMov(rs)); }
        }
        return l;
    }

    private List<Map<String, Object>> cajaMovs(String where, int id) throws SQLException {
        List<Map<String, Object>> l = new ArrayList<>();
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(
                "SELECT k.*, m.nombre FROM caja_movimiento k LEFT JOIN miembro m ON m.id_miembro=k.registrado_por " + where)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) { while (rs.next()) l.add(cajaMov(rs)); }
        }
        return l;
    }

    private Map<String, Object> cajaMov(ResultSet rs) throws SQLException {
        Map<String, Object> m = new LinkedHashMap<>();
        LocalDate f = fecha(rs, "fecha");
        m.put("id", rs.getInt("id")); m.put("fechaTexto", Formato.ddmmyyyy(f)); m.put("tipo", rs.getString("tipo"));
        m.put("categoria", rs.getString("categoria")); m.put("concepto", rs.getString("concepto"));
        m.put("montoTexto", Formato.soles(rs.getBigDecimal("monto"))); m.put("proyecto", rs.getString("proyecto"));
        m.put("registradoPor", rs.getString("nombre"));
        return m;
    }

    /** Finanzas enlaza (o suelta) un movimiento de caja con un evento; en la caja el proyecto queda con el nombre del evento. */
    public void enlazarCaja(int idCaja, Integer idEvento) throws SQLException {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(idEvento == null
                ? "UPDATE caja_movimiento SET id_evento=NULL WHERE id=?"
                : "UPDATE caja_movimiento k JOIN log_evento e ON e.id=? SET k.id_evento=e.id, k.proyecto=LEFT(e.nombre,80) WHERE k.id=?")) {
            if (idEvento == null) ps.setInt(1, idCaja); else { ps.setInt(1, idEvento); ps.setInt(2, idCaja); }
            ps.executeUpdate();
        }
    }

    // ======================================================================
    // planes de trabajo
    // ======================================================================

    private static final String PLAN_SQL = "SELECT p.*, m.nombre AS responsable, e.nombre AS evento, " +
            "(SELECT COUNT(*) FROM log_tarea t WHERE t.id_plan=p.id) AS total, (SELECT COUNT(*) FROM log_tarea t WHERE t.id_plan=p.id AND t.hecha=1) AS hechas " +
            "FROM log_plan p LEFT JOIN miembro m ON m.id_miembro=p.id_responsable LEFT JOIN log_evento e ON e.id=p.id_evento ";

    private Map<String, Object> plan(ResultSet rs) throws SQLException {
        Map<String, Object> m = new LinkedHashMap<>();
        LocalDate f = fecha(rs, "fecha_limite");
        String est = rs.getString("estado");
        int total = rs.getInt("total"), hechas = rs.getInt("hechas");
        m.put("id", rs.getInt("id")); m.put("titulo", rs.getString("titulo")); m.put("descripcion", rs.getString("descripcion"));
        m.put("idEvento", entero(rs, "id_evento")); m.put("evento", rs.getString("evento"));
        m.put("fechaLimite", f); m.put("fechaTexto", f == null ? "" : Formato.fechaLarga(f));
        m.put("vencido", f != null && f.isBefore(hoy()) && "ACTIVO".equals(est));
        m.put("estado", est); m.put("estadoTexto", switch (est) { case "ACTIVO" -> "En curso"; case "TERMINADO" -> "Terminado"; default -> "Archivado"; });
        m.put("tono", switch (est) { case "ACTIVO" -> "info"; case "TERMINADO" -> "ok"; default -> "neutral"; });
        m.put("idResponsable", entero(rs, "id_responsable")); m.put("responsable", rs.getString("responsable"));
        m.put("total", total); m.put("hechas", hechas); m.put("pct", total == 0 ? 0 : hechas * 100 / total);
        return m;
    }

    /** Planes en curso (o todos), los que vencen antes primero. */
    public List<Map<String, Object>> planes(boolean todos) throws SQLException {
        List<Map<String, Object>> l = new ArrayList<>();
        try (Connection c = getConnection(); Statement st = c.createStatement(); ResultSet rs = st.executeQuery(PLAN_SQL +
                (todos ? "ORDER BY FIELD(p.estado,'ACTIVO','TERMINADO','ARCHIVADO'), p.fecha_creacion DESC" : "WHERE p.estado='ACTIVO' ORDER BY p.fecha_limite IS NULL, p.fecha_limite, p.id"))) {
            while (rs.next()) l.add(plan(rs));
        }
        return l;
    }

    public List<Map<String, Object>> planesDeEvento(int idEvento) throws SQLException {
        List<Map<String, Object>> l = new ArrayList<>();
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(PLAN_SQL + "WHERE p.id_evento=? ORDER BY p.id")) {
            ps.setInt(1, idEvento);
            try (ResultSet rs = ps.executeQuery()) { while (rs.next()) l.add(plan(rs)); }
        }
        return l;
    }

    public Map<String, Object> plan(int id) throws SQLException {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(PLAN_SQL + "WHERE p.id=?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) { return rs.next() ? plan(rs) : null; }
        }
    }

    public List<Map<String, Object>> tareas(int idPlan) throws SQLException {
        List<Map<String, Object>> l = new ArrayList<>();
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(
                "SELECT t.*, m.nombre AS responsable, h.nombre AS hecha_nombre FROM log_tarea t LEFT JOIN miembro m ON m.id_miembro=t.id_responsable " +
                "LEFT JOIN miembro h ON h.id_miembro=t.hecha_por WHERE t.id_plan=? ORDER BY t.hecha, t.orden, t.id")) {
            ps.setInt(1, idPlan);
            try (ResultSet rs = ps.executeQuery()) { while (rs.next()) l.add(tarea(rs)); }
        }
        return l;
    }

    private Map<String, Object> tarea(ResultSet rs) throws SQLException {
        Map<String, Object> m = new LinkedHashMap<>();
        LocalDate f = fecha(rs, "fecha_limite");
        boolean hecha = rs.getBoolean("hecha");
        m.put("id", rs.getInt("id")); m.put("idPlan", rs.getInt("id_plan")); m.put("texto", rs.getString("texto"));
        m.put("idResponsable", entero(rs, "id_responsable")); m.put("responsable", rs.getString("responsable"));
        m.put("fechaTexto", f == null ? "" : Formato.diaCorto(f) + " " + Formato.ddmm(f)); m.put("fechaInput", f == null ? "" : f.toString());
        m.put("vencida", !hecha && f != null && f.isBefore(hoy()));
        m.put("pronto", !hecha && f != null && !f.isBefore(hoy()) && !f.isAfter(hoy().plusDays(2)));
        m.put("hecha", hecha);
        LocalDateTime fh = fechaHora(rs, "fecha_hecha");
        m.put("hechaTexto", hecha ? "✓ " + (rs.getString("hecha_nombre") == null ? "" : rs.getString("hecha_nombre") + " · ") + Formato.ddmm(fh == null ? null : fh.toLocalDate()) : "");
        return m;
    }

    /** d: titulo, descripcion, idEvento, fechaLimite, idResponsable */
    public int crearPlan(Map<String, Object> d, boolean tareasTipicas, int yo) throws SQLException {
        try (Connection c = getConnection()) {
            int id;
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO log_plan (titulo, descripcion, id_evento, fecha_limite, id_responsable, creado_por) VALUES (?,?,?,?,?,?)",
                    Statement.RETURN_GENERATED_KEYS)) {
                llenarPlan(ps, d); ps.setInt(6, yo); ps.executeUpdate();
                try (ResultSet rs = ps.getGeneratedKeys()) { rs.next(); id = rs.getInt(1); }
            }
            if (tareasTipicas) {
                try (PreparedStatement ps = c.prepareStatement("INSERT INTO log_tarea (id_plan, texto, orden) VALUES (?,?,?)")) {
                    int i = 0;
                    for (String t : TAREAS_EVENTO) { ps.setInt(1, id); ps.setString(2, t); ps.setInt(3, ++i); ps.addBatch(); }
                    ps.executeBatch();
                }
            }
            return id;
        }
    }

    public void actualizarPlan(int id, Map<String, Object> d) throws SQLException {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(
                "UPDATE log_plan SET titulo=?, descripcion=?, id_evento=?, fecha_limite=?, id_responsable=? WHERE id=?")) {
            llenarPlan(ps, d); ps.setInt(6, id); ps.executeUpdate();
        }
    }

    private static void llenarPlan(PreparedStatement ps, Map<String, Object> d) throws SQLException {
        ps.setString(1, (String) d.get("titulo")); setTexto(ps, 2, (String) d.get("descripcion")); setEntero(ps, 3, (Integer) d.get("idEvento"));
        setFecha(ps, 4, (LocalDate) d.get("fechaLimite")); setEntero(ps, 5, (Integer) d.get("idResponsable"));
    }

    public void estadoPlan(int id, String estado) throws SQLException {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement("UPDATE log_plan SET estado=? WHERE id=?")) {
            ps.setString(1, estado); ps.setInt(2, id); ps.executeUpdate();
        }
    }

    public void eliminarPlan(int id) throws SQLException {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement("DELETE FROM log_plan WHERE id=?")) { ps.setInt(1, id); ps.executeUpdate(); }
    }

    public void agregarTarea(int idPlan, String texto, Integer idResponsable, LocalDate fecha) throws SQLException {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(
                "INSERT INTO log_tarea (id_plan, texto, id_responsable, fecha_limite, orden) SELECT ?,?,?,?, COALESCE(MAX(orden),0)+1 FROM log_tarea WHERE id_plan=?")) {
            ps.setInt(1, idPlan); ps.setString(2, texto); setEntero(ps, 3, idResponsable); setFecha(ps, 4, fecha); ps.setInt(5, idPlan); ps.executeUpdate();
        }
    }

    public void editarTarea(int id, String texto, Integer idResponsable, LocalDate fecha) throws SQLException {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement("UPDATE log_tarea SET texto=?, id_responsable=?, fecha_limite=? WHERE id=?")) {
            ps.setString(1, texto); setEntero(ps, 2, idResponsable); setFecha(ps, 3, fecha); ps.setInt(4, id); ps.executeUpdate();
        }
    }

    /** Marca (o desmarca) una tarea; devuelve el plan al que pertenece, o null si no existe. */
    public Integer marcarTarea(int id, boolean hecha, int yo) throws SQLException {
        try (Connection c = getConnection()) {
            Integer plan = null;
            try (PreparedStatement ps = c.prepareStatement("SELECT id_plan FROM log_tarea WHERE id=?")) {
                ps.setInt(1, id);
                try (ResultSet rs = ps.executeQuery()) { if (rs.next()) plan = rs.getInt(1); }
            }
            if (plan == null) return null;
            try (PreparedStatement ps = c.prepareStatement(hecha
                    ? "UPDATE log_tarea SET hecha=1, hecha_por=?, fecha_hecha=? WHERE id=?"
                    : "UPDATE log_tarea SET hecha=0, hecha_por=NULL, fecha_hecha=NULL WHERE id=?")) {
                if (hecha) { ps.setInt(1, yo); setFechaHora(ps, 2, LocalDateTime.now(Formato.ZONA)); ps.setInt(3, id); }
                else ps.setInt(1, id);
                ps.executeUpdate();
            }
            return plan;
        }
    }

    public Integer planDeTarea(int id) throws SQLException {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement("SELECT id_plan FROM log_tarea WHERE id=?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) { return rs.next() ? rs.getInt(1) : null; }
        }
    }

    public void eliminarTarea(int id) throws SQLException {
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement("DELETE FROM log_tarea WHERE id=?")) { ps.setInt(1, id); ps.executeUpdate(); }
    }

    /** Mis tareas sin hacer de planes en curso: las vencidas y las de los próximos "dias" días (o sin fecha si todas=true). */
    public List<Map<String, Object>> misTareas(int yo, int dias, boolean todas) throws SQLException {
        List<Map<String, Object>> l = new ArrayList<>();
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement(
                "SELECT t.*, m.nombre AS responsable, NULL AS hecha_nombre, p.titulo AS plan FROM log_tarea t JOIN log_plan p ON p.id=t.id_plan " +
                "LEFT JOIN miembro m ON m.id_miembro=t.id_responsable WHERE t.id_responsable=? AND t.hecha=0 AND p.estado='ACTIVO' " +
                (todas ? "" : "AND t.fecha_limite IS NOT NULL AND t.fecha_limite <= ? ") + "ORDER BY t.fecha_limite IS NULL, t.fecha_limite, t.id")) {
            ps.setInt(1, yo);
            if (!todas) setFecha(ps, 2, hoy().plusDays(dias));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) { Map<String, Object> m = tarea(rs); m.put("plan", rs.getString("plan")); l.add(m); }
            }
        }
        return l;
    }

    // ======================================================================
    // para Pendientes: eventos que el encargado tiene que cerrar
    // ======================================================================

    /** Eventos de los que soy encargado(a) que ya pasaron y siguen "planificados" o tienen cosas sin volver al casillero. */
    public List<Map<String, Object>> eventosPorCerrar(int yo) throws SQLException {
        List<Map<String, Object>> l = new ArrayList<>();
        try (Connection c = getConnection(); PreparedStatement ps = c.prepareStatement("SELECT * FROM (" + EV_SQL +
                "WHERE e.id_encargado=? AND e.fecha < ? AND e.estado<>'CANCELADO') z WHERE z.estado='PLANIFICADO' OR z.sin_volver > 0 ORDER BY z.fecha")) {
            ps.setInt(1, yo); setFecha(ps, 2, hoy());
            try (ResultSet rs = ps.executeQuery()) { while (rs.next()) l.add(evento(rs)); }
        }
        return l;
    }

    private static String recortar(String s, int max) { return s == null ? null : (s.length() > max ? s.substring(0, max) : s); }
}
