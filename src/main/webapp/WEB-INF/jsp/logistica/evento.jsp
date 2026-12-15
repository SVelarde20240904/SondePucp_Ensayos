<c:set var="titulo" value="${e.nombre}"/><c:set var="menu" value="Logística"/>
<%@ include file="/WEB-INF/jsp/includes/top.jspf" %>
<section class="hero"><div class="titles"><span class="kicker">Evento · ${e.tipoTexto} · ${e.estadoTexto}</span><h1><c:out value="${e.nombre}"/></h1>
  <p>${e.fechaTexto}${empty e.horaTexto ? '' : ' · '.concat(e.horaTexto)}<c:if test="${not empty e.lugar}"> · <c:out value="${e.lugar}"/></c:if><c:if test="${not empty e.encargado}"> · encarga <c:out value="${e.encargado}"/></c:if></p></div>
  <div class="actions"><a class="btn btn-secondary" href="${ctx}/logistica/eventos">← Eventos</a></div>
  <span class="star"></span></section>
<c:set var="grupo" value="logistica"/><c:set var="sub" value="eventos"/><%@ include file="/WEB-INF/jsp/includes/subtabs.jspf" %>

<c:if test="${e.pasado and e.estado == 'PLANIFICADO'}">
  <div class="note warn">Este evento ya pasó. Si se hizo, márcalo como realizado; después devuelve lo que salió del casillero y registra los gastos e ingresos.</div>
</c:if>

<div class="grid-4">
  <div class="card stat"><b class="c-rojo">S/ ${e.gastadoTexto}</b><span>gastado (en la caja)${empty e.presupuesto ? '' : ' de S/ '.concat(e.presupuestoTexto).concat(' presupuestados')}</span>
    <c:if test="${not empty e.pctPresupuesto}"><span class="bar thin ${e.pctPresupuesto gt 100 ? 'rojo' : ''}" style="margin-top:6px"><i style="width:${e.pctPresupuesto gt 100 ? 100 : e.pctPresupuesto}%"></i></span></c:if></div>
  <div class="card stat"><b class="c-verde">S/ ${e.ingresadoTexto}</b><span>ingresos${empty e.metaIngreso ? '' : ' de S/ '.concat(e.metaIngresoTexto).concat(' esperados')}</span></div>
  <div class="card stat"><b class="${e.balanceTono == 'bad' ? 'c-rojo' : (e.balanceTono == 'ok' ? 'c-verde' : '')}">S/ ${e.balanceTexto}</b><span>${e.balance lt 0 ? 'le costó a SDP' : 'le dejó a SDP'}</span></div>
  <div class="card stat"><b class="${e.porAprobar gt 0 ? 'c-rojo' : ''}">${e.porAprobar}</b><span>por aprobar en Finanzas</span></div>
</div>

<div class="row top">
  <div class="stack grow">
    <div class="card" id="plata"><h2>💸 Gastos e ingresos</h2>
      <p class="muted small">Regístralos aquí con su boleta o captura: le llegan a Finanzas, que los aprueba y pasan a la caja enlazados a este evento.</p>
      <c:if test="${not empty caja}">
        <h3 class="small">En la caja</h3>
        <div class="scroll-x"><table class="table"><thead><tr><th>Fecha</th><th>Concepto</th><th class="r">Monto</th><c:if test="${puedeCaja}"><th></th></c:if></tr></thead><tbody>
          <c:forEach var="k" items="${caja}"><tr><td>${k.fechaTexto}</td><td><c:out value="${k.concepto}"/><small><c:out value="${k.categoria}"/></small></td>
            <td class="r"><b class="${k.tipo == 'INGRESO' ? 'c-verde' : 'c-rojo'}">${k.tipo == 'INGRESO' ? '+' : '−'} S/ ${k.montoTexto}</b></td>
            <c:if test="${puedeCaja}"><td class="r"><form method="post" action="${ctx}/logistica/evento" class="inline-form"><input type="hidden" name="_csrf" value="${sessionScope.csrf}"><input type="hidden" name="id" value="${e.id}"><input type="hidden" name="caja" value="${k.id}">
              <button class="btn btn-ghost btn-sm" name="action" value="soltar" title="Soltar del evento (sigue en la caja)">Soltar</button></form></td></c:if></tr></c:forEach>
        </tbody></table></div>
      </c:if>
      <c:if test="${not empty movs}">
        <h3 class="small">Registrado por Logística</h3>
        <div class="scroll-x"><table class="table"><thead><tr><th>Concepto</th><th class="r">Monto</th><th>Estado</th><th></th></tr></thead><tbody>
          <c:forEach var="x" items="${movs}"><tr><td><c:out value="${x.concepto}"/><small>${x.fechaTexto} · <c:out value="${x.categoria}"/><c:if test="${not empty x.pagadoPor}"> · ${x.tipo == 'GASTO' ? 'pagó' : 'recibió'} <c:out value="${x.pagadoPor}"/></c:if>
              <c:if test="${not empty x.comprobante}"> · <a href="${fn:escapeXml(x.comprobante)}" target="_blank" rel="noopener noreferrer">comprobante ↗</a></c:if></small></td>
            <td class="r"><b class="${x.tipo == 'INGRESO' ? 'c-verde' : 'c-rojo'}">${x.tipo == 'INGRESO' ? '+' : '−'} S/ ${x.montoTexto}</b></td>
            <td><span class="tag ${x.tono}">${x.estadoTexto}</span><c:if test="${not empty x.nota}"><small class="c-rojo"><c:out value="${x.nota}"/> (<c:out value="${x.revisor}"/>)</small></c:if></td>
            <td class="r"><div class="inline" style="justify-content:flex-end">
              <c:if test="${puedeCaja and x.estado == 'PENDIENTE'}"><form method="post" action="${ctx}/finanzas/caja" class="inline-form"><input type="hidden" name="_csrf" value="${sessionScope.csrf}"><input type="hidden" name="idEvMov" value="${x.id}">
                <button class="btn btn-primary btn-sm" name="action" value="aprobarEv">✓ Aprobar</button></form></c:if>
              <c:if test="${puedeModerar or x.idRegistrador == yo}"><form method="post" action="${ctx}/logistica/evento" class="inline-form"><input type="hidden" name="_csrf" value="${sessionScope.csrf}"><input type="hidden" name="id" value="${e.id}"><input type="hidden" name="mov" value="${x.id}">
                <button class="btn btn-ghost btn-sm" name="action" value="borrarMov" title="Borrar" onclick="return confirm('¿Borrar este registro?')">✕</button></form></c:if></div></td></tr></c:forEach>
        </tbody></table></div>
      </c:if>
      <c:if test="${empty caja and empty movs}"><p class="empty">Todavía no hay gastos ni ingresos.</p></c:if>

      <form method="post" action="${ctx}/logistica/evento" class="stack mt"><input type="hidden" name="_csrf" value="${sessionScope.csrf}"><input type="hidden" name="id" value="${e.id}">
        <h3 class="small">Registrar</h3>
        <div class="pills"><label class="pill"><input type="radio" name="tipo" value="GASTO" checked><span>Gasto</span></label><label class="pill"><input type="radio" name="tipo" value="INGRESO"><span>Ingreso</span></label></div>
        <div class="form-row">
          <div class="field"><label for="m-fecha">Fecha</label><input class="input" type="date" id="m-fecha" name="fecha" value="${e.pasado ? e.fecha : hoy}" required></div>
          <div class="field"><label for="m-monto">Monto (S/)</label><input class="input" id="m-monto" name="monto" inputmode="decimal" placeholder="Ej: 45.90" required></div>
        </div>
        <div class="field"><label for="m-concepto">Concepto</label><input class="input" id="m-concepto" name="concepto" maxlength="200" placeholder="Ej: Chocolate y panetones (Makro)" required></div>
        <div class="form-row">
          <div class="field"><label for="m-cat">Categoría</label><select class="input" id="m-cat" name="categoria">
            <optgroup label="Gastos"><c:forEach var="k" items="${catGasto}"><option value="${k}" ${k == 'Eventos' ? 'selected' : ''}>${k}</option></c:forEach></optgroup>
            <optgroup label="Ingresos"><c:forEach var="k" items="${catIngreso}"><c:if test="${k != 'Eventos'}"><option value="${k}">${k}</option></c:if></c:forEach></optgroup></select></div>
          <div class="field"><label for="m-pago">¿Quién pagó o recibió? <span class="muted">(opcional)</span></label><input class="input" id="m-pago" name="pagadoPor" maxlength="80" placeholder="Ej: Sergio (reembolsar)"></div>
        </div>
        <div class="field"><label for="m-comp">Link de la boleta o captura <span class="muted">(opcional, Drive del grupo)</span></label><input class="input" type="url" id="m-comp" name="comprobante" maxlength="500" placeholder="https://drive.google.com/…"></div>
        <div><button class="btn btn-primary" name="action" value="mov">Registrar para Finanzas</button></div>
      </form>

      <c:if test="${puedeCaja and not empty cajaSueltos}">
        <form method="post" action="${ctx}/logistica/evento" class="inline mt"><input type="hidden" name="_csrf" value="${sessionScope.csrf}"><input type="hidden" name="id" value="${e.id}">
          <select class="input" name="caja" aria-label="Movimiento de la caja para enlazar" style="flex:1;min-width:0"><option value="">Finanzas: enlazar un movimiento que ya está en la caja…</option>
            <c:forEach var="k" items="${cajaSueltos}"><option value="${k.id}">${k.fechaTexto} · ${k.tipo == 'INGRESO' ? '+' : '−'} S/ ${k.montoTexto} · <c:out value="${k.concepto}"/></option></c:forEach></select>
          <button class="btn btn-secondary btn-sm" name="action" value="enlazar">Enlazar</button></form>
      </c:if>
    </div>

    <div class="card" id="cosas"><h2>📦 Lo que salió del casillero</h2>
      <c:choose>
        <c:when test="${empty cosas}"><p class="empty">No se ha sacado nada para este evento.</p></c:when>
        <c:otherwise>
          <ul class="tareas">
            <c:forEach var="it" items="${cosas}">
              <li class="${it.devuelto ? 'hecha' : ''}"><form method="post" action="${ctx}/logistica/evento"><input type="hidden" name="_csrf" value="${sessionScope.csrf}"><input type="hidden" name="id" value="${e.id}"><input type="hidden" name="item" value="${it.id}">
                <span>${it.icono} <a href="${ctx}/logistica/item?id=${it.id}"><c:out value="${it.nombre}"/></a>${it.cantidad gt 1 ? ' × '.concat(it.cantidad) : ''}<c:if test="${not empty it.nota}"> · <small class="muted"><c:out value="${it.nota}"/></small></c:if></span>
                <c:choose>
                  <c:when test="${it.devuelto}"><small class="tag ok">Volvió</small></c:when>
                  <c:otherwise><button class="btn btn-secondary btn-sm" name="action" value="volvio">Volvió</button>
                    <button class="btn btn-ghost btn-sm" name="action" value="quitarItem" title="No salió (quitar)">✕</button></c:otherwise>
                </c:choose></form></li>
            </c:forEach>
          </ul>
          <c:if test="${e.sinVolver gt 1}"><form method="post" action="${ctx}/logistica/evento"><input type="hidden" name="_csrf" value="${sessionScope.csrf}"><input type="hidden" name="id" value="${e.id}">
            <button class="btn btn-ghost btn-sm" name="action" value="todoVolvio">Todo volvió al casillero</button></form></c:if>
        </c:otherwise>
      </c:choose>
      <c:if test="${e.estado != 'CANCELADO'}">
        <form method="post" action="${ctx}/logistica/evento" class="form-row mt"><input type="hidden" name="_csrf" value="${sessionScope.csrf}"><input type="hidden" name="id" value="${e.id}">
          <div class="field"><label for="s-item">Sale del casillero</label><select class="input" id="s-item" name="item" required><option value="">— Elige —</option>
            <c:forEach var="it" items="${inventario}"><option value="${it.id}">${it.icono} <c:out value="${it.nombre}"/>${it.cantidad gt 1 ? ' ('.concat(it.cantidad).concat(')') : ''}</option></c:forEach></select></div>
          <div class="field" style="max-width:110px"><label for="s-cant">Cantidad</label><input class="input" type="number" id="s-cant" name="cantidad" min="1" value="1"></div>
          <div class="field" style="align-self:end"><button class="btn btn-secondary" name="action" value="sacar">Agregar</button></div>
        </form>
        <c:if test="${empty inventario}"><p class="muted xs">Primero agrega las cosas al <a class="link" href="${ctx}/logistica/inventario">inventario</a>.</p></c:if>
      </c:if>
    </div>

    <div class="card"><div class="inline" style="justify-content:space-between"><h2>🧰 Plan de trabajo</h2>
      <a class="btn btn-ghost btn-sm" href="${ctx}/logistica/planes?evento=${e.id}#nuevo">+ Plan</a></div>
      <c:choose>
        <c:when test="${empty planes}"><p class="empty">Sin plan de trabajo. Crea uno para repartir las tareas.</p></c:when>
        <c:otherwise><ul class="lista-ev"><c:forEach var="p" items="${planes}">
          <li><a href="${ctx}/logistica/plan?id=${p.id}"><b><c:out value="${p.titulo}"/></b></a> <span class="muted small">${p.hechas}/${p.total} tareas</span> <span class="tag ${p.tono}">${p.estadoTexto}</span>
            <small><span class="bar thin" style="display:block;margin:4px 0"><i style="width:${p.pct}%"></i></span></small></li></c:forEach></ul></c:otherwise>
      </c:choose>
    </div>
  </div>

  <div class="stack w-440">
    <div class="card"><h2>Estado</h2>
      <div class="inline">
        <c:forEach var="op" items="${['REALIZADO','PLANIFICADO','CANCELADO']}">
          <c:if test="${e.estado != op}">
            <form method="post" action="${ctx}/logistica/evento" class="inline-form"><input type="hidden" name="_csrf" value="${sessionScope.csrf}"><input type="hidden" name="id" value="${e.id}"><input type="hidden" name="estado" value="${op}">
              <button class="btn ${op == 'REALIZADO' ? 'btn-primary' : 'btn-ghost'} btn-sm" name="action" value="estado" onclick="${op == 'CANCELADO' ? 'return confirm(&quot;¿Cancelar el evento?&quot;)' : ''}">${op == 'REALIZADO' ? '✓ Se realizó' : (op == 'PLANIFICADO' ? 'Volver a planificado' : 'Cancelar evento')}</button></form>
          </c:if>
        </c:forEach>
      </div>
    </div>
    <form class="card" method="post" action="${ctx}/logistica/evento"><input type="hidden" name="_csrf" value="${sessionScope.csrf}"><input type="hidden" name="id" value="${e.id}">
      <h2>Datos del evento</h2>
      <%@ include file="/WEB-INF/jsp/logistica/evento-campos.jspf" %>
      <div class="inline"><button class="btn btn-primary" name="action" value="guardar">Guardar</button>
        <c:if test="${puedeModerar}"><button class="btn btn-ghost btn-sm" name="action" value="eliminar" formnovalidate onclick="return confirm('¿Borrar el evento? Lo que está en la caja se queda, sin evento.')">Borrar evento</button></c:if></div>
    </form>
    <c:if test="${not empty e.descripcion}"><div class="card"><h2>Descripción</h2><p class="small" style="white-space:pre-line"><c:out value="${e.descripcion}"/></p></div></c:if>
  </div>
</div>
<%@ include file="/WEB-INF/jsp/includes/bottom.jspf" %>
