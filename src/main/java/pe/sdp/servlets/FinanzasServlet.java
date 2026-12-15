package pe.sdp.servlets;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.MultipartConfig;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.Part;
import pe.sdp.beans.Cuota;
import pe.sdp.beans.Miembro;
import pe.sdp.beans.PagoCuota;
import pe.sdp.daos.CuotaDao;
import pe.sdp.daos.MiembroDao;
import pe.sdp.util.Formato;
import pe.sdp.util.Sesion;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;

/**
 * Módulo Finanzas · cuotas.
 *  /mi-cuota                 cada miembro: sus cuotas, su deuda y subir la captura del Yape
 *  /finanzas                 resumen: capturas por confirmar, deudores y recordatorios
 *  /finanzas/matriz          miembros × meses
 *  /finanzas/mes?m=2026-11   un mes: marcar varios como pagados de una vez
 *  /finanzas/miembro?id=     cuenta de un miembro: pagar, exonerar, anular, desde qué mes paga
 *  /finanzas/voucher?id=     la captura (solo Finanzas o el dueño)
 */
@WebServlet(urlPatterns = {"/mi-cuota", "/finanzas", "/finanzas/*"})
@MultipartConfig(maxFileSize = 8 * 1024 * 1024, maxRequestSize = 9 * 1024 * 1024)
public class FinanzasServlet extends BaseServlet {

    private static final String PERM = "GESTIONAR_CUOTAS";
    // las capturas se procesan en memoria (el usuario de Tomcat no siempre puede escribir en /tmp)
    static { ImageIO.setUseCache(false); }
    private final CuotaDao dao = new CuotaDao();
    private final MiembroDao miembros = new MiembroDao();

    private String ruta(HttpServletRequest req) {
        if ("/mi-cuota".equals(req.getServletPath())) return "/mi-cuota";
        return req.getPathInfo() == null ? "/" : req.getPathInfo();
    }

    private static LocalDate hoy() { return LocalDate.now(Formato.ZONA); }

    /** Lo que muestra la tarjeta de Inicio: la cuota de este mes, la deuda y si hay algo en revisión. */
    public static void resumenCuota(HttpServletRequest req, int yo) throws SQLException {
        CuotaDao d = new CuotaDao();
        d.generar(false);
        List<Cuota> mias = d.deMiembro(yo);
        Cuota actual = null; BigDecimal deuda = BigDecimal.ZERO; int mesesDeuda = 0, enRevision = 0;
        YearMonth ym = YearMonth.from(hoy());
        for (Cuota c : mias) {
            if (c.getYm().equals(ym)) actual = c;
            if (c.isEnRevision()) enRevision++;
            else if (c.isVencida()) { deuda = deuda.add(c.getMontoHoy()); mesesDeuda++; }
        }
        req.setAttribute("cuotaActual", actual);
        req.setAttribute("cuotaDeuda", Formato.soles(deuda));
        req.setAttribute("hayDeuda", deuda.signum() > 0);
        req.setAttribute("cuotaMesesDeuda", mesesDeuda);
        req.setAttribute("cuotaEnRevision", enRevision);
        req.setAttribute("anualAbierto", Cuota.anualAbierto(hoy()) && d.anualPosible(yo, hoy().getYear()));
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        int yo = Sesion.idUsuario(req);
        try {
            String r = ruta(req);
            if ("/mi-cuota".equals(r)) { miCuota(req, resp, yo); return; }
            if ("/voucher".equals(r)) { voucher(req, resp, yo); return; }
            if (!Sesion.requiere(req, resp, PERM)) return;
            dao.generar(false);
            // "mis cobrados": solo los miembros que me tocan cobrar
            boolean mios = "1".equals(req.getParameter("mios"));
            req.setAttribute("mios", mios);
            switch (r) {
                case "/" -> {
                    YearMonth ym = YearMonth.from(hoy());
                    Map<Integer, List<Cuota>> deudas = new LinkedHashMap<>();
                    int pagaronMes = 0, totalMes = 0; BigDecimal deudaTotal = BigDecimal.ZERO;
                    for (Cuota c : dao.todas()) {
                        if (mios && !Objects.equals(c.getIdCobrador(), yo)) continue;
                        if (c.getYm().equals(ym) && !c.isExonerada()) { totalMes++; if (c.isPagada()) pagaronMes++; }
                        if (c.isVencida() && !c.isEnRevision()) { deudas.computeIfAbsent(c.getIdMiembro(), k -> new ArrayList<>()).add(c); deudaTotal = deudaTotal.add(c.getMontoHoy()); }
                    }
                    List<Map<String, Object>> deudores = new ArrayList<>();
                    for (List<Cuota> l : deudas.values()) deudores.add(deudor(l));
                    deudores.sort((x, y) -> ((BigDecimal) y.get("total")).compareTo((BigDecimal) x.get("total")));
                    List<PagoCuota> porConfirmar = dao.porConfirmar();
                    req.setAttribute("porConfirmar", porConfirmar);
                    req.setAttribute("deudores", deudores);
                    req.setAttribute("deudaTotal", Formato.soles(deudaTotal));
                    req.setAttribute("mesTexto", Cuota.mesTexto(ym));
                    req.setAttribute("mesClave", ym.toString());
                    req.setAttribute("pagaronMes", pagaronMes);
                    req.setAttribute("totalMes", totalMes);
                    req.setAttribute("recaudadoMes", Formato.soles(dao.recaudadoEn(ym)));
                    req.setAttribute("recordatorioGeneral", recordatorioGeneral(ym));
                    req.setAttribute("tengoCobrados", dao.todas().stream().anyMatch(c -> Objects.equals(c.getIdCobrador(), yo)));
                    vista(req, resp, "finanzas/resumen");
                }
                case "/matriz" -> {
                    List<YearMonth> meses = dao.meses();
                    Map<Integer, Map<String, Cuota>> filas = new LinkedHashMap<>();
                    Map<Integer, String> nombres = new LinkedHashMap<>(), cobradorDe = new HashMap<>();
                    Map<Integer, BigDecimal> deudaDe = new HashMap<>();
                    for (Cuota c : dao.todas()) {
                        if (mios && !Objects.equals(c.getIdCobrador(), yo)) continue;
                        filas.computeIfAbsent(c.getIdMiembro(), k -> new HashMap<>()).put(c.getClave(), c);
                        nombres.put(c.getIdMiembro(), c.getNombre() + (c.isMiembroActivo() ? "" : " (inactivo)"));
                        if (c.getCobrador() != null) cobradorDe.put(c.getIdMiembro(), c.getCobrador().split(" ")[0]);
                        if (c.isVencida() && !c.isEnRevision()) deudaDe.merge(c.getIdMiembro(), c.getMontoHoy(), BigDecimal::add);
                    }
                    Map<Integer, String> deudaTxt = new HashMap<>();
                    deudaDe.forEach((k, v) -> { if (v.signum() > 0) deudaTxt.put(k, Formato.soles(v)); });
                    List<String> claves = new ArrayList<>(); List<String> titulos = new ArrayList<>();
                    for (YearMonth ym : meses) { claves.add(ym.toString()); titulos.add(Cuota.mesCorto(ym)); }
                    req.setAttribute("claves", claves);
                    req.setAttribute("titulos", titulos);
                    req.setAttribute("filas", filas);
                    req.setAttribute("nombres", nombres);
                    req.setAttribute("cobradorDe", cobradorDe);
                    req.setAttribute("deudaDe", deudaTxt);
                    vista(req, resp, "finanzas/matriz");
                }
                case "/mes" -> {
                    YearMonth ym = mesPedido(req);
                    List<YearMonth> meses = dao.meses();
                    List<Cuota> cuotas = new ArrayList<>();
                    for (Cuota c : dao.delMes(ym)) if (!mios || Objects.equals(c.getIdCobrador(), yo)) cuotas.add(c);
                    req.setAttribute("ym", ym.toString());
                    req.setAttribute("mesTexto", Cuota.mesTexto(ym));
                    req.setAttribute("meses", meses.stream().map(YearMonth::toString).toList());
                    req.setAttribute("mesesTexto", meses.stream().map(Cuota::mesTexto).toList());
                    req.setAttribute("cuotas", cuotas);
                    req.setAttribute("hoy", hoy().toString());
                    vista(req, resp, "finanzas/mes");
                }
                case "/miembro" -> {
                    Integer id = entero(req, "id");
                    Miembro m = id == null ? null : miembros.obtener(id);
                    if (m == null) { Sesion.error(req, "No encontré a ese miembro."); ir(req, resp, "/finanzas"); return; }
                    List<Cuota> cuotas = dao.deMiembro(id);
                    req.setAttribute("m", m);
                    req.setAttribute("cuotas", cuotas);
                    req.setAttribute("deuda", deudor(cuotas.stream().filter(c -> c.isVencida() && !c.isEnRevision()).toList()));
                    YearMonth desde = dao.desdeDe(id);
                    req.setAttribute("desde", desde.toString());
                    req.setAttribute("desdeTexto", Cuota.mesTexto(desde));
                    req.setAttribute("desdeManual", dao.desdeManual(id));
                    req.setAttribute("cobradores", dao.cobradores());
                    req.setAttribute("idCobrador", dao.cobradorDe(id));
                    req.setAttribute("anualAbierto", Cuota.anualAbierto(hoy()) && dao.anualPosible(id, hoy().getYear()));
                    req.setAttribute("anio", hoy().getYear());
                    req.setAttribute("hoy", hoy().toString());
                    vista(req, resp, "finanzas/miembro");
                }
                case "/caja" -> caja(req, resp);
                default -> resp.sendError(404);
            }
        } catch (SQLException e) { fallo(req, resp, e); }
    }

    /** Caja: saldo, evolución mes a mes, gastos por categoría y proyecto, cuotas al día y deuda por encargado. */
    private void caja(HttpServletRequest req, HttpServletResponse resp) throws SQLException, ServletException, IOException {
        pe.sdp.daos.CajaDao caja = new pe.sdp.daos.CajaDao();
        pe.sdp.daos.ConfigDao cfg = new pe.sdp.daos.ConfigDao();
        BigDecimal inicial = new BigDecimal(cfg.valor("caja.saldo_inicial", "0"));
        LocalDate desde = LocalDate.parse(cfg.valor("caja.desde", "2026-01-01"));
        List<Map<String, Object>> movs = caja.movimientos(null);
        Map<YearMonth, BigDecimal> cuotasWeb = caja.cuotasWebPorMes();
        // por mes: ingresos, gastos y saldo al cierre
        YearMonth primero = YearMonth.from(desde), ultimo = YearMonth.from(hoy());
        Map<YearMonth, BigDecimal[]> mes = new TreeMap<>();
        for (YearMonth ym = primero; !ym.isAfter(ultimo); ym = ym.plusMonths(1)) mes.put(ym, new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
        Map<String, BigDecimal> porCategoria = new TreeMap<>(), proyIn = new TreeMap<>(), proyOut = new TreeMap<>();
        Map<String, Integer> eventoDe = new HashMap<>();
        BigDecimal ingresos = BigDecimal.ZERO, gastos = BigDecimal.ZERO;
        for (Map<String, Object> m : movs) {
            LocalDate f = (LocalDate) m.get("fecha");
            BigDecimal monto = (BigDecimal) m.get("monto");
            boolean in = "INGRESO".equals(m.get("tipo"));
            if (f.isBefore(desde)) continue;
            BigDecimal[] x = mes.computeIfAbsent(YearMonth.from(f), k -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
            if (in) { x[0] = x[0].add(monto); ingresos = ingresos.add(monto); }
            else { x[1] = x[1].add(monto); gastos = gastos.add(monto); porCategoria.merge((String) m.get("categoria"), monto, BigDecimal::add); }
            String p = (String) m.get("proyecto");
            if (p != null) (in ? proyIn : proyOut).merge(p, monto, BigDecimal::add);
            if (p != null && m.get("idEvento") != null) eventoDe.put(p, (Integer) m.get("idEvento"));
        }
        for (Map.Entry<YearMonth, BigDecimal> e : cuotasWeb.entrySet()) {
            mes.computeIfAbsent(e.getKey(), k -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO})[0] =
                    mes.get(e.getKey())[0].add(e.getValue());
            ingresos = ingresos.add(e.getValue());
        }
        BigDecimal saldo = inicial;
        StringBuilder js = new StringBuilder("{\"meses\":[");
        boolean primeraFila = true;
        List<Map<String, String>> tablaMeses = new ArrayList<>();
        for (Map.Entry<YearMonth, BigDecimal[]> e : mes.entrySet()) {
            saldo = saldo.add(e.getValue()[0]).subtract(e.getValue()[1]);
            js.append(primeraFila ? "" : ",").append("{\"mes\":\"").append(Cuota.mesCorto(e.getKey())).append("\",\"in\":").append(e.getValue()[0])
              .append(",\"out\":").append(e.getValue()[1]).append(",\"saldo\":").append(saldo).append("}");
            primeraFila = false;
            tablaMeses.add(Map.of("mes", Cuota.mesTexto(e.getKey()), "in", Formato.soles(e.getValue()[0]), "out", Formato.soles(e.getValue()[1]), "saldo", Formato.soles(saldo)));
        }
        js.append("],\"categorias\":[");
        List<Map.Entry<String, BigDecimal>> cats = new ArrayList<>(porCategoria.entrySet());
        cats.sort((a, b) -> b.getValue().compareTo(a.getValue()));
        for (int i = 0; i < cats.size(); i++) js.append(i == 0 ? "" : ",").append("{\"k\":\"").append(jsTexto(cats.get(i).getKey())).append("\",\"v\":").append(cats.get(i).getValue()).append("}");
        js.append("],\"alDia\":[");
        List<Object[]> ad = caja.alDiaPorMes();
        for (int i = 0; i < ad.size(); i++) {
            Object[] a = ad.get(i);
            js.append(i == 0 ? "" : ",").append("{\"mes\":\"").append(Cuota.mesCorto((YearMonth) a[0])).append("\",\"ok\":").append(a[1]).append(",\"total\":").append(a[2]).append("}");
        }
        // deuda por encargado de cobro · recaudado vs esperado por mes · morosidad (cuántos meses debe cada activo)
        List<Cuota> todas = dao.todas();
        Map<String, BigDecimal> porCobrador = new TreeMap<>();
        Map<YearMonth, BigDecimal[]> recaudo = new TreeMap<>();
        Map<Integer, Integer> mesesDebe = new HashMap<>();
        Set<Integer> activos = new HashSet<>();
        BigDecimal porCobrar = BigDecimal.ZERO;
        YearMonth hoyYm = YearMonth.from(hoy());
        for (Cuota c : todas) {
            if (c.isMiembroActivo()) activos.add(c.getIdMiembro());
            if (c.isVencida() && !c.isEnRevision() && c.isMiembroActivo()) {
                porCobrador.merge(c.getCobrador() == null ? "Sin encargado" : c.getCobrador().split(" ")[0], c.getMontoHoy(), BigDecimal::add);
                mesesDebe.merge(c.getIdMiembro(), 1, Integer::sum);
                porCobrar = porCobrar.add(c.getMontoHoy());
            }
            if (c.isExonerada() || c.getYm().isAfter(hoyYm)) continue;
            // esperado: la cuota base del mes (o el monto fijo que vino del Excel, o 5.50 si es parte del pago anual)
            BigDecimal base = c.getMontoFijo() != null ? c.getMontoFijo() : c.isPagoAnual() ? Cuota.ANUAL_MES : Cuota.MONTO;
            BigDecimal cobrado = c.isPagada() ? (c.getMontoPagado() != null ? c.getMontoPagado() : base) : c.getAbonado();
            BigDecimal[] r = recaudo.computeIfAbsent(c.getYm(), k -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
            r[0] = r[0].add(base); r[1] = r[1].add(cobrado);
        }
        js.append("],\"recaudo\":[");
        boolean pr = true;
        for (Map.Entry<YearMonth, BigDecimal[]> e : recaudo.entrySet()) {
            js.append(pr ? "" : ",").append("{\"mes\":\"").append(Cuota.mesCorto(e.getKey())).append("\",\"esperado\":").append(e.getValue()[0])
              .append(",\"recaudado\":").append(e.getValue()[1]).append("}");
            pr = false;
        }
        int[] tramos = new int[4];   // al día · 1 mes · 2 meses · 3 o más
        for (Integer id : activos) tramos[Math.min(3, mesesDebe.getOrDefault(id, 0))]++;
        js.append("],\"morosidad\":[{\"k\":\"Al día\",\"v\":").append(tramos[0]).append("},{\"k\":\"Debe 1 mes\",\"v\":").append(tramos[1])
          .append("},{\"k\":\"Debe 2 meses\",\"v\":").append(tramos[2]).append("},{\"k\":\"Debe 3 o más\",\"v\":").append(tramos[3]).append("}");
        int morosos = tramos[1] + tramos[2] + tramos[3];
        req.setAttribute("morosos", morosos);
        req.setAttribute("activosCuota", activos.size());
        req.setAttribute("pctMorosidad", activos.isEmpty() ? 0 : Math.round(100.0 * morosos / activos.size()));
        req.setAttribute("porCobrar", Formato.soles(porCobrar));
        BigDecimal esp = BigDecimal.ZERO, rec = BigDecimal.ZERO;
        for (BigDecimal[] r : recaudo.values()) { esp = esp.add(r[0]); rec = rec.add(r[1]); }
        req.setAttribute("pctRecaudo", esp.signum() == 0 ? 0 : rec.multiply(BigDecimal.valueOf(100)).divide(esp, 0, java.math.RoundingMode.HALF_UP));
        List<Map.Entry<String, BigDecimal>> cobs = new ArrayList<>(porCobrador.entrySet());
        cobs.removeIf(e -> e.getValue().signum() <= 0);
        cobs.sort((a, b) -> b.getValue().compareTo(a.getValue()));
        js.append("],\"cobradores\":[");
        for (int i = 0; i < cobs.size(); i++) js.append(i == 0 ? "" : ",").append("{\"k\":\"").append(jsTexto(cobs.get(i).getKey())).append("\",\"v\":").append(cobs.get(i).getValue()).append("}");
        js.append("]}");
        // proyectos: neto (ingresos - gastos)
        Set<String> nombresProy = new TreeSet<>(proyIn.keySet()); nombresProy.addAll(proyOut.keySet());
        List<Map<String, String>> proyectos = new ArrayList<>();
        for (String p : nombresProy) {
            BigDecimal a = proyIn.getOrDefault(p, BigDecimal.ZERO), b = proyOut.getOrDefault(p, BigDecimal.ZERO);
            Map<String, String> pm = new HashMap<>(Map.of("nombre", p, "in", Formato.soles(a), "out", Formato.soles(b), "neto", Formato.soles(a.subtract(b)), "negativo", String.valueOf(a.subtract(b).signum() < 0)));
            if (eventoDe.containsKey(p)) pm.put("idEvento", String.valueOf(eventoDe.get(p)));
            proyectos.add(pm);
        }
        YearMonth ym = YearMonth.from(hoy());
        BigDecimal[] actual = mes.getOrDefault(ym, new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
        req.setAttribute("saldo", Formato.soles(saldo));
        req.setAttribute("saldoInicial", Formato.soles(inicial));
        req.setAttribute("desdeTexto", Formato.fechaLarga(desde));
        req.setAttribute("ingresos", Formato.soles(ingresos));
        req.setAttribute("gastos", Formato.soles(gastos));
        req.setAttribute("netoMes", Formato.soles(actual[0].subtract(actual[1]).abs()));
        req.setAttribute("netoMesNegativo", actual[0].subtract(actual[1]).signum() < 0);
        req.setAttribute("mesTexto", Cuota.mesTexto(ym));
        req.setAttribute("movimientos", movs);
        pe.sdp.daos.LogisticaDao logistica = new pe.sdp.daos.LogisticaDao();
        req.setAttribute("porAprobarEv", logistica.porAprobar());
        req.setAttribute("eventosCortos", logistica.eventosCortos());
        req.setAttribute("tablaMeses", tablaMeses);
        req.setAttribute("proyectos", proyectos);
        req.setAttribute("proyectosUsados", caja.proyectos());
        req.setAttribute("catGasto", pe.sdp.daos.CajaDao.CATEGORIAS_GASTO);
        req.setAttribute("catIngreso", pe.sdp.daos.CajaDao.CATEGORIAS_INGRESO);
        req.setAttribute("cuotasWebDesde", Cuota.mesTexto(Cuota.INICIO).toLowerCase());
        req.setAttribute("datosGraficas", js.toString());
        req.setAttribute("hoy", hoy().toString());
        vista(req, resp, "finanzas/caja");
    }

    private static String jsTexto(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("<", "\\u003c").replace(">", "\\u003e").replace("&", "\\u0026")
                .replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t").replace("\u2028", "\\u2028").replace("\u2029", "\\u2029");
    }

    private YearMonth mesPedido(HttpServletRequest req) {
        try { String m = req.getParameter("m"); if (m != null) return YearMonth.parse(m); } catch (Exception ignored) { }
        return YearMonth.from(hoy());
    }

    private void miCuota(HttpServletRequest req, HttpServletResponse resp, int yo) throws SQLException, ServletException, IOException {
        dao.generar(false);
        List<Cuota> cuotas = dao.deMiembro(yo);
        List<Cuota> porPagar = new ArrayList<>();
        for (Cuota c : cuotas) if (c.isPendiente() && !c.isEnRevision()) porPagar.add(c);
        Collections.reverse(porPagar);   // la más vieja primero
        req.setAttribute("cuotas", cuotas);
        req.setAttribute("porPagar", porPagar);
        req.setAttribute("rechazos", dao.rechazosRecientes(yo));
        req.setAttribute("desdeTexto", Cuota.mesTexto(dao.desdeDe(yo)));
        req.setAttribute("anualAbierto", Cuota.anualAbierto(hoy()) && dao.anualPosible(yo, hoy().getYear()));
        req.setAttribute("anio", hoy().getYear());
        // cuánto debo hoy y cuánto subirá si espero (cada cuota sube el 1 y el 8 del mes siguiente)
        LocalDate h = hoy();
        BigDecimal deuda = BigDecimal.ZERO;
        TreeSet<LocalDate> cambios = new TreeSet<>();
        for (Cuota c : porPagar) {
            deuda = deuda.add(c.falta(h));
            if (c.getMontoFijo() == null)
                for (LocalDate d : List.of(c.getYm().plusMonths(1).atDay(1), c.getYm().plusMonths(1).atDay(8))) if (d.isAfter(h)) cambios.add(d);
        }
        List<String[]> sube = new ArrayList<>();
        for (LocalDate d : cambios) {
            if (sube.size() == 2) break;
            BigDecimal t = BigDecimal.ZERO;
            for (Cuota c : porPagar) t = t.add(c.falta(d));
            if (t.compareTo(deuda) > 0) sube.add(new String[]{Formato.diaMes(d), Formato.soles(t)});
        }
        req.setAttribute("deudaTexto", Formato.soles(deuda));
        req.setAttribute("debeAlgo", deuda.signum() > 0);
        req.setAttribute("deudaDesde", porPagar.isEmpty() ? "" : porPagar.get(0).getMesTexto().toLowerCase());
        req.setAttribute("sube", sube);
        // lo que pagué este año
        BigDecimal pagadoAnio = BigDecimal.ZERO; int mesesAnio = 0, aTiempo = 0, conFecha = 0;
        for (Cuota c : cuotas) if (c.getAnio() == h.getYear() && c.isPagada()) {
            mesesAnio++;
            if (c.getMontoPagado() != null) pagadoAnio = pagadoAnio.add(c.getMontoPagado());
            if (c.getPagoFecha() != null) { conFecha++; if (!c.getPagoFecha().toLocalDate().isAfter(c.getVence())) aTiempo++; }
        }
        req.setAttribute("pagadoAnio", Formato.soles(pagadoAnio));
        req.setAttribute("mesesAnio", mesesAnio);
        req.setAttribute("aTiempo", conFecha == 0 ? null : aTiempo);   // lo que vino del Excel no tiene fecha de pago
        req.setAttribute("pagos", dao.pagosDe(yo));
        // mi encargado de cobro, con su WhatsApp
        Integer idCob = dao.cobradorDe(yo);
        Miembro cob = idCob == null ? null : miembros.obtener(idCob);
        if (cob != null) {
            req.setAttribute("cobrador", cob.getNombre());
            String cel = cob.getCelular() == null ? "" : cob.getCelular().replaceAll("\\D", "");
            if (cel.length() == 9) cel = "51" + cel;
            String msg = "Hola " + cob.getNombre().split(" ")[0] + "! Te escribo por mi cuota de SDP 🙌";
            if (cel.length() >= 11) req.setAttribute("cobradorWa", "https://wa.me/" + cel + "?text=" + URLEncoder.encode(msg, StandardCharsets.UTF_8).replace("+", "%20"));
        }
        vista(req, resp, "finanzas/mi-cuota");
    }

    private void voucher(HttpServletRequest req, HttpServletResponse resp, int yo) throws SQLException, IOException {
        Integer id = entero(req, "id");
        Object[] v = id == null ? null : dao.voucher(id);
        if (v == null || v[1] == null || ((int) v[0] != yo && !Sesion.tiene(req, PERM))) { resp.sendError(404); return; }
        byte[] img = (byte[]) v[1];
        resp.setContentType("image/jpeg");
        resp.setHeader("Cache-Control", "private, max-age=3600");
        resp.setContentLength(img.length);
        resp.getOutputStream().write(img);
    }

    /** {id, nombre, meses, total (BigDecimal), totalTexto, mensaje, whatsapp, cobrador} de alguien que debe. */
    private static Map<String, Object> deudor(List<Cuota> l) {
        Map<String, Object> d = new HashMap<>();
        if (l.isEmpty()) { d.put("total", BigDecimal.ZERO); d.put("totalTexto", "0"); d.put("meses", ""); return d; }
        Cuota primera = l.get(0);
        BigDecimal total = BigDecimal.ZERO; StringBuilder meses = new StringBuilder();
        List<Cuota> orden = new ArrayList<>(l); orden.sort(Comparator.comparing(Cuota::getYm));
        for (Cuota c : orden) {
            total = total.add(c.getMontoHoy());
            meses.append(meses.length() == 0 ? "" : ", ").append(c.getMesTexto().toLowerCase()).append(" (S/ ").append(c.getMontoTexto()).append(")");
        }
        String nombre = primera.getNombre().split(" ")[0];
        String msg = "Hola " + nombre + "! Te escribo de Finanzas de SDP 💃🏻 Tienes pendiente la cuota de " + meses + ": en total S/ " + Formato.soles(total) + ". "
                + "Puedes yapear y subir tu captura en la web, en \"Mi cuota\". ¡Gracias!";
        d.put("id", primera.getIdMiembro());
        d.put("nombre", primera.getNombre());
        d.put("cobrador", primera.getCobrador() == null ? "" : primera.getCobrador().split(" ")[0]);
        d.put("meses", meses.toString());
        d.put("nMeses", orden.size());
        d.put("total", total);
        d.put("totalTexto", Formato.soles(total));
        d.put("mensaje", msg);
        String cel = primera.getCelular() == null ? "" : primera.getCelular().replaceAll("\\D", "");
        if (cel.length() == 9) cel = "51" + cel;
        d.put("whatsapp", cel.length() >= 11 ? "https://wa.me/" + cel + "?text=" + URLEncoder.encode(msg, StandardCharsets.UTF_8).replace("+", "%20") : null);
        return d;
    }

    private static String recordatorioGeneral(YearMonth ym) {
        String sig = Cuota.mesTexto(ym.plusMonths(1)).toLowerCase().split(" ")[0];
        return "📢 Recordatorio de Finanzas: la cuota de " + Cuota.mesTexto(ym).toLowerCase() + " es de S/ " + Formato.soles(Cuota.MONTO)
                + " hasta el " + Formato.diaMes(ym.atEndOfMonth()) + ". Desde el 1 de " + sig + " sube a S/ " + Formato.soles(Cuota.TARDE)
                + " y desde el 8 de " + sig + " a S/ " + Formato.soles(Cuota.RECARGO) + ". "
                + "Yapea y sube tu captura en la web, en \"Mi cuota\". ¡Gracias! 💃🏻";
    }

    // ===================== POST =====================

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        int yo = Sesion.idUsuario(req);
        try {
            String r = ruta(req);
            if ("/mi-cuota".equals(r)) { postMiCuota(req, resp, yo); return; }
            if (!Sesion.requiere(req, resp, PERM)) return;
            switch (r) {
                case "/caja" -> {
                    if (!Sesion.requiere(req, resp, "GESTIONAR_CAJA")) return;
                    pe.sdp.daos.CajaDao caja = new pe.sdp.daos.CajaDao();
                    String acc = accion(req, "");
                    if ("aprobarEv".equals(acc) || "rechazarEv".equals(acc)) {
                        pe.sdp.daos.LogisticaDao logistica = new pe.sdp.daos.LogisticaDao();
                        Integer idEv = entero(req, "idEvMov");
                        if (idEv != null && "aprobarEv".equals(acc)) {
                            if (logistica.aprobar(idEv, yo)) Sesion.ok(req, "Aprobado: ya está en la caja, enlazado a su evento.");
                            else Sesion.error(req, "Ese movimiento ya no estaba por aprobar.");
                        } else if (idEv != null) {
                            String nota = texto(req, "nota");
                            if (nota == null) Sesion.error(req, "Escribe por qué lo rechazas: Logística lo va a ver.");
                            else { logistica.rechazar(idEv, nota.length() > 200 ? nota.substring(0, 200) : nota, yo); Sesion.ok(req, "Rechazado. Logística verá el motivo en el evento."); }
                        }
                        ir(req, resp, "/finanzas/caja#por-aprobar");
                        return;
                    }
                    if ("eliminar".equals(acc)) {
                        Integer id = entero(req, "idMov");
                        if (id != null) { caja.eliminar(id); Sesion.ok(req, "Movimiento eliminado."); }
                    } else {
                        String tipo = "INGRESO".equals(req.getParameter("tipo")) ? "INGRESO" : "GASTO";
                        LocalDate f = fecha(req, "fecha");
                        String cat = texto(req, "categoria"), concepto = texto(req, "concepto"), proyecto = texto(req, "proyecto");
                        BigDecimal monto = null;
                        try { String m = texto(req, "monto"); if (m != null) monto = new BigDecimal(m.replace(",", ".").replace("S/", "").trim()); } catch (NumberFormatException ignored) { }
                        if (f == null || concepto == null || monto == null || monto.signum() <= 0 || monto.compareTo(new BigDecimal("100000")) >= 0)
                            Sesion.error(req, "Revisa la fecha, el concepto y el monto.");
                        else {
                            if (cat == null) cat = "Otros";
                            // si es de un evento de Logística, queda enlazado y el proyecto lleva el nombre del evento
                            Integer idEvento = entero(req, "evento");
                            Map<String, Object> ev = idEvento == null ? null : new pe.sdp.daos.LogisticaDao().evento(idEvento);
                            if (ev != null) proyecto = (String) ev.get("nombre"); else idEvento = null;
                            caja.agregar(f, tipo, cat.length() > 40 ? cat.substring(0, 40) : cat, concepto.length() > 200 ? concepto.substring(0, 200) : concepto,
                                    monto.setScale(2, java.math.RoundingMode.HALF_UP), proyecto == null ? null : (proyecto.length() > 80 ? proyecto.substring(0, 80) : proyecto), idEvento, yo);
                            Sesion.ok(req, ("INGRESO".equals(tipo) ? "Ingreso" : "Gasto") + " de S/ " + Formato.soles(monto) + " registrado.");
                        }
                    }
                    ir(req, resp, "/finanzas/caja");
                }
                case "/" -> {
                    Integer idPago = entero(req, "idPago");
                    if (idPago != null && "confirmar".equals(accion(req, ""))) { dao.confirmar(idPago, yo); Sesion.ok(req, "Pago confirmado."); }
                    else if (idPago != null && "rechazar".equals(accion(req, ""))) {
                        String motivo = texto(req, "motivo");
                        if (motivo == null) { Sesion.error(req, "Escribe por qué rechazas la captura: el miembro lo va a ver."); }
                        else { dao.rechazar(idPago, motivo.length() > 200 ? motivo.substring(0, 200) : motivo, yo); Sesion.ok(req, "Captura rechazada. El miembro verá el motivo en \"Mi cuota\"."); }
                    }
                    ir(req, resp, "/finanzas");
                }
                case "/mes" -> {
                    YearMonth ym = mesPedido(req);
                    Map<Integer, List<Integer>> porMiembro = new LinkedHashMap<>();
                    String[] ids = req.getParameterValues("cuota");
                    if (ids != null) for (String s : ids) {
                        Integer idCuota = Formato.entero(s); if (idCuota == null) continue;
                        Cuota c = dao.obtener(idCuota);
                        if (c != null && c.isPendiente()) porMiembro.computeIfAbsent(c.getIdMiembro(), k -> new ArrayList<>()).add(idCuota);
                    }
                    LocalDate f = fechaPago(req);
                    int n = 0;
                    for (Map.Entry<Integer, List<Integer>> e : porMiembro.entrySet()) n += dao.registrarManual(e.getKey(), e.getValue(), f, medio(req), null, null, yo);
                    if (n == 0) Sesion.error(req, "No marcaste a nadie.");
                    else Sesion.ok(req, n == 1 ? "Se registró 1 pago." : "Se registraron " + n + " pagos.");
                    ir(req, resp, "/finanzas/mes?m=" + ym);
                }
                case "/miembro" -> {
                    Integer id = entero(req, "id");
                    if (id == null) { ir(req, resp, "/finanzas"); return; }
                    String volver = "/finanzas/miembro?id=" + id;
                    switch (accion(req, "")) {
                        case "pagar" -> {
                            List<Integer> ids = new ArrayList<>();
                            String[] vs = req.getParameterValues("cuota");
                            if (vs != null) for (String s : vs) { Integer x = Formato.entero(s); if (x != null) ids.add(x); }
                            BigDecimal monto = null;
                            String mt = texto(req, "monto");
                            if (mt != null) try { monto = new BigDecimal(mt.replace(",", ".")); if (monto.signum() <= 0) monto = null; } catch (NumberFormatException ignored) { }
                            int n = ids.isEmpty() ? 0 : dao.registrarManual(id, ids, fechaPago(req), medio(req), monto, null, yo);
                            if (n == 0) Sesion.error(req, "Marca qué meses pagó.");
                            else Sesion.ok(req, monto == null ? "Pago registrado (" + n + (n == 1 ? " mes)." : " meses).")
                                    : "Se registró el pago de S/ " + Formato.soles(monto) + ". Si no alcanzó para todo, lo que falta queda como deuda.");
                        }
                        case "anual" -> {
                            if (!Cuota.anualAbierto(hoy())) Sesion.error(req, "El pago anual solo se registra en enero.");
                            else if (dao.registrarManual(id, List.of(), fechaPago(req), medio(req), null, hoy().getYear(), yo) == 0)
                                Sesion.error(req, "Ya tiene meses de este año pagados: registra los meses que faltan uno por uno.");
                            else Sesion.ok(req, "Pago anual registrado: S/ " + Formato.soles(Cuota.ANUAL) + " por los 12 meses de " + hoy().getYear() + ".");
                        }
                        case "exonerar" -> {
                            if (!Sesion.requiere(req, resp, "EXONERAR_CUOTAS")) return;
                            String nota = texto(req, "nota");
                            if (nota == null) Sesion.error(req, "Escribe el motivo de la exoneración.");
                            else { dao.exonerar(entero(req, "idCuota"), nota.length() > 200 ? nota.substring(0, 200) : nota, yo); Sesion.ok(req, "Cuota exonerada."); }
                        }
                        case "anular" -> {
                            if (!Sesion.requiere(req, resp, "EXONERAR_CUOTAS")) return;
                            dao.anular(entero(req, "idCuota"), yo); Sesion.ok(req, "La cuota volvió a pendiente.");
                        }
                        case "desde" -> {
                            String m = texto(req, "desde");
                            LocalDate d = null;
                            try { if (m != null) d = YearMonth.parse(m).atDay(1); } catch (Exception ignored) { }
                            dao.cambiarDesde(id, d);
                            Sesion.ok(req, d == null ? "Vuelve a la regla: paga desde el mes siguiente a su ingreso." : "Ahora paga desde " + Cuota.mesTexto(YearMonth.from(d)).toLowerCase() + ".");
                        }
                        case "cobrador" -> {
                            dao.cambiarCobrador(id, entero(req, "idCobrador"));
                            Sesion.ok(req, "Encargado de cobro actualizado.");
                        }
                        default -> { }
                    }
                    ir(req, resp, volver);
                }
                default -> resp.sendError(404);
            }
        } catch (SQLException e) { fallo(req, resp, e); }
    }

    private LocalDate fechaPago(HttpServletRequest req) {
        LocalDate f = fecha(req, "fecha");
        return f == null || f.isAfter(hoy()) ? hoy() : f;
    }

    private static String medio(HttpServletRequest req) {
        String m = req.getParameter("medio");
        return List.of("YAPE", "EFECTIVO", "OTRO").contains(m) ? m : "YAPE";
    }

    private void postMiCuota(HttpServletRequest req, HttpServletResponse resp, int yo) throws SQLException, IOException, ServletException {
        boolean anual = "1".equals(req.getParameter("anual"));
        List<Integer> ids = new ArrayList<>();
        String[] vs = req.getParameterValues("cuota");
        if (vs != null) for (String s : vs) { Integer x = Formato.entero(s); if (x != null) ids.add(x); }
        if (anual && !Cuota.anualAbierto(hoy())) { Sesion.error(req, "El pago anual solo se abre en enero."); ir(req, resp, "/mi-cuota"); return; }
        if (!anual && ids.isEmpty()) { Sesion.error(req, "Marca qué mes(es) estás pagando."); ir(req, resp, "/mi-cuota"); return; }
        Part foto;
        try { foto = req.getPart("voucher"); } catch (IllegalStateException e) { Sesion.error(req, "La imagen es muy pesada (máximo 8 MB)."); ir(req, resp, "/mi-cuota"); return; }
        if (foto == null || foto.getSize() == 0) { Sesion.error(req, "Sube la captura de tu Yape."); ir(req, resp, "/mi-cuota"); return; }
        byte[] img;
        try (InputStream in = foto.getInputStream()) { img = comprimir(in.readAllBytes()); }
        if (img == null) { Sesion.error(req, "No pude leer la imagen. Sube una captura en JPG o PNG."); ir(req, resp, "/mi-cuota"); return; }
        if (img == DEMASIADO_GRANDE) { Sesion.error(req, "Esa imagen es demasiado grande. Sube una captura normal de tu celular."); ir(req, resp, "/mi-cuota"); return; }
        if (img == OCUPADO) { Sesion.error(req, "Hay varias capturas subiéndose a la vez. Vuelve a intentarlo en un momento."); ir(req, resp, "/mi-cuota"); return; }
        int n = dao.reportar(yo, ids, img, null, anual ? hoy().getYear() : null);
        if (n == 0) Sesion.error(req, anual ? "Ya tienes meses de este año pagados: paga los que faltan mes a mes." : "Esas cuotas ya estaban pagadas o en revisión.");
        else Sesion.ok(req, "¡Listo! Tu captura quedó en revisión. Cuando Finanzas la confirme, tu cuota sale como pagada.");
        ir(req, resp, "/mi-cuota");
    }

    // Límites de la captura: una captura de celular tiene ~1080 × 2400 px. Más que esto no es una captura
    // (y una imagen chica en MB pero gigante en píxeles podría dejar al servidor sin memoria).
    static final int MAX_LADO = 10_000;
    static final long MAX_PIXELES = 40_000_000L;
    static final byte[] DEMASIADO_GRANDE = new byte[0], OCUPADO = new byte[0];
    /** Máximo 2 capturas procesándose a la vez: si suben varias juntas, las demás esperan un momento. */
    private static final java.util.concurrent.Semaphore PROCESANDO = new java.util.concurrent.Semaphore(2);

    /**
     * Lee la captura (solo JPG o PNG), la achica a máx. 1400 px y la guarda como JPG liviano.
     * Primero mira el tamaño en la cabecera (sin abrir la imagen) y la abre ya reducida.
     * Devuelve null si no es JPG/PNG, DEMASIADO_GRANDE u OCUPADO en esos casos.
     */
    static byte[] comprimir(byte[] original) {
        boolean turno = false;
        try {
            turno = PROCESANDO.tryAcquire(20, java.util.concurrent.TimeUnit.SECONDS);
            if (!turno) return OCUPADO;
            BufferedImage src;
            try (javax.imageio.stream.ImageInputStream iis = ImageIO.createImageInputStream(new ByteArrayInputStream(original))) {
                if (iis == null) return null;
                Iterator<javax.imageio.ImageReader> lectores = ImageIO.getImageReaders(iis);
                if (!lectores.hasNext()) return null;
                javax.imageio.ImageReader lector = lectores.next();
                try {
                    String formato = lector.getFormatName().toLowerCase(Locale.ROOT);
                    if (!formato.equals("jpeg") && !formato.equals("jpg") && !formato.equals("png")) return null;
                    lector.setInput(iis, true, true);
                    int ancho = lector.getWidth(0), alto = lector.getHeight(0);
                    if (ancho <= 0 || alto <= 0) return null;
                    if (ancho > MAX_LADO || alto > MAX_LADO || (long) ancho * alto > MAX_PIXELES) return DEMASIADO_GRANDE;
                    int salto = Math.max(1, Math.max(ancho, alto) / 1400);     // se lee 1 de cada "salto" píxeles
                    javax.imageio.ImageReadParam prm = lector.getDefaultReadParam();
                    prm.setSourceSubsampling(salto, salto, 0, 0);
                    src = lector.read(0, prm);
                } finally { lector.dispose(); }
            }
            if (src == null) return null;
            double k = Math.min(1.0, 1400.0 / Math.max(src.getWidth(), src.getHeight()));
            int w = Math.max(1, (int) Math.round(src.getWidth() * k)), h = Math.max(1, (int) Math.round(src.getHeight() * k));
            BufferedImage dst = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = dst.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setColor(java.awt.Color.WHITE); g.fillRect(0, 0, w, h);
            g.drawImage(src, 0, 0, w, h, null); g.dispose();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageWriter wr = ImageIO.getImageWritersByFormatName("jpg").next();
            ImageWriteParam p = wr.getDefaultWriteParam();
            p.setCompressionMode(ImageWriteParam.MODE_EXPLICIT); p.setCompressionQuality(0.82f);
            try (ImageOutputStream ios = ImageIO.createImageOutputStream(out)) { wr.setOutput(ios); wr.write(null, new IIOImage(dst, null, null), p); }
            wr.dispose();
            return out.toByteArray();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return OCUPADO;
        } catch (Exception | LinkageError e) {
            java.util.logging.Logger.getLogger("SDP").warning("SDP · no se pudo leer la captura: " + e);
            return null;
        } finally {
            if (turno) PROCESANDO.release();
        }
    }
}
