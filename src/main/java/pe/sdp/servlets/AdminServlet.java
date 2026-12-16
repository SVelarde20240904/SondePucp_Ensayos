package pe.sdp.servlets;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import pe.sdp.beans.Figura;
import pe.sdp.beans.Miembro;
import pe.sdp.daos.*;
import pe.sdp.util.Formato;
import pe.sdp.util.Password;
import pe.sdp.util.Sesion;

import java.io.IOException;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Sección ADMINISTRACIÓN:
 *  /admin/miembros[/nuevo|/editar]   alta, edición, inactivar, reactivar, eliminar (alta por error)
 *  /admin/figuras[/nueva|/editar]    alta, edición, desactivar, reactivar, eliminar (sin uso), reglas de conteo
 *  /admin/responsabilidades          asignar, marcar cumplido, justificar
 *  /admin/historico                  búsqueda + corrección de colores
 *  /admin/roles                      matriz de permisos y personas con rol
 */
@WebServlet(urlPatterns = {"/admin/*"})
public class AdminServlet extends BaseServlet {

    private final MiembroDao miembros = new MiembroDao();
    private final FiguraDao figuras = new FiguraDao();
    private final EvaluacionDao evaluaciones = new EvaluacionDao();
    private final EncargoDao encargos = new EncargoDao();
    private final RolDao roles = new RolDao();

    /** Unidades PUCP para el desplegable de facultad (Mi perfil y formulario del admin). */
    public static final List<String> FACULTADES = List.of("Estudios Generales Ciencias", "Estudios Generales Letras",
            "Arquitectura y Urbanismo", "Arte y Diseño", "Artes Escénicas", "Ciencias Contables", "Ciencias e Ingeniería",
            "Ciencias Sociales", "Ciencias y Artes de la Comunicación", "Derecho", "Educación", "Gestión y Alta Dirección",
            "Letras y Ciencias Humanas", "Psicología", "Posgrado", "Egresado(a)");

    private String ruta(HttpServletRequest req) { return req.getPathInfo() == null ? "/" : req.getPathInfo(); }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        try {
            switch (ruta(req)) {
                case "/miembros" -> {
                    if (!Sesion.requiere(req, resp, "GESTIONAR_MIEMBROS")) return;
                    String filtro = texto(req, "filtro") == null ? "TODOS" : texto(req, "filtro");
                    Integer team = entero(req, "team");
                    req.setAttribute("filtro", filtro);
                    req.setAttribute("q", texto(req, "q"));
                    req.setAttribute("team", team);
                    req.setAttribute("teams", miembros.teams());
                    List<Miembro> lista = miembros.listar("NIUS".equals(filtro) || "OLDS".equals(filtro) ? "TODOS" : filtro, texto(req, "q"), team);
                    if ("NIUS".equals(filtro) || "OLDS".equals(filtro)) lista.removeIf(x -> x.isNiu() != "NIUS".equals(filtro) || !x.isActivo());
                    req.setAttribute("lista", lista);
                    req.setAttribute("ultimaConvocatoria", Miembro.getUltimaConvocatoria().toString());
                    int nius = 0;
                    for (Miembro x : miembros.listar("TODOS", null, null)) if (x.isNiu() && x.isActivo()) nius++;
                    req.setAttribute("nius", nius);
                    req.setAttribute("activos", miembros.contarActivos());
                    vista(req, resp, "admin/miembros");
                }
                case "/miembros/activar" -> {
                    if (!Sesion.requiere(req, resp, "GESTIONAR_MIEMBROS")) return;
                    List<Miembro> pendientes = new ArrayList<>();
                    for (Miembro x : miembros.listar("TODOS", null)) if (!x.isCuentaActivada() || x.isDebeCambiarPassword()) pendientes.add(x);
                    req.setAttribute("pendientes", pendientes);
                    req.setAttribute("enlace", enlaceLogin(req));
                    vista(req, resp, "admin/miembros-activar");
                }
                case "/miembros/nuevo", "/miembros/editar" -> {
                    if (!Sesion.requiere(req, resp, "GESTIONAR_MIEMBROS")) return;
                    Miembro m;
                    if (entero(req, "id") != null) m = miembros.obtener(entero(req, "id"));
                    else { m = new Miembro(); m.setFrecuencia("REGULAR"); m.setFechaIngreso(LocalDate.now()); m.setEstado("ACTIVO"); }
                    req.setAttribute("m", m);
                    req.setAttribute("soloOwner", m != null && m.getIdMiembro() != 0 && m.getIdMiembro() != Sesion.idUsuario(req)
                            && !Sesion.tiene(req, "ASIGNAR_ROLES") && miembros.esOwner(m.getIdMiembro()));
                    datosFormulario(req);
                    req.setAttribute("passwordTemporal", Formato.passwordTemporal());
                    vista(req, resp, "admin/miembro-form");
                }
                case "/figuras" -> {
                    if (!Sesion.requiere(req, resp, "GESTIONAR_FIGURAS")) return;
                    req.setAttribute("porNivel", figuras.activasPorNivel());
                    req.setAttribute("inactivas", figuras.listarInactivas());
                    req.setAttribute("reglas", figuras.reglas());
                    req.setAttribute("total", figuras.listarActivas().size());
                    vista(req, resp, "admin/figuras");
                }
                case "/figuras/nueva", "/figuras/editar" -> {
                    if (!Sesion.requiere(req, resp, "GESTIONAR_FIGURAS")) return;
                    Figura f = entero(req, "id") != null ? figuras.obtener(entero(req, "id")) : null;
                    req.setAttribute("f", f);
                    List<Figura> todas = figuras.listarActivas();
                    req.setAttribute("todas", todas);
                    if (f != null) {
                        Integer anterior = null;
                        for (Figura x : todas) { if (x.getIdFigura() == f.getIdFigura()) break; anterior = x.getIdFigura(); }
                        req.setAttribute("anterior", anterior);
                    }
                    vista(req, resp, "admin/figura-form");
                }
                case "/responsabilidades" -> {
                    String teamCod = teamResp(req);
                    if (teamCod == null) { Sesion.requiere(req, resp, "ASIGNAR_RESPONSABILIDADES"); return; }
                    Integer idTeam = encargos.idTeam(teamCod);
                    req.setAttribute("teamResp", teamCod);
                    req.setAttribute("puedeEnsayos", Sesion.tiene(req, "ASIGNAR_RESPONSABILIDADES"));
                    req.setAttribute("puedeTalleres", Sesion.tiene(req, "ASIGNAR_RESPONSABILIDADES_TALLERES"));
                    LocalDate semana = fecha(req, "semana");
                    semana = Formato.sabadoDe(semana == null ? LocalDate.now() : semana);
                    req.setAttribute("semana", semana);
                    req.setAttribute("semanaTexto", Formato.ddmmyyyy(semana));
                    req.setAttribute("semanaAnterior", semana.minusWeeks(1));
                    req.setAttribute("semanaSiguiente", semana.plusWeeks(1));
                    req.setAttribute("lista", encargos.deSemana(semana, idTeam));
                    req.setAttribute("tipos", encargos.tiposActivos(idTeam));
                    req.setAttribute("activos", miembros.listarActivos());
                    req.setAttribute("resumenMes", encargos.resumenMes(semana, idTeam));
                    req.setAttribute("mes", Formato.capital(semana.getMonth().getDisplayName(java.time.format.TextStyle.FULL, Formato.ES)));
                    vista(req, resp, "admin/responsabilidades");
                }
                case "/historico" -> {
                    if (!Sesion.requiere(req, resp, "GESTIONAR_HISTORICO")) return;
                    if (!"cambios".equals(req.getParameter("vista"))) { manoEnElTiempo(req, resp); return; }
                    Integer m = entero(req, "fMiembro"), f = entero(req, "fFigura");
                    String fuente = texto(req, "fFuente");
                    LocalDate desde = fecha(req, "fDesde"), hasta = fecha(req, "fHasta");
                    int pagina = Math.max(1, Optional.ofNullable(entero(req, "p")).orElse(1));
                    int tam = 20;
                    int[] cuentas = evaluaciones.contar(m, f, fuente, desde, hasta);
                    req.setAttribute("lista", evaluaciones.buscar(m, f, fuente, desde, hasta, pagina, tam));
                    req.setAttribute("cuentas", cuentas);
                    req.setAttribute("pagina", pagina);
                    req.setAttribute("paginas", Math.max(1, (cuentas[0] + tam - 1) / tam));
                    req.setAttribute("desdeFila", cuentas[0] == 0 ? 0 : (pagina - 1) * tam + 1);
                    req.setAttribute("hastaFila", Math.min(pagina * tam, cuentas[0]));
                    req.setAttribute("miembrosLista", miembros.listar("TODOS", null));
                    req.setAttribute("figurasLista", figuras.listarActivas());
                    vista(req, resp, "admin/historico");
                }
                case "/roles" -> {
                    if (!Sesion.requiere(req, resp, "ASIGNAR_ROLES")) return;
                    req.setAttribute("permisos", roles.matriz());
                    req.setAttribute("roles", roles.rolesExtra());
                    req.setAttribute("personas", roles.personasConRol());
                    req.setAttribute("activos", miembros.listarActivos());
                    req.setAttribute("emojisPie", new pe.sdp.daos.ConfigDao().emojis());
                    vista(req, resp, "admin/roles");
                }
                default -> resp.sendError(404);
            }
        } catch (SQLException e) { fallo(req, resp, e); }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        int yo = Sesion.idUsuario(req);
        try {
            switch (ruta(req)) {
                case "/miembros/nuevo", "/miembros/editar" -> postMiembro(req, resp, yo);
                case "/miembros" -> {
                    if (!Sesion.requiere(req, resp, "GESTIONAR_MIEMBROS")) return;
                    LocalDate f = fecha(req, "convocatoria");
                    if (f == null) Sesion.error(req, "Pon la fecha de la última convocatoria.");
                    else {
                        new pe.sdp.daos.ConfigDao().guardar("miembros.ultima_convocatoria", f.toString());
                        Miembro.setUltimaConvocatoria(f);
                        Sesion.ok(req, "Listo: quien entró desde el " + Formato.ddmmyyyy(f) + " es NIU; el resto, OLD.");
                    }
                    ir(req, resp, "/admin/miembros");
                }
                case "/miembros/activar" -> postActivarLote(req, resp);
                case "/figuras/nueva", "/figuras/editar" -> postFigura(req, resp, yo);
                case "/figuras" -> {
                    if (!Sesion.requiere(req, resp, "GESTIONAR_FIGURAS")) return;
                    Map<String, Boolean> r = new LinkedHashMap<>();
                    for (String k : List.of("REGULAR", "OCASIONAL", "EVENTUAL", "EQUIPO_ENSAYOS")) r.put(k, check(req, "cuenta_" + k));
                    figuras.guardarReglas(r);
                    Sesion.ok(req, "Reglas guardadas: los colores de las figuras y los niveles ya se recalcularon.");
                    ir(req, resp, "/admin/figuras");
                }
                case "/responsabilidades" -> {
                    String teamCod = teamResp(req);
                    if (teamCod == null) { Sesion.requiere(req, resp, "ASIGNAR_RESPONSABILIDADES"); return; }
                    Integer idTeam = encargos.idTeam(teamCod);
                    String volverResp = "/admin/responsabilidades?team=" + teamCod + "&semana=";
                    LocalDate semana = fecha(req, "semana");
                    // el encargo o el tipo que se toca tiene que ser del team de esta pantalla
                    Integer idEnc = entero(req, "idEncargo"), idTipoReq = entero(req, "idTipo");
                    if ((idEnc != null && !Objects.equals(encargos.teamDeEncargo(idEnc), idTeam))
                            || (idTipoReq != null && !Objects.equals(encargos.teamDeTipo(idTipoReq), idTeam))) {
                        Sesion.error(req, "Ese encargo no es de este team."); ir(req, resp, volverResp + semana); return;
                    }
                    switch (accion(req, "")) {
                        case "nuevoTipo" -> {
                            String nom = texto(req, "nombreTipo");
                            if (nom == null || nom.length() > 60) Sesion.error(req, "Escribe el nombre del encargo (hasta 60 letras).");
                            else { encargos.nuevoTipo(nom, idTeam); Sesion.ok(req, "Encargo “" + nom + "” agregado a la lista."); }
                        }
                        case "asignar" -> {
                            Integer tipo = entero(req, "idTipo"), resp_ = entero(req, "responsable");
                            if (tipo == null || resp_ == null) Sesion.error(req, "Elige el encargo y el responsable.");
                            else { encargos.asignar(tipo, semana, resp_, fechaHora(req, "plazo")); Sesion.ok(req, "Encargo asignado."); }
                        }
                        case "cumplir" -> {
                            Integer quien = entero(req, "cumplidoPor");
                            encargos.cumplir(entero(req, "idEncargo"), quien == null ? yo : quien);
                            Sesion.ok(req, "Encargo marcado como cumplido.");
                        }
                        case "justificar" -> { encargos.justificar(entero(req, "idEncargo"), texto(req, "motivo")); Sesion.ok(req, "Justificación registrada."); }
                        case "eliminar" -> { encargos.eliminar(entero(req, "idEncargo")); Sesion.ok(req, "Encargo eliminado."); }
                        default -> { }
                    }
                    ir(req, resp, volverResp + semana);
                }
                case "/historico" -> {
                    if (!Sesion.requiere(req, resp, "GESTIONAR_HISTORICO")) return;
                    Integer m = entero(req, "cMiembro"), f = entero(req, "cFigura");
                    String color = texto(req, "cColor"), motivo = texto(req, "cMotivo");
                    if (m == null || f == null || !Formato.esColor(color) || motivo == null) Sesion.error(req, "Para corregir elige miembro, figura, color y escribe el motivo.");
                    else if (!evaluaciones.corregir(m, f, color, motivo, yo)) Sesion.error(req, "Esa persona ya tiene ese color en esa figura: no hay nada que corregir.");
                    else Sesion.ok(req, "Corrección registrada en el histórico.");
                    ir(req, resp, "/admin/historico?vista=cambios");
                }
                case "/roles" -> {
                    if (!Sesion.requiere(req, resp, "ASIGNAR_ROLES")) return;
                    switch (accion(req, "permisos")) {
                        case "emojis" -> {
                            pe.sdp.daos.ConfigDao cfg = new pe.sdp.daos.ConfigDao();
                            for (String sec : pe.sdp.daos.ConfigDao.SECCIONES_PIE) {
                                String v = req.getParameter("emojis_" + sec);
                                if (v != null) cfg.guardar("emojis." + sec, v.strip().length() > 120 ? v.strip().substring(0, 120) : v.strip());
                            }
                            getServletContext().setAttribute("emojis", cfg.emojis());
                            Sesion.ok(req, "Emojis del pie guardados.");
                        }
                        case "asignar" -> {
                            Integer m = entero(req, "idMiembro"), rol = entero(req, "idRol");
                            if (m != null && roles.esRolExtra(rol)) { roles.asignar(m, rol, yo); Sesion.permisosCambiaron(); Sesion.ok(req, "Rol asignado."); }
                        }
                        case "quitar" -> {
                            try { roles.quitar(entero(req, "idMiembro"), entero(req, "idRol")); Sesion.permisosCambiaron(); Sesion.ok(req, "Rol quitado. La persona sigue siendo Miembro."); }
                            catch (SQLException ex) {
                                log("No se pudo quitar", ex);
                                Sesion.error(req, String.valueOf(ex.getMessage()).contains("admin") ? "No se puede: debe quedar al menos un Owner." : "No se pudo quitar: " + mensajeBd(ex));
                            }
                        }
                        default -> {
                            Set<String> marcados = new HashSet<>();
                            for (String p : Collections.list(req.getParameterNames())) if (p.startsWith("perm_")) marcados.add(p.substring(5));
                            roles.guardarMatriz(marcados); Sesion.permisosCambiaron();
                            Sesion.ok(req, "Permisos guardados. A cada persona le llegan en su siguiente clic (sin cerrar sesión).");
                        }
                    }
                    ir(req, resp, "/admin/roles");
                }
                default -> resp.sendError(404);
            }
        } catch (SQLException e) { fallo(req, resp, e); }
    }

    private void postMiembro(HttpServletRequest req, HttpServletResponse resp, int yo) throws SQLException, IOException, ServletException {
        if (!Sesion.requiere(req, resp, "GESTIONAR_MIEMBROS")) return;
        Integer id = entero(req, "idMiembro");
        String accion = accion(req, "guardar");
        String volver = id == null ? "/admin/miembros/nuevo" : "/admin/miembros/editar?id=" + id;
        // una cuenta Owner solo la toca otro Owner (si no, quien gestiona miembros podría quedarse con ella)
        if (id != null && id != yo && !Sesion.tiene(req, "ASIGNAR_ROLES") && miembros.esOwner(id)) {
            Sesion.error(req, "Esa cuenta es de un Owner: solo otro Owner puede editarla, generarle clave, inactivarla o eliminarla.");
            ir(req, resp, volver); return;
        }
        switch (accion) {
            case "inactivar" -> {
                if (id == yo) { Sesion.error(req, "No puedes inactivarte a ti mismo."); ir(req, resp, volver); return; }
                miembros.inactivar(id, texto(req, "motivoBaja"), yo); Sesion.permisosCambiaron();
                Sesion.ok(req, "Miembro inactivado. Su historial se conserva." + recordatorioGrupo(miembros.obtener(id), false));
                ir(req, resp, "/admin/miembros");
                return;
            }
            case "reactivar" -> { miembros.reactivar(id); Sesion.permisosCambiaron(); Sesion.ok(req, "Miembro reactivado." + recordatorioGrupo(miembros.obtener(id), true)); ir(req, resp, volver); return; }
            case "eliminar" -> {
                if (miembros.eliminar(id)) { Sesion.ok(req, "Miembro eliminado."); ir(req, resp, "/admin/miembros"); }
                else { Sesion.error(req, "No se puede eliminar: tiene historial. Inactívalo."); ir(req, resp, volver); }
                return;
            }
            default -> { }
        }
        // guardar (crear o editar)
        Miembro m = new Miembro();
        m.setIdMiembro(id == null ? 0 : id);
        m.setNombre(texto(req, "nombre"));
        m.setNombreCompleto(texto(req, "nombreCompleto"));
        m.setCodigoPucp(texto(req, "codigoPucp"));
        m.setFacultad(texto(req, "facultad"));
        m.setCorreo(texto(req, "correo"));
        m.setCelular(texto(req, "celular"));
        m.setRolBaile(List.of("LEADER", "FOLLOWER").contains(req.getParameter("rolBaile")) ? req.getParameter("rolBaile") : null);
        String fr = req.getParameter("frecuencia");
        m.setFrecuencia(List.of("REGULAR", "OCASIONAL", "EVENTUAL").contains(fr) ? fr : "REGULAR");
        m.setFechaIngreso(fecha(req, "fechaIngreso"));
        m.setApodo(texto(req, "apodo"));
        m.setFechaNacimiento(fecha(req, "fechaNacimiento"));
        // Los roles solo los cambia quien puede asignar roles (Owner); si no, se quedan como están
        Set<Integer> rolesMarcados = null;
        if (Sesion.tiene(req, "ASIGNAR_ROLES")) {
            rolesMarcados = new HashSet<>();
            String[] rs = req.getParameterValues("rol");
            if (rs != null) for (String r : rs) { Integer x = Formato.entero(r); if (x != null && MiembroDao.ROLES_EXTRA.contains(x)) rolesMarcados.add(x); }
        }
        Set<Integer> teamsMarcados = new HashSet<>();
        String[] ts = req.getParameterValues("team");
        if (ts != null) for (String t : ts) { Integer x = Formato.entero(t); if (x != null) teamsMarcados.add(x); }

        String error = null;
        if (m.getNombre() == null || m.getNombreCompleto() == null) error = "El nombre y el nombre completo son obligatorios.";
        else if (m.getRolBaile() == null) error = "Elige el rol de baile (Leader o Follower).";
        else if (m.getCorreo() == null || !m.getCorreo().toLowerCase().endsWith("@pucp.edu.pe")) error = "El correo debe ser PUCP (@pucp.edu.pe).";
        else if (m.getCodigoPucp() != null && !m.getCodigoPucp().matches("\\d{8}")) error = "El código PUCP debe tener 8 dígitos.";
        else if (miembros.existeNombre(m.getNombre(), m.getIdMiembro())) error = "Ya existe un miembro con ese nombre en el sistema.";
        else if (miembros.existeCorreo(m.getCorreo(), m.getIdMiembro())) error = "Ese correo ya lo usa otro miembro.";
        else if (m.getApodo() != null && m.getApodo().length() > 30) error = "El apodo puede tener hasta 30 letras.";
        else if (!fechaNacimientoValida(m.getFechaNacimiento())) error = "Revisa la fecha de nacimiento.";
        if (error != null) { reabrirFormulario(req, resp, m, rolesMarcados, teamsMarcados, error); return; }

        try {
            if (id == null) {
                String temp = texto(req, "passwordTemporal") == null ? Formato.passwordTemporal() : texto(req, "passwordTemporal");
                int nuevo = miembros.crear(m, Password.hash(temp), rolesMarcados, teamsMarcados, yo);
                Sesion.ok(req, m.getNombre() + " ya es parte del sistema. Contraseña temporal: " + temp + recordatorioGrupo(m, true));
                ir(req, resp, "/admin/miembros/editar?id=" + nuevo);
            } else {
                miembros.actualizar(m, rolesMarcados, teamsMarcados, yo); Sesion.permisosCambiaron();
                if ("restablecer".equals(accion)) {
                    // "Generar contraseña temporal" guarda TODO el formulario y recién genera la clave
                    String temp = Formato.passwordTemporal();
                    miembros.registrarClaveTemporal(id, Password.hash(temp), yo);
                    var s = req.getSession();
                    s.setAttribute("claveGenerada", temp);
                    s.setAttribute("claveCorreo", m.getCorreo().toLowerCase());
                    s.setAttribute("claveNombre", m.getNombre());
                    Sesion.ok(req, "Cambios guardados y contraseña temporal generada (mírala en “Acceso al sistema”).");
                    ir(req, resp, volver + "#acceso");
                } else {
                    Sesion.ok(req, "Cambios guardados.");
                    ir(req, resp, volver);
                }
            }
        } catch (SQLException ex) {
            log("No se pudo guardar", ex); Sesion.error(req, String.valueOf(ex.getMessage()).contains("admin") ? "Debe quedar al menos un Owner." : "No se pudo guardar: " + mensajeBd(ex));
            ir(req, resp, volver);
        }
    }

    /**
     * Activar cuentas en lote: por cada fila marcada con correo, guarda el correo y genera una clave temporal.
     * Los resultados (claves) se muestran UNA vez en la misma pantalla y se borran de la sesión.
     */
    private void postActivarLote(HttpServletRequest req, HttpServletResponse resp) throws SQLException, IOException {
        if (!Sesion.requiere(req, resp, "GESTIONAR_MIEMBROS")) return;
        int yo = Sesion.idUsuario(req);
        List<String[]> listos = new ArrayList<>();     // nombre, correo, clave
        List<String> errores = new ArrayList<>();
        Set<String> usados = new HashSet<>();
        String[] ids = req.getParameterValues("activar");
        if (ids != null) for (String sid : ids) {
            Integer id = Formato.entero(sid);
            if (id == null) continue;
            Miembro m = miembros.obtener(id);
            if (m == null || !m.isActivo()) continue;
            if (id != yo && !Sesion.tiene(req, "ASIGNAR_ROLES") && miembros.esOwner(id)) { errores.add(m.getNombre() + ": es Owner, solo otro Owner puede activar su cuenta."); continue; }
            String correo = texto(req, "correo_" + id);
            correo = correo == null ? null : correo.trim().toLowerCase();
            if (correo == null) { errores.add(m.getNombre() + ": falta el correo."); continue; }
            if (!correo.matches("^[^@\\s]+@pucp\\.edu\\.pe$")) { errores.add(m.getNombre() + ": el correo debe ser @pucp.edu.pe (" + correo + ")."); continue; }
            if (!usados.add(correo) || miembros.existeCorreo(correo, id)) { errores.add(m.getNombre() + ": " + correo + " ya lo usa otra persona."); continue; }
            if (!correo.equalsIgnoreCase(String.valueOf(m.getCorreo()))) miembros.actualizarCorreo(id, correo);
            String temp = Formato.passwordTemporal();
            miembros.registrarClaveTemporal(id, Password.hash(temp), yo);
            listos.add(new String[]{m.getNombre(), correo, temp});
        }
        var s = req.getSession();
        s.setAttribute("loteListos", listos);
        s.setAttribute("loteErrores", errores);
        if (listos.isEmpty() && errores.isEmpty()) Sesion.error(req, "Marca al menos una persona y escribe su correo.");
        else if (!listos.isEmpty()) Sesion.ok(req, listos.size() + " cuenta(s) activada(s). Copia los mensajes de abajo ahora: las claves no se vuelven a mostrar.");
        ir(req, resp, "/admin/miembros/activar");
    }

    /** Enlace al login tal como lo ve quien está usando la web (sirve detrás del túnel o del hosting). */
    private static String enlaceLogin(HttpServletRequest req) {
        int port = req.getServerPort();
        boolean normal = ("https".equals(req.getScheme()) && port == 443) || ("http".equals(req.getScheme()) && port == 80);
        return req.getScheme() + "://" + req.getServerName() + (normal ? "" : ":" + port) + req.getContextPath() + "/login";
    }

    /** Si ya hay videos en la biblioteca, recuerda agregar/sacar a la persona del Grupo de Google que tiene acceso a ellos. */
    private String recordatorioGrupo(Miembro m, boolean agregar) throws SQLException {
        if (m == null || m.getCorreo() == null || figuras.idsConVideo().isEmpty()) return "";
        return agregar ? " 🎥 Recuerda agregar " + m.getCorreo() + " al Grupo de Google de los videos de figuras."
                       : " 🎥 Recuerda sacar a " + m.getCorreo() + " del Grupo de Google de los videos de figuras.";
    }

    /** Si hay un error, vuelve a mostrar el formulario CON lo que se escribió (no se pierde nada). */
    private void reabrirFormulario(HttpServletRequest req, HttpServletResponse resp, Miembro escrito, Set<Integer> rolesMarcados, Set<Integer> teamsMarcados, String error)
            throws SQLException, ServletException, IOException {
        Miembro m = escrito;
        if (escrito.getIdMiembro() != 0) {          // edición: se parte de la BD (estado, cuenta, nivel) y se pisa con lo escrito
            m = miembros.obtener(escrito.getIdMiembro());
            m.setNombre(escrito.getNombre()); m.setNombreCompleto(escrito.getNombreCompleto());
            m.setCodigoPucp(escrito.getCodigoPucp()); m.setFacultad(escrito.getFacultad());
            m.setCorreo(escrito.getCorreo()); m.setCelular(escrito.getCelular());
            m.setRolBaile(escrito.getRolBaile()); m.setFrecuencia(escrito.getFrecuencia()); m.setFechaIngreso(escrito.getFechaIngreso());
            m.setApodo(escrito.getApodo()); m.setFechaNacimiento(escrito.getFechaNacimiento());
        } else {
            m.setEstado("ACTIVO");
        }
        if (rolesMarcados != null) { m.getRolIds().clear(); m.getRolIds().addAll(rolesMarcados); }
        m.getTeamIds().clear(); m.getTeamIds().addAll(teamsMarcados);
        Sesion.error(req, error);
        req.setAttribute("m", m);
        datosFormulario(req);
        String temp = texto(req, "passwordTemporal");
        req.setAttribute("passwordTemporal", temp != null ? temp : Formato.passwordTemporal());
        vista(req, resp, "admin/miembro-form");
    }

    /**
     * Team de la pantalla de responsabilidades según ?team= y los permisos: ENSAYOS o TALLERES, o null si no puede ninguno.
     * Sin ?team= se abre el primero que pueda ver.
     */
    private static String teamResp(HttpServletRequest req) {
        boolean ens = Sesion.tiene(req, "ASIGNAR_RESPONSABILIDADES"), tal = Sesion.tiene(req, "ASIGNAR_RESPONSABILIDADES_TALLERES");
        String t = req.getParameter("team");
        if ("TALLERES".equals(t)) return tal ? "TALLERES" : null;
        if ("ENSAYOS".equals(t)) return ens ? "ENSAYOS" : null;
        return ens ? "ENSAYOS" : (tal ? "TALLERES" : null);
    }

    /** Histórico de la mano completa: la mano en dos fechas (comparadas), su evolución y la de cada miembro. */
    private void manoEnElTiempo(HttpServletRequest req, HttpServletResponse resp) throws SQLException, ServletException, IOException {
        List<Object[]> cambios = evaluaciones.cambiosAplicados(null);
        List<ManoHistorica.Corte> cortes = ManoHistorica.cortes(cambios);
        Map<String, Map<Long, String>> manos = ManoHistorica.manos(cambios, cortes, evaluaciones.manoActual());
        String a = req.getParameter("a"), b = req.getParameter("b");
        if (a == null || !manos.containsKey(a)) a = cortes.size() > 1 ? cortes.get(cortes.size() - 2).clave() : cortes.get(0).clave();
        if (b == null || !manos.containsKey(b)) b = "hoy";
        Map<Long, String> A = manos.get(a), B = manos.get(b);
        List<Miembro> gente = miembros.listarActivos();
        List<Figura> figs = figuras.listarActivas();
        List<Integer> idsFig = figs.stream().map(Figura::getIdFigura).toList();
        // celdas de la matriz (B) marcando lo que cambió desde A
        Map<Long, String[]> celdas = new HashMap<>();
        int domA = 0, domB = 0, total = gente.size() * figs.size(), cambiaron = 0;
        List<Map<String, Object>> ranking = new ArrayList<>();
        for (Miembro m : gente) {
            int da = ManoHistorica.dominadas(A, m.getIdMiembro(), idsFig), db = ManoHistorica.dominadas(B, m.getIdMiembro(), idsFig);
            domA += da; domB += db;
            for (Integer f : idsFig) {
                long k = EvaluacionDao.clave(m.getIdMiembro(), f);
                String ca = A.get(k), cb = B.get(k);
                boolean cambio = !Objects.equals(ca, cb);
                if (cambio) cambiaron++;
                celdas.put(k, new String[]{cb == null ? "" : cb.toLowerCase(), cambio ? "1" : "", ca == null ? "—" : ca, cb == null ? "—" : cb});
            }
            ranking.add(Map.of("id", m.getIdMiembro(), "nombre", m.getNombre(), "a", da, "b", db, "delta", db - da));
        }
        ranking.sort((x, y) -> Integer.compare((Integer) y.get("delta"), (Integer) x.get("delta")) != 0
                ? Integer.compare((Integer) y.get("delta"), (Integer) x.get("delta")) : Integer.compare((Integer) y.get("b"), (Integer) x.get("b")));
        // evolución del grupo (% de la mano dominada) y de un miembro (figuras que domina)
        Integer quien = entero(req, "m");
        StringBuilder js = new StringBuilder("{\"cortes\":[");
        StringBuilder grupo = new StringBuilder("],\"grupo\":["), uno = new StringBuilder("],\"miembro\":[");
        for (int i = 0; i < cortes.size(); i++) {
            ManoHistorica.Corte c = cortes.get(i);
            Map<Long, String> mano = manos.get(c.clave());
            int dom = 0;
            for (Miembro m : gente) dom += ManoHistorica.dominadas(mano, m.getIdMiembro(), idsFig);
            js.append(i == 0 ? "" : ",").append("\"").append(c.corta()).append("\"");
            grupo.append(i == 0 ? "" : ",").append(total == 0 ? 0 : Math.round(1000.0 * dom / total) / 10.0);
            uno.append(i == 0 ? "" : ",").append(quien == null ? 0 : ManoHistorica.dominadas(mano, quien, idsFig));
        }
        js.append(grupo).append(uno).append("]}");
        req.setAttribute("cortes", cortes);
        req.setAttribute("a", a); req.setAttribute("b", b);
        req.setAttribute("etiquetaA", cortes.stream().filter(c -> c.clave().equals(req.getAttribute("a"))).findFirst().map(ManoHistorica.Corte::etiqueta).orElse(""));
        req.setAttribute("etiquetaB", cortes.stream().filter(c -> c.clave().equals(req.getAttribute("b"))).findFirst().map(ManoHistorica.Corte::etiqueta).orElse(""));
        req.setAttribute("gente", gente);
        req.setAttribute("figs", figs);
        req.setAttribute("celdas", celdas);
        req.setAttribute("pctA", total == 0 ? 0 : Math.round(100.0 * domA / total));
        req.setAttribute("pctB", total == 0 ? 0 : Math.round(100.0 * domB / total));
        req.setAttribute("cambiaron", cambiaron);
        req.setAttribute("subieron", ranking.stream().filter(r -> (Integer) r.get("delta") > 0).count());
        req.setAttribute("ranking", ranking);
        req.setAttribute("quien", quien);
        req.setAttribute("quienNombre", quien == null ? null : gente.stream().filter(m -> m.getIdMiembro() == quien).map(Miembro::getNombre).findFirst().orElse(null));
        req.setAttribute("nFiguras", figs.size());
        req.setAttribute("datosMano", js.toString());
        vista(req, resp, "admin/historico-mano");
    }

    /** Listas que necesita el formulario de miembro. */
    private void datosFormulario(HttpServletRequest req) throws SQLException {
        req.setAttribute("facultades", FACULTADES);
        req.setAttribute("roles", roles.rolesExtra());
        req.setAttribute("teams", miembros.teams());
    }

    /** Fecha de nacimiento razonable (o vacía): entre 1940 y hace 14 años, o solo día/mes con el año comodín (1904). */
    public static boolean fechaNacimientoValida(LocalDate d) {
        return d == null || d.getYear() == pe.sdp.beans.Miembro.ANIO_DESCONOCIDO || (d.getYear() >= 1940 && d.isBefore(LocalDate.now().minusYears(14)));
    }

    private void postFigura(HttpServletRequest req, HttpServletResponse resp, int yo) throws SQLException, IOException {
        if (!Sesion.requiere(req, resp, "GESTIONAR_FIGURAS")) return;
        Integer id = entero(req, "idFigura");
        String volver = id == null ? "/admin/figuras/nueva" : "/admin/figuras/editar?id=" + id;
        switch (accion(req, "guardar")) {
            case "desactivar" -> { figuras.desactivar(id, yo); Sesion.ok(req, "Figura desactivada. Ya no aparece en la mano ni en los cálculos."); ir(req, resp, "/admin/figuras"); return; }
            case "reactivar" -> { figuras.reactivar(id); Sesion.ok(req, "Figura reactivada."); ir(req, resp, "/admin/figuras"); return; }
            case "eliminar" -> {
                if (figuras.eliminar(id)) { Sesion.ok(req, "Figura eliminada."); ir(req, resp, "/admin/figuras"); }
                else { Sesion.error(req, "No se puede eliminar: ya fue evaluada o enseñada. Desactívala."); ir(req, resp, volver); }
                return;
            }
            default -> { }
        }
        String nombre = texto(req, "nombre");
        if (nombre == null) { Sesion.error(req, "Escribe el nombre de la figura."); ir(req, resp, volver); return; }
        if (figuras.existeNombre(nombre, id == null ? 0 : id)) { Sesion.error(req, "Ya hay una figura activa con ese nombre."); ir(req, resp, volver); return; }
        Integer despues = entero(req, "despuesDe");
        String video = texto(req, "videoUrl");
        if (video != null && !Formato.videoValido(video)) { Sesion.error(req, "El enlace del video debe empezar con https:// (cópialo de Drive o YouTube)."); ir(req, resp, volver); return; }
        if (id == null) {
            int nuevo = figuras.crear(nombre, texto(req, "descripcion"), video, despues, yo);
            Sesion.ok(req, "Figura “" + nombre + "” agregada. Tendrá color cuando el grupo la evalúe.");
            ir(req, resp, "/admin/figuras/editar?id=" + nuevo);
        } else {
            figuras.actualizar(id, nombre, texto(req, "descripcion"), video, despues);
            Sesion.ok(req, "Cambios guardados.");
            ir(req, resp, volver);
        }
    }
}
