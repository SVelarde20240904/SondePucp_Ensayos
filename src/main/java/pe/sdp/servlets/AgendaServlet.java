package pe.sdp.servlets;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import pe.sdp.daos.AgendaDao;
import pe.sdp.daos.RrppDao;
import pe.sdp.util.Formato;
import pe.sdp.util.Mapas;
import pe.sdp.util.Sesion;

import java.io.IOException;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;

/**
 * RRPP fase 2: agenda de casino de Lima y mapa.
 *  /agenda?semana=       (todos) la semana: eventos de Lima + lo de SDP, con cruces, y su mapa. RRPP agrega y edita eventos.
 *  /agenda/evento?id=    (RRPP) crear / editar un evento
 *  /agenda/mapa          (RRPP) mapa con las ruedas y academias del directorio + los eventos de la semana
 */
@WebServlet(urlPatterns = {"/agenda", "/agenda/*"})
public class AgendaServlet extends BaseServlet {

    private static final String PERM = "GESTIONAR_RRPP";
    private static final String MOD = "MODERAR_RRPP";
    private final AgendaDao dao = new AgendaDao();

    private static LocalDate hoy() { return LocalDate.now(Formato.ZONA); }
    private static String recortar(String s, int max) { return s == null ? null : (s.length() > max ? s.substring(0, max) : s); }
    private String ruta(HttpServletRequest req) { return req.getPathInfo() == null ? "/" : req.getPathInfo(); }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        try {
            boolean rrpp = Sesion.tiene(req, PERM);
            req.setAttribute("esRrpp", rrpp);
            req.setAttribute("puedeModerar", Sesion.tiene(req, MOD));
            switch (ruta(req)) {
                case "/" -> semana(req, resp, rrpp);
                case "/evento" -> {
                    if (!Sesion.requiere(req, resp, PERM)) return;
                    Integer id = entero(req, "id");
                    Map<String, Object> e;
                    if (id == null) {
                        e = new HashMap<>();
                        e.put("tipo", "FIJO".equals(texto(req, "tipo")) ? "FIJO" : "UNICO");
                        e.put("nuevo", true);
                        LocalDate f = fecha(req, "fecha");
                        e.put("fechaIso", f == null ? "" : f.toString());
                    } else {
                        e = dao.evento(id);
                        if (e == null) { Sesion.error(req, "Ese evento no existe."); ir(req, resp, "/agenda"); return; }
                    }
                    req.setAttribute("e", e);
                    req.setAttribute("dias", AgendaDao.DIAS);
                    req.setAttribute("contactos", new RrppDao().ruedas());
                    vista(req, resp, "rrpp/evento");
                }
                case "/mapa" -> {
                    if (!Sesion.requiere(req, resp, PERM)) return;
                    List<Map<String, Object>> cont = dao.contactosMapa();
                    LocalDate l = AgendaDao.lunes(hoy());
                    List<Map<String, Object>> sem = dao.ocurrencias(l, l.plusDays(6));
                    int ubicados = 0, conLinkSinUbicar = 0;
                    for (Map<String, Object> c : cont) {
                        if (Boolean.TRUE.equals(c.get("ubicado"))) ubicados++;
                        else if (c.get("linkMapa") != null) conLinkSinUbicar++;
                    }
                    req.setAttribute("contactos", cont);
                    req.setAttribute("ubicados", ubicados);
                    req.setAttribute("conLinkSinUbicar", conLinkSinUbicar);
                    req.setAttribute("datosMapa", json(cont, sem, true));
                    vista(req, resp, "rrpp/mapa");
                }
                default -> resp.sendError(404);
            }
        } catch (SQLException e) { fallo(req, resp, e); }
    }

    private void semana(HttpServletRequest req, HttpServletResponse resp, boolean rrpp) throws SQLException, ServletException, IOException {
        LocalDate lunes = AgendaDao.lunes(hoy());
        LocalDate pedida = fecha(req, "semana");
        if (pedida != null && Math.abs(pedida.toEpochDay() - lunes.toEpochDay()) < 400) lunes = AgendaDao.lunes(pedida);
        List<Map<String, Object>> oc = dao.ocurrencias(lunes, lunes.plusDays(6));
        // agrupar por día (los 7, aunque estén vacíos)
        List<Map<String, Object>> dias = new ArrayList<>();
        int cruces = 0, deLima = 0;
        for (int i = 0; i < 7; i++) {
            LocalDate d = lunes.plusDays(i);
            List<Map<String, Object>> del = new ArrayList<>();
            for (Map<String, Object> o : oc) if (d.equals(o.get("fecha"))) del.add(o);
            Map<String, Object> x = new LinkedHashMap<>();
            x.put("fecha", d.toString());
            x.put("nombre", AgendaDao.DIAS[d.getDayOfWeek().getValue()]);
            x.put("numero", Formato.ddmm(d));
            x.put("hoy", d.equals(hoy()));
            x.put("pasado", d.isBefore(hoy()));
            x.put("eventos", del);
            dias.add(x);
        }
        for (Map<String, Object> o : oc) {
            if (Boolean.TRUE.equals(o.get("sdp"))) continue;
            deLima++;
            if (Boolean.TRUE.equals(o.get("cruce"))) cruces++;
        }
        req.setAttribute("dias", dias);
        req.setAttribute("deLima", deLima);
        req.setAttribute("cruces", cruces);
        req.setAttribute("semanaTexto", Formato.diaMes(lunes) + " al " + Formato.diaMes(lunes.plusDays(6)));
        req.setAttribute("esEstaSemana", lunes.equals(AgendaDao.lunes(hoy())));
        req.setAttribute("anterior", lunes.minusWeeks(1).toString());
        req.setAttribute("siguiente", lunes.plusWeeks(1).toString());
        req.setAttribute("datosMapa", json(Collections.emptyList(), oc, false));
        if (rrpp) req.setAttribute("eventos", dao.eventos("1".equals(req.getParameter("inactivos"))));
        vista(req, resp, "rrpp/agenda");
    }

    // ---------------------------------------------------------------- JSON para el mapa

    private static String js(Object v) {
        if (v == null) return "null";
        if (v instanceof Number || v instanceof Boolean) return v.toString();
        StringBuilder sb = new StringBuilder("\"");
        for (char ch : v.toString().toCharArray()) {
            switch (ch) {
                case '"' -> sb.append("\\\""); case '\\' -> sb.append("\\\\"); case '\n' -> sb.append("\\n"); case '\r' -> { }
                case '<' -> sb.append("\\u003c"); case '>' -> sb.append("\\u003e"); case '&' -> sb.append("\\u0026");
                default -> { if (ch < 0x20) sb.append(String.format("\\u%04x", (int) ch)); else sb.append(ch); }
            }
        }
        return sb.append('"').toString();
    }

    /** {pucp:[lat,lng], contactos:[…], eventos:[…]} — solo lo que tiene coordenadas. Los eventos de SDP se juntan en un solo punto. */
    private static String json(List<Map<String, Object>> contactos, List<Map<String, Object>> eventos, boolean conContactos) {
        StringBuilder sb = new StringBuilder("{\"pucp\":[").append(AgendaDao.PUCP[0]).append(',').append(AgendaDao.PUCP[1]).append("],\"contactos\":[");
        boolean primero = true;
        if (conContactos) for (Map<String, Object> c : contactos) {
            if (!Boolean.TRUE.equals(c.get("ubicado"))) continue;
            sb.append(primero ? "" : ",").append("{\"id\":").append(c.get("id")).append(",\"nombre\":").append(js(c.get("nombre")))
              .append(",\"cat\":").append(js(c.get("categoria"))).append(",\"catTexto\":").append(js(c.get("categoriaTexto")))
              .append(",\"lugar\":").append(js(c.get("ubicacion"))).append(",\"horario\":").append(js(c.get("horario")))
              .append(",\"lat\":").append(c.get("lat")).append(",\"lng\":").append(c.get("lng")).append('}');
            primero = false;
        }
        sb.append("],\"eventos\":[");
        primero = true;
        for (Map<String, Object> e : eventos) {
            if (e.get("lat") == null || e.get("lng") == null) continue;
            LocalDate f = (LocalDate) e.get("fecha");
            sb.append(primero ? "" : ",").append("{\"nombre\":").append(js(e.get("nombre"))).append(",\"sdp\":").append(e.get("sdp"))
              .append(",\"dia\":").append(js(Formato.diaCorto(f) + " " + Formato.ddmm(f))).append(",\"horario\":").append(js(e.get("horario")))
              .append(",\"lugar\":").append(js(e.get("lugar"))).append(",\"cruce\":").append(e.get("cruce"))
              .append(",\"lat\":").append(e.get("lat")).append(",\"lng\":").append(e.get("lng")).append('}');
            primero = false;
        }
        return sb.append("]}").toString();
    }

    // ======================================================================

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        int yo = Sesion.idUsuario(req);
        try {
            if (!Sesion.requiere(req, resp, PERM)) return;
            boolean mod = Sesion.tiene(req, MOD);
            switch (ruta(req)) {
                case "/evento" -> postEvento(req, resp, yo, mod);
                case "/mapa" -> {
                    if ("ubicar".equals(accion(req, ""))) {
                        int[] r = dao.ubicarFaltantes();
                        if (r[0] + r[1] == 0) Sesion.ok(req, "No había contactos por ubicar.");
                        else Sesion.ok(req, r[0] + " ubicado(s) en el mapa." + (r[1] > 0 ? " " + r[1] + " no se pudieron: abre su ficha y pega el link largo o las coordenadas." : ""));
                    }
                    ir(req, resp, "/agenda/mapa");
                }
                default -> resp.sendError(404);
            }
        } catch (SQLException e) { fallo(req, resp, e); }
    }

    /** Formulario del evento. Devuelve null (y deja el error) si algo no cuadra. */
    private Map<String, Object> leer(HttpServletRequest req) throws SQLException {
        Map<String, Object> d = new HashMap<>();
        String nombre = texto(req, "nombre");
        if (nombre == null) { Sesion.error(req, "Ponle un nombre (ej. «Rueda del Parque Kennedy»)."); return null; }
        d.put("nombre", recortar(nombre, 120));
        String tipo = "FIJO".equals(texto(req, "tipo")) ? "FIJO" : "UNICO";
        d.put("tipo", tipo);
        if ("FIJO".equals(tipo)) {
            Integer dia = entero(req, "diaSemana");
            if (dia == null || dia < 1 || dia > 7) { Sesion.error(req, "Elige qué día de la semana se repite."); return null; }
            Integer sem = entero(req, "semanaMes");
            d.put("diaSemana", dia); d.put("semanaMes", sem == null || sem < 1 || sem > 5 ? null : sem); d.put("fecha", null);
        } else {
            LocalDate f = fecha(req, "fecha");
            if (f == null) { Sesion.error(req, "Pon la fecha del evento."); return null; }
            d.put("fecha", f); d.put("diaSemana", null); d.put("semanaMes", null);
        }
        LocalTime hi = hora(req, "horaInicio"), hf = hora(req, "horaFin");
        if (hi != null && hf != null && !hf.isAfter(hi) && !hf.equals(LocalTime.MIDNIGHT)) hf = null;   // fin antes del inicio: se ignora
        d.put("horaInicio", hi); d.put("horaFin", hf);
        d.put("lugar", recortar(texto(req, "lugar"), 200));
        String lm = texto(req, "linkMapa");
        if (lm != null && lm.matches("^\\s*-?\\d{1,3}\\.\\d+\\s*,\\s*-?\\d{1,3}\\.\\d+\\s*$")) lm = "https://www.google.com/maps?q=" + lm.replaceAll("\\s", "");
        String link = ComunicaServlet.link(lm);
        if (link == null) { Sesion.error(req, "El link de Google Maps tiene que empezar con https:// (o pega las coordenadas, ej. -12.0697, -77.0798)."); return null; }
        d.put("linkMapa", link.isEmpty() ? null : link);
        Integer cont = entero(req, "idContacto");
        d.put("idContacto", cont);
        double[] xy = Mapas.coordenadas(link.isEmpty() ? null : link);
        if (xy == null && cont != null) {
            // sin link propio: se usa la ubicación de la rueda del directorio
            for (Map<String, Object> c : dao.contactosMapa())
                if (cont.equals(c.get("id")) && Boolean.TRUE.equals(c.get("ubicado")))
                    xy = new double[]{((BigDecimal) c.get("lat")).doubleValue(), ((BigDecimal) c.get("lng")).doubleValue()};
        }
        d.put("coords", xy);
        d.put("organizador", recortar(texto(req, "organizador"), 120));
        d.put("costo", recortar(texto(req, "costo"), 80));
        String info = ComunicaServlet.link(texto(req, "linkInfo"));
        if (info == null) { Sesion.error(req, "El link de info (Instagram, Facebook…) tiene que empezar con https://"); return null; }
        d.put("linkInfo", info.isEmpty() ? null : info);
        d.put("notas", recortar(texto(req, "notas"), 500));
        return d;
    }

    private void postEvento(HttpServletRequest req, HttpServletResponse resp, int yo, boolean mod) throws SQLException, IOException {
        String a = accion(req, "guardar");
        Integer id = entero(req, "id");
        if ("crear".equals(a)) {
            Map<String, Object> d = leer(req);
            if (d == null) { ir(req, resp, "/agenda/evento?tipo=" + ("FIJO".equals(texto(req, "tipo")) ? "FIJO" : "UNICO")); return; }
            int nuevo = dao.crear(d, yo);
            Sesion.ok(req, "Evento agregado a la agenda." + avisoMapa(d));
            ir(req, resp, "/agenda/evento?id=" + nuevo); return;
        }
        Map<String, Object> e = id == null ? null : dao.evento(id);
        if (e == null) { Sesion.error(req, "Ese evento no existe."); ir(req, resp, "/agenda"); return; }
        switch (a) {
            case "guardar" -> { Map<String, Object> d = leer(req); if (d != null) { dao.actualizar(id, d); Sesion.ok(req, "Cambios guardados." + avisoMapa(d)); } }
            case "desactivar", "activar" -> {
                dao.activar(id, "activar".equals(a));
                Sesion.ok(req, "activar".equals(a) ? "El evento vuelve a salir en la agenda." : "Evento oculto de la agenda (se puede reactivar).");
            }
            case "eliminar" -> {
                if (!mod) Sesion.error(req, "Solo el admin o moderador de RRPP borra eventos. Puedes ocultarlo.");
                else { dao.eliminar(id); Sesion.ok(req, "Evento eliminado."); ir(req, resp, "/agenda"); return; }
            }
            default -> { }
        }
        ir(req, resp, "/agenda/evento?id=" + id);
    }

    private static String avisoMapa(Map<String, Object> d) {
        if (d.get("coords") != null) return " Sale en el mapa 📍";
        if (d.get("linkMapa") != null) return " Ojo: no pude ubicarlo en el mapa con ese link (pega el link largo de Google Maps o las coordenadas).";
        return "";
    }
}
