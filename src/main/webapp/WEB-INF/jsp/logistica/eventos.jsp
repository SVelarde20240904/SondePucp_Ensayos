<c:set var="titulo" value="Eventos de SDP"/><c:set var="menu" value="Logística"/>
<%@ include file="/WEB-INF/jsp/includes/top.jspf" %>
<section class="hero"><div class="titles"><span class="kicker">Team Logística</span><h1>Eventos de SDP</h1>
  <p>Chocolatadas, aniversarios, presentaciones… Cada evento lleva lo que salió del casillero y su plata: los gastos e ingresos pasan a la caja cuando Finanzas los aprueba.</p></div>
  <span class="star"></span></section>
<c:set var="grupo" value="logistica"/><c:set var="sub" value="eventos"/><%@ include file="/WEB-INF/jsp/includes/subtabs.jspf" %>

<div class="inline"><a class="pill-link${verTodos ? '' : ' on'}" href="${ctx}/logistica/eventos">Próximos y por cerrar</a><a class="pill-link${verTodos ? ' on' : ''}" href="${ctx}/logistica/eventos?todos=1">Todos</a></div>

<div class="row top">
  <div class="stack grow">
    <c:choose>
      <c:when test="${empty eventos}"><div class="card"><p class="empty">${verTodos ? 'Todavía no hay eventos.' : 'No hay eventos próximos. Crea uno con el formulario.'}</p></div></c:when>
      <c:otherwise>
        <c:forEach var="e" items="${eventos}">
          <article class="card">
            <div class="inline" style="justify-content:space-between;align-items:flex-start">
              <div><h2 style="margin:0"><a href="${ctx}/logistica/evento?id=${e.id}"><c:out value="${e.nombre}"/></a></h2>
                <p class="muted small" style="margin:4px 0 0">${e.fechaTexto}${empty e.horaTexto ? '' : ' · '.concat(e.horaTexto)}<c:if test="${not empty e.lugar}"> · <c:out value="${e.lugar}"/></c:if></p></div>
              <span class="tag ${e.pasado and e.estado == 'PLANIFICADO' ? 'warn' : e.tono}">${e.pasado and e.estado == 'PLANIFICADO' ? 'Falta cerrarlo' : e.estadoTexto}</span>
            </div>
            <div class="kmeta">
              <span class="tag neutral">${e.tipoTexto}</span>
              <c:if test="${not empty e.encargado}"><span class="tag info">Encarga: <c:out value="${e.encargado}"/></span></c:if>
              <span class="tag ${e.balanceTono}">Balance: S/ ${e.balanceTexto}</span>
              <c:if test="${not empty e.presupuesto}"><span class="tag ${e.pctPresupuesto gt 100 ? 'bad' : 'neutral'}">Gastado S/ ${e.gastadoTexto} de S/ ${e.presupuestoTexto}</span></c:if>
              <c:if test="${e.porAprobar gt 0}"><span class="tag warn">${e.porAprobar} por aprobar en Finanzas</span></c:if>
              <c:if test="${e.sinVolver gt 0}"><span class="tag warn">${e.sinVolver} cosa${e.sinVolver == 1 ? '' : 's'} sin volver</span></c:if>
            </div>
          </article>
        </c:forEach>
      </c:otherwise>
    </c:choose>
  </div>
  <div class="stack w-440">
    <form class="card" method="post" action="${ctx}/logistica/eventos" id="nuevo"><input type="hidden" name="_csrf" value="${sessionScope.csrf}">
      <h2>Nuevo evento</h2>
      <c:set var="e" value="${null}"/><%@ include file="/WEB-INF/jsp/logistica/evento-campos.jspf" %>
      <label class="setting"><span>Crear su plan de trabajo con las tareas típicas<small class="muted" style="display:block">Lugar, presupuesto, compras, casillero, fotos, rendir gastos…</small></span>
        <span class="switch"><input type="checkbox" name="conPlan" checked><span></span></span></label>
      <div><button class="btn btn-primary" name="action" value="crear">Crear evento</button></div>
      <p class="muted xs">¿Ya pasó (como la chocolatada)? Créalo igual con su fecha: después registras lo que se gastó y Finanzas lo aprueba. Si en la caja ya había movimientos con ese mismo nombre de proyecto, se enlazan solos.</p>
    </form>
  </div>
</div>
<%@ include file="/WEB-INF/jsp/includes/bottom.jspf" %>
