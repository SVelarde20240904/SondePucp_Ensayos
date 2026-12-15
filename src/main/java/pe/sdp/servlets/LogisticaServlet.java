package pe.sdp.servlets;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import pe.sdp.daos.CajaDao;
import pe.sdp.daos.LogisticaDao;
import pe.sdp.util.Formato;
import pe.sdp.util.Sesion;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.*;

/**
 * Módulo Logística.
 *  /logistica                resumen: quién tiene qué, "¿quién se lleva el parlante?", próximos eventos, planes y mis tareas
 *  /logistica/inventario     las cosas de SDP por categoría (?cat=, ?bajas=1)
 *  /logistica/item?id=       una cosa: datos, quién la tiene, historial
 *  /logistica/eventos        eventos de SDP (?todos=1)
 *  /logistica/evento?id=     un evento: lo que salió del casillero, gastos e ingresos (los aprueba Finanzas), planes
 *  /logistica/planes         planes de trabajo (?todos=1)
 *  /logistica/plan?id=       un plan con sus tareas (?evento= para crearlo desde un evento)
 *  /tengo                    (todos) las cosas de SDP que tengo y mis tareas de Logística
 * El directorio de contactos es el de RRPP (/rrpp/directorio), compartido con Logística.
 */
@WebServlet(urlPatterns = {"/logistica", "/logistica/*", "/tengo"})
public class LogisticaServlet extends BaseServlet {

    private static final String PERM = "GESTIONAR_LOGISTICA";
    private static final String MOD = "MODERAR_LOGISTICA";
    private final LogisticaDao dao = new LogisticaDao();

    private String ruta(HttpServletRequest req) {
        if ("/tengo".equals(req.getServletPath())) return "todos/tengo";
        return req.getPathInfo() == null ? "/" : req.getPathInfo();
    }

    private static LocalDate hoy() { return LocalDate.now(Formato.ZONA); }
    private static boolean en(List<String> l, String v) { return v != null && l.contains(v); }
    private static String recortar(String s, int max) { return s == null ? null : (s.length() > max ? s.substring(0, max) : s); }

    /** "S/ 12,50" → 12.50; null si no es un monto válido (0 < monto < 100000). */
    private BigDecimal plata(HttpServletRequest req, String nombre) {
        String v = texto(req, nombre);
        if (v == null) return null;
        try {
            BigDecimal b = new BigDecimal(v.replace("S/", "").replace(",", ".").trim()).setScale(2, RoundingMode.HALF_UP);
            return b.signum() < 0 || b.compareTo(new BigDecimal("100000")) >= 0 ? null : b;
        } catch (NumberFormatException e) { return null; }
    }

    private String link(HttpServletRequest req, String nombre) {
        String l = texto(req, nombre);
        return l != null && l.toLowerCase().matches("^https://\\S+$") ? recortar(l, 500) : null;
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        int yo = Sesion.idUsuario(req);
        try {
            String r = ruta(req);
            if ("todos/tengo".equals(r)) {
                req.setAttribute("items", dao.queTiene(yo));
                req.setAttribute("tareas", dao.misTareas(yo, 0, true));
                req.setAttribute("activos", dao.activos());
                req.setAttribute("yo", yo);
                vista(req, resp, "logistica/tengo");
                return;
            }
            if (!Sesion.requiere(req, resp, PERM)) return;
            req.setAttribute("puedeModerar", Sesion.tiene(req, MOD));
            req.setAttribute("puedeCaja", Sesion.tiene(req, "GESTIONAR_CAJA"));
            switch (r) {
                case "/" -> {
                    req.setAttribute("enManos", dao.enManos());
                    req.setAttribute("sePueden", dao.quePuedenLlevarse());
                    req.setAttribute("activos", dao.activos());
                    List<Map<String, Object>> ev = dao.eventos(false);
                    req.setAttribute("eventos", ev.size() > 4 ? ev.subList(0, 4) : ev);
                    List<Map<String, Object>> pl = dao.planes(false);
                    req.setAttribute("planes", pl.size() > 4 ? pl.subList(0, 4) : pl);
                    req.setAttribute("misTareas", dao.misTareas(yo, 7, false));
                    req.setAttribute("inv", dao.resumenInventario());
                    req.setAttribute("porAprobar", dao.cuantosPorAprobar());
                    vista(req, resp, "logistica/resumen");
                }
                case "/inventario" -> {
                    String cat = en(LogisticaDao.CATEGORIAS_ITEM, texto(req, "cat")) ? texto(req, "cat") : null;
                    boolean bajas = "1".equals(req.getParameter("bajas"));
                    req.setAttribute("items", dao.items(cat, bajas));
                    req.setAttribute("cat", cat);
                    req.setAttribute("bajas", bajas);
                    req.setAttribute("categorias", LogisticaDao.CATEGORIAS_ITEM);
                    req.setAttribute("inv", dao.resumenInventario());
                    vista(req, resp, "logistica/inventario");
                }
                case "/item" -> {
                    Integer id = entero(req, "id");
                    Map<String, Object> it = id == null ? null : dao.item(id);
                    if (it == null) { Sesion.error(req, "Esa cosa no está en el inventario."); ir(req, resp, "/logistica/inventario"); return; }
                    req.setAttribute("it", it);
                    req.setAttribute("historial", dao.historialItem(id));
                    req.setAttribute("categorias", LogisticaDao.CATEGORIAS_ITEM);
                    req.setAttribute("estados", LogisticaDao.ESTADOS_ITEM);
                    req.setAttribute("activos", dao.activos());
                    vista(req, resp, "logistica/item");
                }
                case "/eventos" -> {
                    boolean todos = "1".equals(req.getParameter("todos"));
                    req.setAttribute("eventos", dao.eventos(todos));
                    req.setAttribute("verTodos", todos);
                    req.setAttribute("tipos", LogisticaDao.TIPOS_EVENTO);
                    req.setAttribute("equipo", dao.activos());
                    req.setAttribute("hoy", hoy().toString());
                    req.setAttribute("yo", yo);
                    vista(req, resp, "logistica/eventos");
                }
                case "/evento" -> {
                    Integer id = entero(req, "id");
                    Map<String, Object> e = id == null ? null : dao.evento(id);
                    if (e == null) { Sesion.error(req, "Ese evento no existe."); ir(req, resp, "/logistica/eventos"); return; }
                    req.setAttribute("e", e);
                    req.setAttribute("cosas", dao.itemsEvento(id));
                    req.setAttribute("inventario", dao.items(null, false));
                    req.setAttribute("movs", dao.movsEvento(id));
                    req.setAttribute("caja", dao.cajaEvento(id));
                    req.setAttribute("planes", dao.planesDeEvento(id));
                    if (Sesion.tiene(req, "GESTIONAR_CAJA")) req.setAttribute("cajaSueltos", dao.cajaSinEvento((LocalDate) e.get("fecha")));
                    req.setAttribute("tipos", LogisticaDao.TIPOS_EVENTO);
                    req.setAttribute("estados", LogisticaDao.ESTADOS_EVENTO);
                    req.setAttribute("equipo", dao.activos());
                    req.setAttribute("catGasto", CajaDao.CATEGORIAS_GASTO);
                    req.setAttribute("catIngreso", CajaDao.CATEGORIAS_INGRESO);
                    req.setAttribute("hoy", hoy().toString());
                    req.setAttribute("yo", yo);
                    vista(req, resp, "logistica/evento");
                }
                case "/planes" -> {
                    boolean todos = "1".equals(req.getParameter("todos"));
                    req.setAttribute("planes", dao.planes(todos));
                    req.setAttribute("verTodos", todos);
                    req.setAttribute("eventosCortos", dao.eventosCortos());
                    req.setAttribute("equipo", dao.activos());
                    req.setAttribute("eventoPre", entero(req, "evento"));
                    req.setAttribute("yo", yo);
                    vista(req, resp, "logistica/planes");
                }
                case "/plan" -> {
                    Integer id = entero(req, "id");
                    Map<String, Object> p = id == null ? null : dao.plan(id);
                    if (p == null) { Sesion.error(req, "Ese plan no existe."); ir(req, resp, "/logistica/planes"); return; }
                    req.setAttribute("p", p);
                    req.setAttribute("tareas", dao.tareas(id));
                    req.setAttribute("eventosCortos", dao.eventosCortos());
                    req.setAttribute("equipo", dao.activos());
                    vista(req, resp, "logistica/plan");
                }
                default -> resp.sendError(404);
            }
        } catch (SQLException e) { fallo(req, resp, e); }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        int yo = Sesion.idUsuario(req);
        try {
            String r = ruta(req);
            if ("todos/tengo".equals(r)) { postTengo(req, resp, yo); return; }
            if (!Sesion.requiere(req, resp, PERM)) return;
            boolean mod = Sesion.tiene(req, MOD);
            switch (r) {
                case "/llevan" -> postLlevan(req, resp, yo);
                case "/inventario", "/item" -> postItem(req, resp, yo, mod);
                case "/eventos", "/evento" -> postEvento(req, resp, yo, mod);
                case "/planes", "/plan" -> postPlan(req, resp, yo, mod);
                default -> resp.sendError(404);
            }
        } catch (SQLException e) { fallo(req, resp, e); }
    }

    // ======================================================================
    // lo que tengo (cualquier miembro)
    // ======================================================================

    private void postTengo(HttpServletRequest req, HttpServletResponse resp, int yo) throws SQLException, IOException {
        String a = accion(req, "");
        if ("marcar".equals(a)) {
            Integer t = entero(req, "tarea");
            boolean mia = false;
            if (t != null) for (Map<String, Object> x : dao.misTareas(yo, 0, true)) if (t.equals(x.get("id"))) mia = true;
            if (mia) { dao.marcarTarea(t, true, yo); Sesion.ok(req, "¡Tarea hecha! ✓"); }
            else Sesion.error(req, "Esa tarea no es tuya (o ya estaba hecha).");
            ir(req, resp, "/tengo"); return;
        }
        Integer id = entero(req, "item");
        Map<String, Object> it = id == null ? null : dao.item(id);
        if (it == null || !Objects.equals(it.get("idCustodio"), yo)) { Sesion.error(req, "Eso ya no figura a tu nombre."); ir(req, resp, "/tengo"); return; }
        if ("devolver".equals(a)) {
            dao.devolver(id, recortar(texto(req, "nota"), 300), yo);
            Sesion.ok(req, "Listo: " + it.get("nombre") + " volvió a su lugar" + (it.get("ubicacion") == null ? "." : " (" + it.get("ubicacion") + ")."));
        } else if ("pasar".equals(a)) {
            Integer a2 = entero(req, "miembro");
            if (a2 == null || a2 == yo || !dao.esActivo(a2)) Sesion.error(req, "Elige a quién se lo pasaste.");
            else { dao.llevar(id, a2, "Se lo pasó " + Sesion.usuario(req).getNombre(), yo); Sesion.ok(req, "Anotado: ahora lo tiene otra persona."); }
        }
        ir(req, resp, "/tengo");
    }

    // ======================================================================
    // "¿quién se lleva el parlante?" (después del taller o ensayo)
    // ======================================================================

    private void postLlevan(HttpServletRequest req, HttpServletResponse resp, int yo) throws SQLException, IOException {
        Integer quien = entero(req, "miembro");
        String[] ids = req.getParameterValues("item");
        if (quien == null || !dao.esActivo(quien) || ids == null || ids.length == 0) {
            Sesion.error(req, "Marca qué se lleva y elige quién.");
        } else {
            int n = 0;
            for (String s : ids) {
                Integer id = Formato.entero(s);
                if (id != null && dao.item(id) != null) { dao.llevar(id, quien, recortar(texto(req, "nota"), 300), yo); n++; }
            }
            Sesion.ok(req, n == 1 ? "Anotado: le sale en Pendientes hasta que lo devuelva." : "Anotadas " + n + " cosas: le salen en Pendientes hasta que las devuelva.");
        }
        ir(req, resp, "/logistica");
    }

    // ======================================================================
    // inventario
    // ======================================================================

    private Map<String, Object> leerItem(HttpServletRequest req) {
        String nombre = recortar(texto(req, "nombre"), 100);
        String cat = texto(req, "categoria"), est = texto(req, "estado");
        Integer cant = entero(req, "cantidad");
        if (nombre == null || !en(LogisticaDao.CATEGORIAS_ITEM, cat)) { Sesion.error(req, "Ponle nombre y categoría."); return null; }
        if (cant == null || cant < 1 || cant > 9999) { Sesion.error(req, "La cantidad tiene que ser de 1 a 9999."); return null; }
        Map<String, Object> d = new HashMap<>();
        d.put("nombre", nombre); d.put("categoria", cat); d.put("cantidad", cant);
        d.put("ubicacion", recortar(texto(req, "ubicacion"), 100));
        d.put("estado", en(LogisticaDao.ESTADOS_ITEM, est) ? est : "BUENO");
        d.put("seLleva", check(req, "seLleva"));
        d.put("valor", plata(req, "valor"));
        d.put("notas", recortar(texto(req, "notas"), 500));
        return d;
    }

    private void postItem(HttpServletRequest req, HttpServletResponse resp, int yo, boolean mod) throws SQLException, IOException {
        String a = accion(req, "");
        if ("crear".equals(a)) {
            Map<String, Object> d = leerItem(req);
            if (d == null) { ir(req, resp, "/logistica/inventario"); return; }
            int id = dao.crearItem(d, yo);
            Sesion.ok(req, d.get("nombre") + " agregado al inventario.");
            ir(req, resp, "/logistica/inventario?cat=" + d.get("categoria") + "#i" + id); return;
        }
        Integer id = entero(req, "id");
        Map<String, Object> it = id == null ? null : dao.item(id);
        if (it == null) { Sesion.error(req, "Esa cosa no está en el inventario."); ir(req, resp, "/logistica/inventario"); return; }
        String volver = "lista".equals(req.getParameter("volver")) ? "/logistica/inventario#i" + id : "/logistica/item?id=" + id;
        switch (a) {
            case "guardar" -> {
                Map<String, Object> d = leerItem(req);
                if (d == null) { ir(req, resp, volver); return; }
                if ("DE_BAJA".equals(d.get("estado")) && !"DE_BAJA".equals(it.get("estado")) && !mod) { Sesion.error(req, "Solo el admin o moderador de Logística da de baja."); ir(req, resp, volver); return; }
                dao.actualizarItem(id, d, yo);
                Sesion.ok(req, "Guardado.");
            }
            case "llevar" -> {
                Integer quien = entero(req, "miembro");
                if (quien == null || !dao.esActivo(quien)) Sesion.error(req, "Elige quién se lo lleva.");
                else { dao.llevar(id, quien, recortar(texto(req, "nota"), 300), yo); Sesion.ok(req, "Anotado: le sale en Pendientes hasta que lo devuelva."); }
            }
            case "devolver" -> { dao.devolver(id, recortar(texto(req, "nota"), 300), yo); Sesion.ok(req, "Volvió a su lugar ✓"); }
            case "eliminar" -> {
                if (!mod) Sesion.error(req, "Solo el admin o moderador de Logística borra cosas del inventario (o dale de baja).");
                else { dao.eliminarItem(id); Sesion.ok(req, "Borrado del inventario."); ir(req, resp, "/logistica/inventario"); return; }
            }
            default -> { }
        }
        ir(req, resp, volver);
    }

    // ======================================================================
    // eventos
    // ======================================================================

    private Map<String, Object> leerEvento(HttpServletRequest req) throws SQLException {
        String nombre = recortar(texto(req, "nombre"), 120);
        LocalDate f = fecha(req, "fecha");
        if (nombre == null || f == null) { Sesion.error(req, "Ponle nombre y fecha al evento."); return null; }
        String tipo = texto(req, "tipo");
        Integer enc = entero(req, "encargado");
        if (enc != null && !dao.esActivo(enc)) enc = null;
        Map<String, Object> d = new HashMap<>();
        d.put("nombre", nombre); d.put("tipo", en(LogisticaDao.TIPOS_EVENTO, tipo) ? tipo : "OTRO"); d.put("fecha", f);
        d.put("hora", hora(req, "hora")); d.put("lugar", recortar(texto(req, "lugar"), 200));
        d.put("descripcion", recortar(texto(req, "descripcion"), 3000)); d.put("idEncargado", enc);
        d.put("presupuesto", plata(req, "presupuesto")); d.put("metaIngreso", plata(req, "metaIngreso"));
        return d;
    }

    private void postEvento(HttpServletRequest req, HttpServletResponse resp, int yo, boolean mod) throws SQLException, IOException {
        String a = accion(req, "");
        if ("crear".equals(a)) {
            Map<String, Object> d = leerEvento(req);
            if (d == null) { ir(req, resp, "/logistica/eventos"); return; }
            int id = dao.crearEvento(d, yo);
            int enlazados = dao.cajaEvento(id).size();
            if (check(req, "conPlan")) {
                Map<String, Object> pl = new HashMap<>();
                pl.put("titulo", recortar("Plan: " + d.get("nombre"), 120)); pl.put("idEvento", id);
                pl.put("fechaLimite", d.get("fecha")); pl.put("idResponsable", d.get("idEncargado"));
                dao.crearPlan(pl, true, yo);
            }
            Sesion.ok(req, "Evento creado." + (enlazados > 0 ? " Ya tenía " + enlazados + " movimiento" + (enlazados == 1 ? "" : "s") + " en la caja con ese nombre: quedaron enlazados." : "")
                    + (check(req, "conPlan") ? " También su plan de trabajo con las tareas típicas." : ""));
            ir(req, resp, "/logistica/evento?id=" + id); return;
        }
        Integer id = entero(req, "id");
        Map<String, Object> e = id == null ? null : dao.evento(id);
        if (e == null) { Sesion.error(req, "Ese evento no existe."); ir(req, resp, "/logistica/eventos"); return; }
        String volver = "/logistica/evento?id=" + id;
        switch (a) {
            case "guardar" -> {
                Map<String, Object> d = leerEvento(req);
                if (d != null) { dao.actualizarEvento(id, d); Sesion.ok(req, "Evento guardado."); }
            }
            case "estado" -> {
                String est = texto(req, "estado");
                if (!en(LogisticaDao.ESTADOS_EVENTO, est)) break;
                dao.estadoEvento(id, est);
                Sesion.ok(req, switch (est) {
                    case "REALIZADO" -> "¡Evento realizado! Ahora: devuelve lo que salió del casillero y registra gastos e ingresos para Finanzas.";
                    case "CANCELADO" -> "Evento cancelado.";
                    default -> "Evento planificado otra vez.";
                });
            }
            case "eliminar" -> {
                if (!mod) Sesion.error(req, "Solo el admin o moderador de Logística borra eventos (o cancélalo).");
                else { dao.eliminarEvento(id, yo); Sesion.ok(req, "Evento borrado. Lo que estaba en la caja se queda, sin evento."); ir(req, resp, "/logistica/eventos"); return; }
            }
            case "sacar" -> {
                Integer item = entero(req, "item"), cant = entero(req, "cantidad");
                Map<String, Object> it = item == null ? null : dao.item(item);
                if (it == null) Sesion.error(req, "Elige qué sale del casillero.");
                else {
                    int n = cant == null || cant < 1 ? 1 : Math.min(cant, (Integer) it.get("cantidad"));
                    dao.sacarParaEvento(id, item, n, recortar(texto(req, "nota"), 200), yo);
                    Sesion.ok(req, it.get("nombre") + " sale para el evento.");
                }
                volver += "#cosas";
            }
            case "volvio" -> { Integer item = entero(req, "item"); if (item != null) { dao.devolverDeEvento(id, item, yo); Sesion.ok(req, "Volvió al casillero ✓"); } volver += "#cosas"; }
            case "todoVolvio" -> {
                for (Map<String, Object> it : dao.itemsEvento(id)) if (!Boolean.TRUE.equals(it.get("devuelto"))) dao.devolverDeEvento(id, (Integer) it.get("id"), yo);
                Sesion.ok(req, "Todo volvió al casillero ✓"); volver += "#cosas";
            }
            case "quitarItem" -> { Integer item = entero(req, "item"); if (item != null) dao.quitarDeEvento(id, item); volver += "#cosas"; }
            case "mov" -> {
                String tipo = "INGRESO".equals(texto(req, "tipo")) ? "INGRESO" : "GASTO";
                LocalDate f = fecha(req, "fecha");
                String concepto = recortar(texto(req, "concepto"), 200), cat = texto(req, "categoria");
                BigDecimal monto = plata(req, "monto");
                List<String> cats = "INGRESO".equals(tipo) ? CajaDao.CATEGORIAS_INGRESO : CajaDao.CATEGORIAS_GASTO;
                if (f == null || concepto == null || monto == null || monto.signum() <= 0) Sesion.error(req, "Revisa la fecha, el concepto y el monto.");
                else {
                    dao.registrarMov(id, tipo, f, en(cats, cat) ? cat : "Eventos", concepto, monto, recortar(texto(req, "pagadoPor"), 80), link(req, "comprobante"), yo);
                    Sesion.ok(req, ("GASTO".equals(tipo) ? "Gasto" : "Ingreso") + " de S/ " + Formato.soles(monto) + " registrado. Le llega a Finanzas para aprobarlo y pasarlo a la caja.");
                }
                volver += "#plata";
            }
            case "borrarMov" -> {
                Integer m = entero(req, "mov");
                Map<String, Object> x = m == null ? null : dao.movEvento(m);
                if (x == null || !id.equals(x.get("idEvento"))) break;
                if ("APROBADO".equals(x.get("estado"))) Sesion.error(req, "Ya está en la caja: pídele a Finanzas que lo corrija.");
                else if (!mod && !Objects.equals(x.get("idRegistrador"), yo)) Sesion.error(req, "Solo quien lo registró (o un moderador) lo borra.");
                else { dao.borrarMov(m); Sesion.ok(req, "Borrado."); }
                volver += "#plata";
            }
            case "enlazar", "soltar" -> {
                if (!Sesion.tiene(req, "GESTIONAR_CAJA")) { Sesion.error(req, "Solo Finanzas enlaza movimientos de la caja."); break; }
                Integer k = entero(req, "caja");
                if (k != null) {
                    dao.enlazarCaja(k, "enlazar".equals(a) ? id : null);
                    Sesion.ok(req, "enlazar".equals(a) ? "Movimiento enlazado al evento." : "Movimiento soltado del evento (sigue en la caja).");
                }
                volver += "#plata";
            }
            default -> { }
        }
        ir(req, resp, volver);
    }

    // ======================================================================
    // planes de trabajo
    // ======================================================================

    private Map<String, Object> leerPlan(HttpServletRequest req) throws SQLException {
        String titulo = recortar(texto(req, "titulo"), 120);
        if (titulo == null) { Sesion.error(req, "Ponle un título al plan."); return null; }
        Integer resp = entero(req, "responsable"), ev = entero(req, "evento");
        if (resp != null && !dao.esActivo(resp)) resp = null;
        if (ev != null && dao.evento(ev) == null) ev = null;
        Map<String, Object> d = new HashMap<>();
        d.put("titulo", titulo); d.put("descripcion", recortar(texto(req, "descripcion"), 3000));
        d.put("idEvento", ev); d.put("fechaLimite", fecha(req, "fechaLimite")); d.put("idResponsable", resp);
        return d;
    }

    private void postPlan(HttpServletRequest req, HttpServletResponse resp, int yo, boolean mod) throws SQLException, IOException {
        String a = accion(req, "");
        if ("crear".equals(a)) {
            Map<String, Object> d = leerPlan(req);
            if (d == null) { ir(req, resp, "/logistica/planes"); return; }
            int id = dao.crearPlan(d, check(req, "tipicas"), yo);
            Sesion.ok(req, "Plan creado. Agrégale tareas con responsable y fecha: a cada uno le salen en Pendientes.");
            ir(req, resp, "/logistica/plan?id=" + id); return;
        }
        // las tareas se identifican por su propio id
        Integer id = entero(req, "id");
        if (id == null && entero(req, "tarea") != null) id = dao.planDeTarea(entero(req, "tarea"));
        Map<String, Object> p = id == null ? null : dao.plan(id);
        if (p == null) { Sesion.error(req, "Ese plan no existe."); ir(req, resp, "/logistica/planes"); return; }
        String volver = "/logistica/plan?id=" + id;
        switch (a) {
            case "guardar" -> { Map<String, Object> d = leerPlan(req); if (d != null) { dao.actualizarPlan(id, d); Sesion.ok(req, "Plan guardado."); } }
            case "estado" -> {
                String est = texto(req, "estado");
                if (en(List.of("ACTIVO", "TERMINADO", "ARCHIVADO"), est)) { dao.estadoPlan(id, est); Sesion.ok(req, "TERMINADO".equals(est) ? "¡Plan terminado! 🎉" : "Listo."); }
            }
            case "eliminar" -> {
                if (!mod) Sesion.error(req, "Solo el admin o moderador de Logística borra planes (o archívalo).");
                else { dao.eliminarPlan(id); Sesion.ok(req, "Plan borrado."); ir(req, resp, "/logistica/planes"); return; }
            }
            case "tarea" -> {
                String t = recortar(texto(req, "texto"), 200);
                Integer r = entero(req, "responsable");
                if (r != null && !dao.esActivo(r)) r = null;
                if (t == null) Sesion.error(req, "Escribe la tarea.");
                else { dao.agregarTarea(id, t, r, fecha(req, "fechaTarea")); Sesion.ok(req, "Tarea agregada" + (r == null ? "." : ": le sale en Pendientes a quien la tiene.")); }
            }
            case "editarTarea" -> {
                Integer t = entero(req, "tarea");
                String texto = recortar(texto(req, "texto"), 200);
                Integer r = entero(req, "responsable");
                if (r != null && !dao.esActivo(r)) r = null;
                if (t != null && texto != null) { dao.editarTarea(t, texto, r, fecha(req, "fechaTarea")); Sesion.ok(req, "Tarea guardada."); }
            }
            case "marcar", "desmarcar" -> { Integer t = entero(req, "tarea"); if (t != null) dao.marcarTarea(t, "marcar".equals(a), yo); }
            case "borrarTarea" -> { Integer t = entero(req, "tarea"); if (t != null) { dao.eliminarTarea(t); Sesion.ok(req, "Tarea borrada."); } }
            default -> { }
        }
        ir(req, resp, volver + (a.contains("arcar") || a.contains("Tarea") || "tarea".equals(a) ? "#tareas" : ""));
    }
}
