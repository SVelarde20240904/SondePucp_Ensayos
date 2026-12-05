#!/usr/bin/env python3
"""
Pasa a la web lo NUEVO de la Matriz de Figuras v2.6 (el Excel / Google Sheet que el team sigue usando).

Qué hace (todo buscando por NOMBRE y FECHA, nunca por id; se puede correr las veces que quieras, no duplica):
  · MIEMBROS: crea a quien falte (por nombre) y pasa a INACTIVO a quien en el Excel figura "Inactivo".
              Nunca reactiva ni borra a nadie, ni toca cuentas, correos o contraseñas.
  · HISTORICO: agrega las filas que la web todavía no tiene (mismo miembro, figura, fecha y color).
  · MATRIZ:    pone el color del Excel SOLO si el último cambio del Excel es más nuevo que el de la web
              (si alguien ya se autoevaluó o lo corrigieron en la web después, la web manda).
              Celdas que la web no tiene todavía (gente nueva) se crean. Si en el Excel se cambió un color a mano
              (sin fila en el histórico) y la web sigue en el color anterior, se aplica como CORRECCION.
  · ASISTENCIA: crea los ensayos (fechas) que falten y agrega la asistencia que falte;
              si en la web ya hay asistencia tomada para esa persona y fecha, se respeta.

Uso:  python3 actualizar_desde_matriz.py Matriz_Figuras_SDP_v2_6.xlsx > actualizacion_matriz.sql
      (luego se carga en la BD; ver README)
El .sql tiene datos reales: NO subirlo a GitHub y borrarlo de Descargas después de cargarlo.
Requiere: pip install openpyxl
"""
import sys, datetime as dt
import openpyxl

COLORES = ("ROJO", "AMARILLO", "VERDE", "AZUL")
ESTADOS_ASIS = {"AP": "SI", "TJ": "SI", "TI": "SI", "FJ": "SI", "FI": "SI", "AN": "NO"}
ROL = {"lider": "LEADER", "leader": "LEADER", "seguidora": "FOLLOWER", "seguidor": "FOLLOWER", "follower": "FOLLOWER"}


def q(v):
    if v is None: return "NULL"
    if isinstance(v, dt.datetime): return "'" + v.strftime("%Y-%m-%d %H:%M:%S") + "'"
    if isinstance(v, dt.date): return "'" + v.isoformat() + "'"
    return "'" + str(v).strip().replace("\\", "\\\\").replace("'", "''") + "'"


def fuente(txt):
    t = (txt or "").strip().lower()
    if "ignor" in t: return "ENSAYO", 0
    if t.startswith("semanal") or t.startswith("ensayo"): return "ENSAYO", 1
    if t.startswith("correc"): return "CORRECCION", 1
    if t.startswith("carga"): return "CARGA_INICIAL", 1
    return "MENSUAL", 1


def lotes(filas, n=400):
    for i in range(0, len(filas), n): yield filas[i:i + n]


def main(path):
    wb = openpyxl.load_workbook(path, data_only=True)
    out = []
    w = out.append
    w("-- Actualización desde " + path.replace("\\", "/").split("/")[-1] + " · generado " + dt.datetime.now().strftime("%Y-%m-%d %H:%M"))
    w("-- Datos reales: no subir a GitHub. Se puede cargar dos veces sin duplicar nada.")
    w("SET NAMES utf8mb4;")
    w("START TRANSACTION;\n")

    # ---------------- Miembros ----------------
    miembros = []
    for r in wb["MIEMBROS"].iter_rows(min_row=2, max_col=8, values_only=True):
        if not r[0] or not str(r[0]).strip(): continue
        miembros.append(r)
    nombres = {str(r[0]).strip() for r in miembros}
    w("-- 1) Miembros: los que falten se crean (sin cuenta: el admin les da correo y clave en Miembros)")
    for r in miembros:
        nom, comp = str(r[0]).strip(), (r[1] or r[0])
        rol = ROL.get(str(r[2] or "").strip().lower())
        fr = str(r[3]).strip().upper() if r[3] and str(r[3]).strip().upper() in ("REGULAR", "OCASIONAL", "EVENTUAL") else None
        w(f"INSERT INTO miembro (nombre, nombre_completo, rol_baile, frecuencia, estado, fecha_ingreso, notas) "
          f"SELECT {q(nom)},{q(comp)},{q(rol)},{q(fr)},'ACTIVO',{q(r[6] if isinstance(r[6], (dt.date, dt.datetime)) else None)},{q(r[7])} "
          f"FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM miembro WHERE nombre={q(nom)} OR nombre_completo={q(comp)});")
    inactivos = [str(r[0]).strip() for r in miembros if str(r[5] or "").strip().lower() == "inactivo"]
    # En la web el nombre corto puede ser distinto al del Excel: se busca por nombre corto y, si no, por nombre completo
    w("-- Equivalencia nombre del Excel -> nombre en la web (por nombre corto o, si no, por nombre completo)")
    w("DROP TEMPORARY TABLE IF EXISTS x_id;")
    w("CREATE TEMPORARY TABLE x_id (excel VARCHAR(60), completo VARCHAR(120), web VARCHAR(60));")
    w("INSERT INTO x_id (excel, completo) VALUES\n  " + ",\n  ".join(f"({q(r[0])},{q(r[1] or r[0])})" for r in miembros) + ";")
    w("UPDATE x_id x SET x.web = COALESCE((SELECT m.nombre FROM miembro m WHERE m.nombre=x.excel LIMIT 1), "
      "(SELECT m.nombre FROM miembro m WHERE m.nombre_completo=x.completo LIMIT 1));")
    if inactivos:
        w("-- Inactivos en el Excel (solo si en la web siguen activos)")
        w("UPDATE miembro m JOIN x_id x ON x.web=m.nombre SET m.estado='INACTIVO', m.fecha_baja=NOW(), "
          "m.motivo_baja='Marcado Inactivo en la Matriz de Figuras' "
          "WHERE m.estado='ACTIVO' AND x.excel IN (" + ",".join(q(n) for n in inactivos) + ");")
        w("-- A quien salió del grupo no se le cobra: sus cuotas pendientes quedan exoneradas")
        w("UPDATE cuota c JOIN miembro m ON m.id_miembro=c.id_miembro LEFT JOIN pago_cuota p ON p.id_pago=c.id_pago "
          "SET c.estado='EXONERADA', c.monto_pagado=NULL, c.id_pago=NULL, c.nota='Salió del grupo: no se le cobra', c.fecha_actualizacion=NOW() "
          "WHERE m.estado='INACTIVO' AND c.estado='PENDIENTE' AND (p.id_pago IS NULL OR p.estado<>'POR_CONFIRMAR');")
    w("")

    # ---------------- Histórico ----------------
    hist = [r for r in wb["HISTORICO"].iter_rows(min_row=2, max_col=5, values_only=True)
            if isinstance(r[0], dt.datetime) and r[1] and r[2] and str(r[3] or "").strip().upper() in COLORES]
    hist.sort(key=lambda r: r[0])
    prev, ultimo, filas = {}, {}, []
    for fecha, nom, fig, color, fu in hist:
        nom, fig, color = str(nom).strip(), str(fig).strip(), str(color).strip().upper()
        src, aplicado = fuente(fu)
        k = (nom, fig)
        filas.append(f"({q(nom)},{q(fig)},{q(prev.get(k))},{q(color)},{q(src)},{aplicado},{q(fecha)})")
        if aplicado:
            prev[k] = color
            ultimo[k] = fecha
    w(f"-- 2) Histórico: {len(filas)} filas en el Excel; se agregan solo las que la web no tiene")
    w("DROP TEMPORARY TABLE IF EXISTS x_hist;")
    w("CREATE TEMPORARY TABLE x_hist (nombre VARCHAR(60), figura VARCHAR(60), color_anterior VARCHAR(10), color_nuevo VARCHAR(10), "
      "fuente VARCHAR(20), aplicado TINYINT, fecha DATETIME);")
    for lote in lotes(filas):
        w("INSERT INTO x_hist VALUES\n  " + ",\n  ".join(lote) + ";")
    w("UPDATE x_hist x JOIN x_id i ON i.excel=x.nombre SET x.nombre=i.web WHERE i.web IS NOT NULL;")
    w("""INSERT INTO historial_evaluacion (id_miembro, id_figura, color_anterior, color_nuevo, fuente, aplicado, id_periodo, registrado_por, fecha)
SELECT m.id_miembro, f.id_figura, x.color_anterior, x.color_nuevo, x.fuente, x.aplicado,
       IF(x.fuente='MENSUAL', (SELECT p.id_periodo FROM periodo_autoevaluacion p WHERE p.anio=YEAR(x.fecha) AND p.mes=MONTH(x.fecha)), NULL),
       m.id_miembro, x.fecha
FROM x_hist x JOIN miembro m ON m.nombre=x.nombre JOIN figura f ON f.nombre=x.figura
WHERE NOT EXISTS (SELECT 1 FROM historial_evaluacion h WHERE h.id_miembro=m.id_miembro AND h.id_figura=f.id_figura
                  AND h.fecha=x.fecha AND h.color_nuevo=x.color_nuevo);
""")

    # ---------------- Matriz (color actual) ----------------
    mat = wb["MATRIZ"]
    hdr = [c.value for c in mat[1]]
    carga = dt.datetime(2026, 10, 22)
    celdas = []
    for r in range(2, mat.max_row + 1):
        fig = mat.cell(r, 1).value
        if not fig: continue
        fig = str(fig).strip()
        for c in range(2, len(hdr) + 1):
            nom = str(hdr[c - 1]).strip() if hdr[c - 1] else None
            if nom not in nombres: continue          # columnas calculadas como "Color de la Figura"
            v = str(mat.cell(r, c).value or "").strip().upper()
            if v in COLORES:
                celdas.append(f"({q(nom)},{q(fig)},{q(v)},{q(ultimo.get((nom, fig), carga))},{q(prev.get((nom, fig)))})")
    w(f"-- 3) Matriz: {len(celdas)} celdas con color en el Excel")
    w("DROP TEMPORARY TABLE IF EXISTS x_mat;")
    w("CREATE TEMPORARY TABLE x_mat (nombre VARCHAR(60), figura VARCHAR(60), color VARCHAR(10), fecha DATETIME, color_hist VARCHAR(10)) "
      ";")
    for lote in lotes(celdas):
        w("INSERT INTO x_mat VALUES\n  " + ",\n  ".join(lote) + ";")
    w("UPDATE x_mat x JOIN x_id i ON i.excel=x.nombre SET x.nombre=i.web WHERE i.web IS NOT NULL;")
    w("""-- 3a) celdas que la web no tiene (gente nueva)
INSERT INTO evaluacion (id_miembro, id_figura, color, fecha_actualizacion)
SELECT m.id_miembro, f.id_figura, x.color, x.fecha FROM x_mat x JOIN miembro m ON m.nombre=x.nombre JOIN figura f ON f.nombre=x.figura
WHERE NOT EXISTS (SELECT 1 FROM evaluacion e WHERE e.id_miembro=m.id_miembro AND e.id_figura=f.id_figura);
-- 3b) celdas donde el Excel es más nuevo que la web
UPDATE evaluacion e JOIN miembro m ON m.id_miembro=e.id_miembro JOIN figura f ON f.id_figura=e.id_figura
JOIN x_mat x ON x.nombre=m.nombre AND x.figura=f.nombre
SET e.color=x.color, e.fecha_actualizacion=x.fecha
WHERE e.color<>x.color AND x.fecha > e.fecha_actualizacion;
-- 3c) celdas cambiadas a mano en el Excel (sin fila en el histórico): se aplican como corrección
--     solo si la web sigue en el color que el Excel tenía registrado (o sea, nadie la movió en la web)
INSERT INTO historial_evaluacion (id_miembro, id_figura, color_anterior, color_nuevo, fuente, aplicado, motivo, fecha)
SELECT e.id_miembro, e.id_figura, e.color, x.color, 'CORRECCION', 1, 'Corregido a mano en la Matriz de Figuras (Excel)', NOW()
FROM evaluacion e JOIN miembro m ON m.id_miembro=e.id_miembro JOIN figura f ON f.id_figura=e.id_figura
JOIN x_mat x ON x.nombre=m.nombre AND x.figura=f.nombre
WHERE x.color_hist IS NOT NULL AND x.color<>x.color_hist AND e.color=x.color_hist;
UPDATE evaluacion e JOIN miembro m ON m.id_miembro=e.id_miembro JOIN figura f ON f.id_figura=e.id_figura
JOIN x_mat x ON x.nombre=m.nombre AND x.figura=f.nombre
SET e.color=x.color, e.fecha_actualizacion=NOW()
WHERE x.color_hist IS NOT NULL AND x.color<>x.color_hist AND e.color=x.color_hist;
""")

    # ---------------- Asistencia ----------------
    a = wb["ASISTENCIA"]
    fechas = [(j, c.value) for j, c in enumerate(a[1]) if isinstance(c.value, dt.datetime)]
    asis = []
    for r in a.iter_rows(min_row=2, values_only=True):
        nom = str(r[0]).strip() if r[0] else None
        if nom and nom.lower() == "leyenda": break
        if nom not in nombres: continue
        for j, d in fechas:
            v = str(r[j] or "").strip().upper()
            if v == "X": asis.append(f"({q(nom)},{q(d.date())},'SIN_RESPUESTA',NULL)")
            elif v in ESTADOS_ASIS: asis.append(f"({q(nom)},{q(d.date())},'{ESTADOS_ASIS[v]}','{v}')")
    con_datos = sorted({d.date() for j, d in fechas if any(str(r[j] or "").strip() for r in a.iter_rows(min_row=2, values_only=True))})
    w(f"-- 4) Asistencia: {len(asis)} marcas en {len(con_datos)} fechas")
    for d in con_datos:
        sab = d.weekday() == 5
        hi, hf = ("14:00:00", "16:00:00") if sab else ("20:00:00", "22:00:00")
        w(f"INSERT INTO ensayo (tipo, fecha, hora_inicio, hora_fin, estado) SELECT 'GENERAL',{q(d)},'{hi}','{hf}','CERRADO' "
          f"FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM ensayo WHERE fecha={q(d)} AND estado<>'CANCELADO');")
    if asis:
        w("DROP TEMPORARY TABLE IF EXISTS x_asis;")
        w("CREATE TEMPORARY TABLE x_asis (nombre VARCHAR(60), fecha DATE, confirmacion VARCHAR(15), estado_real VARCHAR(2)) "
          ";")
        for lote in lotes(asis):
            w("INSERT INTO x_asis VALUES\n  " + ",\n  ".join(lote) + ";")
        w("UPDATE x_asis x JOIN x_id i ON i.excel=x.nombre SET x.nombre=i.web WHERE i.web IS NOT NULL;")
        w("""INSERT INTO asistencia (id_ensayo, id_miembro, confirmacion, estado_real)
SELECT (SELECT MIN(e.id_ensayo) FROM ensayo e WHERE e.fecha=x.fecha AND e.estado<>'CANCELADO'), m.id_miembro, x.confirmacion, x.estado_real
FROM x_asis x JOIN miembro m ON m.nombre=x.nombre
WHERE NOT EXISTS (SELECT 1 FROM asistencia s JOIN ensayo e ON e.id_ensayo=s.id_ensayo
                  WHERE s.id_miembro=m.id_miembro AND e.fecha=x.fecha AND e.estado<>'CANCELADO');
-- si en la web solo había confirmación (sin asistencia tomada), se completa con lo del Excel
UPDATE asistencia s JOIN ensayo e ON e.id_ensayo=s.id_ensayo AND e.estado<>'CANCELADO' JOIN miembro m ON m.id_miembro=s.id_miembro
JOIN x_asis x ON x.nombre=m.nombre AND x.fecha=e.fecha
SET s.estado_real=x.estado_real WHERE s.estado_real IS NULL AND x.estado_real IS NOT NULL;
""")

    # ---------------- Avisos ----------------
    w("-- 5) Nombres o figuras del Excel que la web no reconoce (si sale algo, revisar a mano)")
    # (MySQL no deja usar la misma tabla temporal dos veces en una consulta: van separadas)
    w("SELECT 'miembro no encontrado' AS aviso, excel AS valor FROM x_id WHERE web IS NULL;")
    w("SELECT 'figura no encontrada' AS aviso, x.figura AS valor FROM (SELECT figura FROM x_mat UNION SELECT figura FROM x_hist) x "
      "WHERE NOT EXISTS (SELECT 1 FROM figura f WHERE f.nombre=x.figura);")
    w("COMMIT;")
    sys.stdout.reconfigure(encoding="utf-8")
    print("\n".join(out))


if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit("Uso: python3 actualizar_desde_matriz.py Matriz_Figuras_SDP_v2_6.xlsx > actualizacion_matriz.sql")
    main(sys.argv[1])
