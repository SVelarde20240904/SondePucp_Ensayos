#!/usr/bin/env python3
"""
Pasa a la web lo NUEVO del Excel de Finanzas (CAJA_2026.xlsx): hoja "CAJA SDP 2026" y hoja "Cuota 2026".

  · Caja: ingresos por cuotas hasta octubre y todos los gastos. Si el movimiento ya está (misma fecha y concepto)
          y en el Excel cambió el monto, se corrige el monto; si no está, se agrega.
  · Cuotas desde noviembre (cuando ya cobra la web): lo que en el Excel figura pagado y en la web sigue pendiente
          (sin pago ni abono) se registra como un PAGO CONFIRMADO de la web, igual que "Registrar pago" de Finanzas.
          Así entra solo a la caja y la persona lo ve en "Mi cuota". Lo que ya se pagó por la web no se toca.
  · Cuotas hasta octubre: las corre importar_cuotas_excel.py (no pisa nada que se haya pagado o tocado en la web).

Uso:  python3 actualizar_caja.py CAJA_2026.xlsx > actualizacion_caja.sql
El .sql tiene datos reales: NO subirlo a GitHub y borrarlo de Descargas después de cargarlo.
Se puede cargar dos veces: no duplica nada.
"""
import sys, os, subprocess, calendar, datetime as dt
import openpyxl

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from importar_caja_excel import clasificar, numero, q, MESES, ANIO, CUOTAS_WEB_DESDE  # noqa: E402

# Cuota que se puede registrar como pago: pendiente sin abono, o marcada pagada por el Excel antes (sin pago, así no sumaba a la caja)
INTACTA = "((c.estado='PENDIENTE' AND c.abonado=0) OR (c.estado='PAGADA' AND c.nota IN ('Excel','Pagado (Excel)')))"
ID_ADMIN = 55          # Sergio Velarde: figura como quien registró los pagos que vienen del Excel


def caja(wb, o):
    ws = wb["CAJA SDP 2026"]
    movs, seccion = [], None
    for r in ws.iter_rows(values_only=True):
        r = list(r)
        etiqueta = str(r[0] or "").strip()
        if etiqueta.lower().startswith("ingresos"): seccion = "INGRESO"; continue
        if etiqueta.lower().startswith("gastos"): seccion = "GASTO"; continue
        if not etiqueta or etiqueta.lower().startswith(("total", "caja")) or seccion is None: continue
        for i in range(12):
            monto = numero(r[1 + i] if len(r) > 1 + i else None)
            if not monto or monto <= 0: continue
            mes = i + 1
            if seccion == "INGRESO":
                if mes >= CUOTAS_WEB_DESDE: continue          # desde noviembre van como pagos (abajo)
                movs.append((dt.date(ANIO, mes, calendar.monthrange(ANIO, mes)[1]), "INGRESO", "Cuotas", f"Cuotas de {MESES[i]} (Excel)", monto, None))
            else:
                cat, proy = clasificar(etiqueta)
                movs.append((dt.date(ANIO, mes, 15), "GASTO", cat, etiqueta[:1].upper() + etiqueta[1:], monto, proy))
    o(f"-- 1) Caja: {len(movs)} movimientos en el Excel (se agregan los que falten y se corrige el monto si cambió)")
    from collections import Counter
    veces = Counter((f, tipo, concepto.lower()) for f, tipo, _, concepto, _, _ in movs)
    for f, tipo, cat, concepto, monto, proy in movs:
        cond = f"fecha='{f}' AND tipo='{tipo}' AND concepto={q(concepto)}"
        if veces[(f, tipo, concepto.lower())] > 1:
            # el mismo concepto dos veces en el mes (ej. dos gastos de "Aniversario"): se identifica también por el monto
            o(f"INSERT INTO caja_movimiento (fecha, tipo, categoria, concepto, monto, proyecto) SELECT '{f}','{tipo}',{q(cat)},{q(concepto)},{monto:.2f},{q(proy)} "
              f"FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM caja_movimiento WHERE {cond} AND monto={monto:.2f});")
            continue
        # solo se corrige si en la web hay UN movimiento con ese concepto ese día (si alguien duplicó a mano, no se toca)
        o(f"UPDATE caja_movimiento SET monto={monto:.2f} WHERE {cond} AND monto<>{monto:.2f} "
          f"AND (SELECT n FROM (SELECT COUNT(*) AS n FROM caja_movimiento WHERE {cond}) x) = 1;")
        o(f"INSERT INTO caja_movimiento (fecha, tipo, categoria, concepto, monto, proyecto) SELECT '{f}','{tipo}',{q(cat)},{q(concepto)},{monto:.2f},{q(proy)} "
          f"FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM caja_movimiento WHERE {cond});")
    o("")


def cuotas_web(wb, o, M):
    ws = wb["Cuota 2026"]
    pagos, avisos = [], []
    for r in ws.iter_rows(min_row=2, values_only=True):
        nombre = (r[1] or "").strip()
        if not nombre: continue
        celdas = list(r[2:15])                       # ene..dic 2026 + ene 2027
        if isinstance(celdas[0], (int, float)) and celdas[0] == 66: continue   # pago anual: ya está cargado
        for i in range(CUOTAS_WEB_DESDE - 1, 13):
            v = celdas[i]
            if v is None or (isinstance(v, str) and not v.strip()): continue
            anio, mes = (ANIO, i + 1) if i < 12 else (ANIO + 1, 1)
            if nombre not in M: avisos.append(f"{nombre} {anio}-{mes:02d}: no está en la lista de nombres"); continue
            if isinstance(v, (int, float)) and v > 0:
                pagos.append((M[nombre][0], M[nombre][1], anio, mes, float(v), nombre))
            elif (isinstance(v, (int, float)) and v == 0) or str(v).strip().lower() == "pagado":
                continue                                 # cubierto por un pago anterior: lo carga importar_cuotas_excel.py
            else:
                avisos.append(f"{nombre} {anio}-{mes:02d}: '{v}' (revisar a mano)")
    o(f"-- 2) Cuotas desde noviembre: {len(pagos)} pagos en el Excel; se registran los que en la web siguen pendientes")
    for idm, pal, anio, mes, monto, nombre in pagos:
        ref = f"Excel Caja {anio}-{mes:02d}"
        o(f"-- {nombre} · {MESES[mes - 1]} {anio} · S/ {monto:.2f}")
        o(f"INSERT INTO pago_cuota (id_miembro, fecha, operacion, medio, monto, estado, registrado_por, revisado_por, fecha_revision) "
          f"SELECT c.id_miembro, '{anio}-{mes:02d}-{calendar.monthrange(anio, mes)[1]} 12:00:00', '{ref}', 'OTRO', {monto:.2f}, 'CONFIRMADO', {ID_ADMIN}, {ID_ADMIN}, NOW() "
          f"FROM cuota c JOIN miembro m ON m.id_miembro=c.id_miembro "
          f"WHERE c.id_miembro={idm} AND c.anio={anio} AND c.mes={mes} AND c.id_pago IS NULL AND {INTACTA} "
          f"AND CONCAT(m.nombre,' ',IFNULL(m.nombre_completo,''),' ',IFNULL(m.apodo,'')) LIKE {q('%' + pal + '%')} "
          f"AND NOT EXISTS (SELECT 1 FROM pago_cuota p WHERE p.id_miembro={idm} AND p.operacion='{ref}');")
        o(f"UPDATE cuota c JOIN pago_cuota p ON p.id_miembro=c.id_miembro AND p.operacion='{ref}' "
          f"SET c.estado='PAGADA', c.monto_pagado=p.monto, c.id_pago=p.id_pago, c.nota='Pagado (Excel de Finanzas)', c.actualizado_por={ID_ADMIN}, c.fecha_actualizacion=NOW() "
          f"WHERE c.id_miembro={idm} AND c.anio={anio} AND c.mes={mes} AND c.id_pago IS NULL AND {INTACTA};")
    o("")
    return avisos


def main(xlsx):
    wb = openpyxl.load_workbook(xlsx, data_only=True)
    from importar_cuotas_excel import M
    out = []
    o = out.append
    o(f"-- Actualización de Finanzas desde {os.path.basename(xlsx)} · generado {dt.datetime.now():%Y-%m-%d %H:%M}")
    o("-- Datos reales: no subir a GitHub. Se puede cargar dos veces sin duplicar nada.")
    o("SET NAMES utf8mb4;")
    o("START TRANSACTION;")
    caja(wb, o)
    avisos = cuotas_web(wb, o, M)
    o("COMMIT;")
    o("")
    o("-- 3) Cuotas hasta octubre y encargados de cobro (importar_cuotas_excel.py)")
    r = subprocess.run([sys.executable, os.path.join(os.path.dirname(os.path.abspath(__file__)), "importar_cuotas_excel.py"), xlsx],
                       capture_output=True, text=True, encoding="utf-8")
    if r.returncode != 0: sys.exit(r.stderr)
    o(r.stdout)
    o("-- Resumen de la caja")
    o("SELECT tipo, COUNT(*) AS movimientos, SUM(monto) AS total FROM caja_movimiento GROUP BY tipo;")
    o("SELECT YEAR(fecha) AS anio, MONTH(fecha) AS mes, COUNT(*) AS pagos_web, SUM(monto) AS cobrado FROM pago_cuota "
      "WHERE estado='CONFIRMADO' AND fecha >= '2026-11-01' GROUP BY 1, 2;")
    for a in avisos: print("-- AVISO:", a, file=sys.stderr)
    for l in r.stderr.splitlines(): print(l, file=sys.stderr)
    sys.stdout.reconfigure(encoding="utf-8")
    print("\n".join(out))


if __name__ == "__main__":
    if len(sys.argv) != 2: sys.exit("Uso: python3 actualizar_caja.py CAJA_2026.xlsx > actualizacion_caja.sql")
    main(sys.argv[1])
