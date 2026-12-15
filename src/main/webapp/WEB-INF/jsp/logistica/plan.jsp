<c:set var="titulo" value="${p.titulo}"/><c:set var="menu" value="Logística"/>
<%@ include file="/WEB-INF/jsp/includes/top.jspf" %>
<section class="hero"><div class="titles"><span class="kicker">Plan de trabajo · ${p.estadoTexto}</span><h1><c:out value="${p.titulo}"/></h1>
  <p>${p.hechas} de ${p.total} tareas hechas${empty p.fechaTexto ? '' : ' · para el '.concat(p.fechaTexto)}<c:if test="${not empty p.responsable}"> · responsable: <c:out value="${p.responsable}"/></c:if></p></div>
  <div class="actions"><a class="btn btn-secondary" href="${ctx}/logistica/planes">← Planes</a></div>
  <span class="star"></span></section>
<c:set var="grupo" value="logistica"/><c:set var="sub" value="planes"/><%@ include file="/WEB-INF/jsp/includes/subtabs.jspf" %>

<div class="row top">
  <div class="stack grow">
    <div class="card" id="tareas"><h2>Tareas</h2>
      <div class="inline" style="gap:10px;margin-bottom:8px"><span class="bar" style="flex:1"><i style="width:${p.pct}%"></i></span><b class="small">${p.pct}%</b></div>
      <c:choose>
        <c:when test="${empty tareas}"><p class="empty">Agrega la primera tarea abajo.</p></c:when>
        <c:otherwise>
          <ul class="tareas">
            <c:forEach var="t" items="${tareas}">
              <li class="${t.hecha ? 'hecha' : ''}"><form method="post" action="${ctx}/logistica/plan"><input type="hidden" name="_csrf" value="${sessionScope.csrf}"><input type="hidden" name="id" value="${p.id}"><input type="hidden" name="tarea" value="${t.id}">
                <button class="tcheck" name="action" value="${t.hecha ? 'desmarcar' : 'marcar'}" aria-label="${t.hecha ? 'Desmarcar' : 'Marcar como hecha'}">${t.hecha ? '☑' : '☐'}</button>
                <span><c:out value="${t.texto}"/>
                  <small class="muted" style="display:block">${empty t.responsable ? 'Sin responsable' : t.responsable}${empty t.fechaTexto ? '' : ' · '.concat(t.fechaTexto)}${t.hecha ? ' · '.concat(t.hechaTexto) : ''}
                    <c:if test="${t.vencida}"><b class="c-rojo"> · atrasada</b></c:if><c:if test="${t.pronto}"><b class="c-primary"> · ya toca</b></c:if></small></span>
                <button class="btn btn-ghost btn-sm" name="action" value="borrarTarea" aria-label="Borrar tarea" onclick="return confirm('¿Borrar esta tarea?')">✕</button></form>
                <c:if test="${not t.hecha}"><details class="small" style="margin:2px 0 6px 34px"><summary class="muted">Editar</summary>
                  <form method="post" action="${ctx}/logistica/plan" class="form-row" style="margin-top:6px"><input type="hidden" name="_csrf" value="${sessionScope.csrf}"><input type="hidden" name="id" value="${p.id}"><input type="hidden" name="tarea" value="${t.id}">
                    <div class="field"><input class="input" name="texto" maxlength="200" value="${fn:escapeXml(t.texto)}" aria-label="Tarea" required></div>
                    <div class="field"><select class="input" name="responsable" aria-label="Responsable"><option value="">— Nadie —</option>
                      <c:forEach var="m" items="${equipo}"><option value="${m.id}" ${m.id == t.idResponsable ? 'selected' : ''}><c:out value="${m.nombre}"/></option></c:forEach></select></div>
                    <div class="field"><input class="input" type="date" name="fechaTarea" value="${t.fechaInput}" aria-label="Fecha"></div>
                    <div class="field"><button class="btn btn-secondary btn-sm" name="action" value="editarTarea">Guardar</button></div>
                  </form></details></c:if>
              </li>
            </c:forEach>
          </ul>
        </c:otherwise>
      </c:choose>
      <form method="post" action="${ctx}/logistica/plan" class="form-row mt"><input type="hidden" name="_csrf" value="${sessionScope.csrf}"><input type="hidden" name="id" value="${p.id}">
        <div class="field" style="flex:2"><label for="t-texto">Nueva tarea</label><input class="input" id="t-texto" name="texto" maxlength="200" placeholder="Ej: Comprar el chocolate" required></div>
        <div class="field"><label for="t-resp">Quién</label><select class="input" id="t-resp" name="responsable"><option value="">— Nadie —</option>
          <c:forEach var="m" items="${equipo}"><option value="${m.id}"><c:out value="${m.nombre}"/></option></c:forEach></select></div>
        <div class="field"><label for="t-fecha">Para</label><input class="input" type="date" id="t-fecha" name="fechaTarea"></div>
        <div class="field" style="align-self:end"><button class="btn btn-primary" name="action" value="tarea">Agregar</button></div>
      </form>
    </div>
  </div>
  <div class="stack w-440">
    <div class="card"><h2>Estado</h2>
      <div class="inline">
        <c:forEach var="op" items="${['TERMINADO','ACTIVO','ARCHIVADO']}">
          <c:if test="${p.estado != op}">
            <form method="post" action="${ctx}/logistica/plan" class="inline-form"><input type="hidden" name="_csrf" value="${sessionScope.csrf}"><input type="hidden" name="id" value="${p.id}"><input type="hidden" name="estado" value="${op}">
              <button class="btn ${op == 'TERMINADO' ? 'btn-primary' : 'btn-ghost'} btn-sm" name="action" value="estado">${op == 'TERMINADO' ? '✓ Terminado' : (op == 'ACTIVO' ? 'Volver a en curso' : 'Archivar')}</button></form>
          </c:if>
        </c:forEach>
      </div>
      <c:if test="${not empty p.evento}"><p class="small mt">Evento: <a class="link" href="${ctx}/logistica/evento?id=${p.idEvento}"><c:out value="${p.evento}"/></a></p></c:if>
    </div>
    <form class="card" method="post" action="${ctx}/logistica/plan"><input type="hidden" name="_csrf" value="${sessionScope.csrf}"><input type="hidden" name="id" value="${p.id}">
      <h2>Datos</h2>
      <div class="field"><label for="p-titulo">Título</label><input class="input" id="p-titulo" name="titulo" maxlength="120" value="${fn:escapeXml(p.titulo)}" required></div>
      <div class="form-row">
        <div class="field"><label for="p-resp">Responsable</label><select class="input" id="p-resp" name="responsable"><option value="">— Nadie —</option>
          <c:forEach var="m" items="${equipo}"><option value="${m.id}" ${m.id == p.idResponsable ? 'selected' : ''}><c:out value="${m.nombre}"/></option></c:forEach></select></div>
        <div class="field"><label for="p-fecha">Fecha límite</label><input class="input" type="date" id="p-fecha" name="fechaLimite" value="${p.fechaLimite}"></div>
      </div>
      <div class="field"><label for="p-ev">Evento</label><select class="input" id="p-ev" name="evento"><option value="">— Ninguno —</option>
        <c:forEach var="e" items="${eventosCortos}"><option value="${e.id}" ${e.id == p.idEvento ? 'selected' : ''}><c:out value="${e.nombre}"/></option></c:forEach></select></div>
      <div class="field"><label for="p-desc">Objetivo</label><textarea class="input" id="p-desc" name="descripcion" rows="3" maxlength="3000"><c:out value="${p.descripcion}"/></textarea></div>
      <div class="inline"><button class="btn btn-primary" name="action" value="guardar">Guardar</button>
        <c:if test="${puedeModerar}"><button class="btn btn-ghost btn-sm" name="action" value="eliminar" formnovalidate onclick="return confirm('¿Borrar el plan con todas sus tareas?')">Borrar plan</button></c:if></div>
    </form>
  </div>
</div>
<%@ include file="/WEB-INF/jsp/includes/bottom.jspf" %>
