<c:set var="titulo" value="Planes de trabajo"/><c:set var="menu" value="Logística"/>
<%@ include file="/WEB-INF/jsp/includes/top.jspf" %>
<section class="hero"><div class="titles"><span class="kicker">Team Logística</span><h1>Planes de trabajo</h1>
  <p>Divide el trabajo en tareas con responsable y fecha. A cada uno le salen sus tareas en Pendientes.</p></div>
  <span class="star"></span></section>
<c:set var="grupo" value="logistica"/><c:set var="sub" value="planes"/><%@ include file="/WEB-INF/jsp/includes/subtabs.jspf" %>

<div class="inline"><a class="pill-link${verTodos ? '' : ' on'}" href="${ctx}/logistica/planes">En curso</a><a class="pill-link${verTodos ? ' on' : ''}" href="${ctx}/logistica/planes?todos=1">Todos</a></div>

<div class="row top">
  <div class="stack grow">
    <c:choose>
      <c:when test="${empty planes}"><div class="card"><p class="empty">${verTodos ? 'Todavía no hay planes.' : 'No hay planes en curso. Crea uno con el formulario.'}</p></div></c:when>
      <c:otherwise>
        <c:forEach var="p" items="${planes}">
          <article class="card">
            <div class="inline" style="justify-content:space-between;align-items:flex-start">
              <div><h2 style="margin:0"><a href="${ctx}/logistica/plan?id=${p.id}"><c:out value="${p.titulo}"/></a></h2>
                <p class="muted small" style="margin:4px 0 0">${empty p.fechaTexto ? 'Sin fecha límite' : 'Para el '.concat(p.fechaTexto)}<c:if test="${not empty p.responsable}"> · <c:out value="${p.responsable}"/></c:if></p></div>
              <span class="tag ${p.vencido ? 'warn' : p.tono}">${p.vencido ? 'Se pasó la fecha' : p.estadoTexto}</span>
            </div>
            <div class="inline" style="gap:10px"><span class="bar" style="flex:1"><i style="width:${p.pct}%"></i></span><b class="small">${p.hechas}/${p.total}</b></div>
            <c:if test="${not empty p.evento}"><div class="kmeta"><a class="tag info" href="${ctx}/logistica/evento?id=${p.idEvento}">Evento: <c:out value="${p.evento}"/></a></div></c:if>
          </article>
        </c:forEach>
      </c:otherwise>
    </c:choose>
  </div>
  <div class="stack w-440">
    <form class="card" method="post" action="${ctx}/logistica/planes" id="nuevo"><input type="hidden" name="_csrf" value="${sessionScope.csrf}">
      <h2>Nuevo plan</h2>
      <div class="field"><label for="p-titulo">Título</label><input class="input" id="p-titulo" name="titulo" maxlength="120" placeholder="Ej: Ordenar el casillero" required></div>
      <div class="form-row">
        <div class="field"><label for="p-resp">Responsable</label><select class="input" id="p-resp" name="responsable"><option value="">— Nadie —</option>
          <c:forEach var="m" items="${equipo}"><option value="${m.id}" ${m.id == yo ? 'selected' : ''}><c:out value="${m.nombre}"/></option></c:forEach></select></div>
        <div class="field"><label for="p-fecha">Fecha límite <span class="muted">(opcional)</span></label><input class="input" type="date" id="p-fecha" name="fechaLimite"></div>
      </div>
      <div class="field"><label for="p-ev">Evento <span class="muted">(opcional)</span></label><select class="input" id="p-ev" name="evento"><option value="">— Ninguno —</option>
        <c:forEach var="e" items="${eventosCortos}"><option value="${e.id}" ${e.id == eventoPre ? 'selected' : ''}><c:out value="${e.nombre}"/></option></c:forEach></select></div>
      <div class="field"><label for="p-desc">Objetivo <span class="muted">(opcional)</span></label><textarea class="input" id="p-desc" name="descripcion" rows="2" maxlength="3000" placeholder="Qué se quiere lograr"></textarea></div>
      <label class="setting"><span>Empezar con las tareas típicas de un evento</span><span class="switch"><input type="checkbox" name="tipicas" ${empty eventoPre ? '' : 'checked'}><span></span></span></label>
      <div><button class="btn btn-primary" name="action" value="crear">Crear plan</button></div>
    </form>
  </div>
</div>
<%@ include file="/WEB-INF/jsp/includes/bottom.jspf" %>
