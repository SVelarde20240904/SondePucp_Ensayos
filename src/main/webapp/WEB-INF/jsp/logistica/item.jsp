<c:set var="titulo" value="${it.nombre}"/><c:set var="menu" value="Logística"/>
<%@ include file="/WEB-INF/jsp/includes/top.jspf" %>
<section class="hero"><div class="titles"><span class="kicker">Inventario · ${it.categoriaTexto}</span><h1>${it.icono} <c:out value="${it.nombre}"/></h1>
  <p>${it.cantidad} ${it.cantidad == 1 ? 'unidad' : 'unidades'} · ${it.estadoTexto}<c:if test="${not empty it.ubicacion}"> · se guarda en <c:out value="${it.ubicacion}"/></c:if></p></div>
  <div class="actions"><a class="btn btn-secondary" href="${ctx}/logistica/inventario?cat=${it.categoria}#i${it.id}">← Inventario</a></div>
  <span class="star"></span></section>
<c:set var="grupo" value="logistica"/><c:set var="sub" value="inventario"/><%@ include file="/WEB-INF/jsp/includes/subtabs.jspf" %>

<div class="row top">
  <div class="stack grow">
    <div class="card"><h2>¿Dónde está ahora?</h2>
      <c:choose>
        <c:when test="${not empty it.custodio}">
          <p class="note info">🙋 Lo tiene <b><c:out value="${it.custodio}"/></b> desde el ${it.desdeTexto}${it.dias ge 1 ? ' ('.concat(it.dias).concat(it.dias == 1 ? ' día)' : ' días)') : ''}.</p>
          <form method="post" action="${ctx}/logistica/item" class="inline"><input type="hidden" name="_csrf" value="${sessionScope.csrf}"><input type="hidden" name="id" value="${it.id}">
            <input class="input" name="nota" maxlength="300" placeholder="Nota (opcional)" aria-label="Nota de la devolución">
            <button class="btn btn-primary btn-sm" name="action" value="devolver">Volvió a su lugar</button></form>
        </c:when>
        <c:when test="${not empty it.enEvento}"><p class="note info">📦 Salió para <a class="link" href="${ctx}/logistica/evento?id=${it.idEnEvento}#cosas"><c:out value="${it.enEvento}"/></a> y aún no vuelve.</p></c:when>
        <c:otherwise><p>En su lugar<c:if test="${not empty it.ubicacion}">: <b><c:out value="${it.ubicacion}"/></b></c:if>.</p></c:otherwise>
      </c:choose>
      <c:if test="${it.estado != 'DE_BAJA' and it.estado != 'PERDIDO'}">
        <form method="post" action="${ctx}/logistica/item" class="form-row mt"><input type="hidden" name="_csrf" value="${sessionScope.csrf}"><input type="hidden" name="id" value="${it.id}">
          <div class="field"><label for="l-quien">${empty it.custodio ? 'Se lo lleva' : 'Ahora lo tiene'}</label><select class="input" id="l-quien" name="miembro" required><option value="">— Elige —</option>
            <c:forEach var="p" items="${activos}"><option value="${p.id}" ${p.id == it.idCustodio ? 'disabled' : ''}><c:out value="${p.nombre}"/></option></c:forEach></select></div>
          <div class="field"><label for="l-nota">Nota <span class="muted">(opcional)</span></label><input class="input" id="l-nota" name="nota" maxlength="300" placeholder="Ej: para el ensayo del sábado"></div>
          <div class="field" style="align-self:end"><button class="btn btn-secondary" name="action" value="llevar">Anotar</button></div>
        </form>
      </c:if>
    </div>
    <div class="card"><h2>Historial</h2>
      <c:choose>
        <c:when test="${empty historial}"><p class="empty">Sin movimientos.</p></c:when>
        <c:otherwise><ul class="lista-ev">
          <c:forEach var="h" items="${historial}"><li><b>${h.texto}</b><c:if test="${not empty h.detalle}"> · <c:out value="${h.detalle}"/></c:if>
            <small>${h.fecha}<c:if test="${not empty h.registrador}"> · anotó <c:out value="${h.registrador}"/></c:if></small></li></c:forEach>
        </ul></c:otherwise>
      </c:choose>
    </div>
  </div>
  <div class="stack w-440">
    <form class="card" method="post" action="${ctx}/logistica/item"><input type="hidden" name="_csrf" value="${sessionScope.csrf}"><input type="hidden" name="id" value="${it.id}">
      <h2>Datos</h2>
      <%@ include file="/WEB-INF/jsp/logistica/item-campos.jspf" %>
      <div class="inline"><button class="btn btn-primary" name="action" value="guardar">Guardar</button>
        <c:if test="${puedeModerar}"><button class="btn btn-ghost btn-sm" name="action" value="eliminar" formnovalidate onclick="return confirm('¿Borrar del inventario con todo su historial? Si ya no sirve, mejor ponle «Dado de baja».')">Borrar</button></c:if></div>
      <p class="muted xs">Si ya no sirve, cambia el estado a «Dado de baja»: sale del inventario pero queda su historial.</p>
    </form>
  </div>
</div>
<%@ include file="/WEB-INF/jsp/includes/bottom.jspf" %>
