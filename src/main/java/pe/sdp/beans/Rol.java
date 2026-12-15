package pe.sdp.beans;

/** Rol del sistema: 1 Miembro, 2 Equipo de ensayos, 3 Owner, 4 Moderador de ensayos, 5 Admin de ensayos. */
public class Rol {

    private int idRol;
    private String codigo;
    private String nombre;

    public Rol() { }
    public Rol(int idRol, String codigo, String nombre) { this.idRol = idRol; this.codigo = codigo; this.nombre = nombre; }

    public int getIdRol() { return idRol; }
    public void setIdRol(int idRol) { this.idRol = idRol; }
    public String getCodigo() { return codigo; }
    public void setCodigo(String codigo) { this.codigo = codigo; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }

    /** Color de la etiqueta: Owner dorado, roles de ensayos en azul. */
    public String getTono() { return "ADMIN".equals(codigo) ? "warn" : (codigo != null && codigo.endsWith("TALLERES") ? "ok" : (codigo != null && codigo.endsWith("FINANZAS") ? "neutral" : (codigo != null && codigo.endsWith("COMUNICA") ? "bad" : (codigo != null && codigo.endsWith("RRPP") ? "warn" : (codigo != null && codigo.endsWith("LOGISTICA") ? "ok" : "info"))))); }
    /** Texto corto para las etiquetas. */
    public String getCorto() {
        return switch (codigo == null ? "" : codigo) {
            case "ADMIN" -> "Owner";
            case "ADMIN_ENSAYOS" -> "Admin ensayos";
            case "MODERADOR_ENSAYOS" -> "Mod. ensayos";
            case "EQUIPO_ENSAYOS" -> "Ensayos";
            case "ADMIN_TALLERES" -> "Admin talleres";
            case "MODERADOR_TALLERES" -> "Mod. talleres";
            case "EQUIPO_TALLERES" -> "Talleres";
            case "ADMIN_FINANZAS" -> "Admin finanzas";
            case "MODERADOR_FINANZAS" -> "Mod. finanzas";
            case "EQUIPO_FINANZAS" -> "Finanzas";
            case "ADMIN_COMUNICA" -> "Admin comunica";
            case "MODERADOR_COMUNICA" -> "Mod. comunica";
            case "EQUIPO_COMUNICA" -> "Comunica";
            case "ADMIN_RRPP" -> "Admin RRPP";
            case "MODERADOR_RRPP" -> "Mod. RRPP";
            case "EQUIPO_RRPP" -> "RRPP";
            case "ADMIN_LOGISTICA" -> "Admin logística";
            case "MODERADOR_LOGISTICA" -> "Mod. logística";
            case "EQUIPO_LOGISTICA" -> "Logística";
            default -> nombre;
        };
    }
}
