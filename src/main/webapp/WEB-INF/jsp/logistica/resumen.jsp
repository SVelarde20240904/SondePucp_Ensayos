<c:set var="titulo" value="Logística"/><c:set var="menu" value="Logística"/>
<%@ include file="/WEB-INF/jsp/includes/top.jspf" %>
<section class="hero"><div class="titles"><span class="kicker">Team Logística</span><h1>Logística</h1>
  <p>Las cosas de SDP, quién las tiene, los eventos con su plata y los planes de trabajo.</p></div>
  <div class="actions"><a class="btn btn-primary" href="${ctx}/logistica/eventos#nuevo">+ Evento</a></div>
  <span class="star"></span></section>
<c:set var="grupo" value="logistica"/><c:set var="sub" value="resumen"/><%@ include file="/WEB-INF/jsp/includes/subtabs.jspf" %>

<div class="grid-4">
  <a class="card stat" href="${ctx}/logistica/inventario"><b class="c-primary">${inv.total}</b><span>cosas en el inventario (${inv.unidades} unidades)</span></a>
  <div class="card stat"><b>${inv.enManos}</b><span>en manos de alguien ahora</span></div>
  <a class="card stat" href="${ctx}/logistica/inventario"><b class="${inv.malogrados + inv.perdidos gt 0 ? 'c-rojo' : 'c-verde'}">${inv.malogrados + inv.perdidos}</b><span>malogradas o perdidas</span></a>
  <c:choose>
    <c:when test="${porAprobar gt 0}"><div class="card stat"><b class="c-rojo">${porAprobar}</b><span>gastos o ingresos esperando a Finanzas</span></div></c:when>
    <c:otherwise><div class="card stat"><b class="c-verde">S/ ${inv.valor}</b><span>valor referencial del inventario</span></div></c:otherwise>
  </c:choose>
</div>

<div class="row top">
  <div class="stack grow">
    <form class="card" method="post" action="${ctx}/logistica/llevan" id="llevan"><input type="hidden" name="_csrf" value="${sessionScope.csrf}">
      <h2>🔊 ¿Quién se lleva las cosas?</h2>
      <p class="muted small">Después del taller o ensayo: marca qué se lleva y quién. Le sale en Pendientes hasta que lo devuelva.</p>
      <c:choose>
        <c:when test="${empty sePueden}"><p class="empty">Marca en el <a class="link" href="${ctx}/logistica/inventario">inventario</a> las cosas que se llevan después de los talleres (parlante, cables…): «Se lo lleva alguien después del taller».</p></c:when>
        <c:otherwise>
          <div class="grid-2">
            <c:forEach var="it" items="${sePueden}">
              <label class="check-item"><input type="checkbox" name="item" value="${it.id}">
                <span>${it.icono} <c:out value="${it.nombre}"/><c:if test="${not empty it.custodio}"><small class="muted"> · lo tiene <c:out value="${it.custodio}"/></small></c:if></span></label>
            </c:forEach>
          </div>
          <div class="form-row mt">
            <div class="field"><label for="ll-quien">Se lo lleva</label><select class="input" id="ll-quien" name="miembro" required><option value="">— Elige —</option>
              <c:forEach var="p" items="${activos}"><option value="${p.id}"><c:out value="${p.nombre}"/></option></c:forEach></select></div>
            <div class="field"><label for="ll-nota">Nota <span class="muted">(opcional)</span></label><input class="input" id="ll-nota" name="nota" maxlength="300" placeholder="Ej: lo trae el jueves"></div>
          </div>
          <div><button class="btn btn-primary">Anotar</button></div>
        </c:otherwise>
      </c:choose>
    </form>

    <div class="card"><h2>Quién tiene qué</h2>
      <c:choose>
        <c:when test="${empty enManos}"><p class="empty">Todo está en su lugar 👌</p></c:when>
        <c:otherwise>
          <div class="scroll-x"><table class="table"><thead><tr><th>Cosa</th><th>La tiene</th><th>Desde</th><th></th></tr></thead><tbody>
            <c:forEach var="it" items="${enManos}">
              <tr><td>${it.icono} <a href="${ctx}/logistica/item?id=${it.id}"><b><c:out value="${it.nombre}"/></b></a></td><td><c:out value="${it.custodio}"/></td>
                <td>${it.desdeTexto}<c:if test="${it.dias ge 14}"> <span class="tag warn">${it.dias} días</span></c:if></td>
                <td class="r"><form method="post" action="${ctx}/logistica/item" class="inline-form"><input type="hidden" name="_csrf" value="${sessionScope.csrf}"><input type="hidden" name="id" value="${it.id}"><input type="hidden" name="volver" value="lista">
                  <button class="btn btn-ghost btn-sm" name="action" value="devolver">Volvió</button></form></td></tr>
            </c:forEach>
          </tbody></table></div>
        </c:otherwise>
      </c:choose>
    </div>
  </div>

  <div class="stack w-440">
    <div class="card"><div class="inline" style="justify-content:space-between"><h2>Próximos eventos</h2><a class="link small" href="${ctx}/logistica/eventos">Ver todos</a></div>
      <c:choose>
        <c:when test="${empty eventos}"><p class="empty">No hay eventos planificados.</p></c:when>
        <c:otherwise><ul class="lista-ev">
          <c:forEach var="e" items="${eventos}">
            <li><a href="${ctx}/logistica/evento?id=${e.id}"><b><c:out value="${e.nombre}"/></b></a>
              <span class="tag ${e.pasado and e.estado == 'PLANIFICADO' ? 'warn' : e.tono}">${e.pasado and e.estado == 'PLANIFICADO' ? 'Falta cerrarlo' : e.estadoTexto}</span>
              <c:if test="${e.porAprobar gt 0}"><span class="tag warn">${e.porAprobar} por aprobar</span></c:if>
              <small>${e.fechaTexto}<c:if test="${not empty e.lugar}"> · <c:out value="${e.lugar}"/></c:if><c:if test="${not empty e.encargado}"> · encarga <c:out value="${e.encargado}"/></c:if></small></li>
          </c:forEach></ul></c:otherwise>
      </c:choose>
    </div>
    <div class="card"><div class="inline" style="justify-content:space-between"><h2>Planes de trabajo</h2><a class="link small" href="${ctx}/logistica/planes">Ver todos</a></div>
      <c:choose>
        <c:when test="${empty planes}"><p class="empty">No hay planes en curso.</p></c:when>
        <c:otherwise><ul class="lista-ev">
          <c:forEach var="p" items="${planes}">
            <li><a href="${ctx}/logistica/plan?id=${p.id}"><b><c:out value="${p.titulo}"/></b></a> <span class="muted small">${p.hechas}/${p.total}</span>
              <c:if test="${p.vencido}"><span class="tag warn">Se pasó la fecha</span></c:if>
              <small><span class="bar thin" style="display:block;margin:4px 0"><i style="width:${p.pct}%"></i></span>${empty p.fechaTexto ? 'Sin fecha' : 'Para el '.concat(p.fechaTexto)}<c:if test="${not empty p.responsable}"> · <c:out value="${p.responsable}"/></c:if></small></li>
          </c:forEach></ul></c:otherwise>
      </c:choose>
    </div>
    <c:if test="${not empty misTareas}">
      <div class="card"><h2>Mis tareas de esta semana</h2>
        <ul class="lista-ev"><c:forEach var="t" items="${misTareas}">
          <li><a href="${ctx}/logistica/plan?id=${t.idPlan}#tareas"><c:out value="${t.texto}"/></a><c:if test="${t.vencida}"> <span class="tag warn">Atrasada</span></c:if>
            <small><c:out value="${t.plan}"/> · ${t.fechaTexto}</small></li></c:forEach></ul>
      </div>
    </c:if>
    <div class="card"><h2>Directorio</h2><p class="small">Proveedores, lugares, ruedas y contactos de SDP. Es el mismo de RRPP: lo que agregues lo ven los dos teams.</p>
      <a class="btn btn-secondary btn-sm" href="${ctx}/rrpp/directorio?cat=PROVEEDOR">Ver proveedores y lugares</a></div>
  </div>
</div>
<%@ include file="/WEB-INF/jsp/includes/bottom.jspf" %>
