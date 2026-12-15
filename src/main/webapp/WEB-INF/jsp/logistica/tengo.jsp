<c:set var="titulo" value="Lo que tengo de SDP"/><c:set var="menu" value="Pendientes"/>
<%@ include file="/WEB-INF/jsp/includes/top.jspf" %>
<section class="hero"><div class="titles"><span class="kicker">Mi espacio · Logística</span><h1>Lo que tengo de SDP</h1>
  <p>Las cosas de SDP que están contigo y tus tareas de los planes de trabajo.</p></div>
  <span class="star"></span></section>

<div class="grid-2">
  <div class="card"><h2>📦 Cosas de SDP</h2>
    <c:choose>
      <c:when test="${empty items}"><p class="empty">No tienes nada de SDP a tu nombre 👌</p></c:when>
      <c:otherwise>
        <ul class="lista-ev">
          <c:forEach var="it" items="${items}">
            <li><b>${it.icono} <c:out value="${it.nombre}"/></b>${it.cantidad gt 1 ? ' × '.concat(it.cantidad) : ''}
              <small>Lo tienes desde el ${it.desdeTexto}<c:if test="${not empty it.ubicacion}"> · normalmente va en <c:out value="${it.ubicacion}"/></c:if></small>
              <form method="post" action="${ctx}/tengo" class="inline" style="flex-basis:100%"><input type="hidden" name="_csrf" value="${sessionScope.csrf}"><input type="hidden" name="item" value="${it.id}">
                <button class="btn btn-primary btn-sm" name="action" value="devolver">Ya lo devolví</button>
                <select class="input input-sm" name="miembro" aria-label="A quién se lo pasaste" style="flex:1;min-width:0"><option value="">Se lo pasé a…</option>
                  <c:forEach var="p" items="${activos}"><c:if test="${p.id != yo}"><option value="${p.id}"><c:out value="${p.nombre}"/></option></c:if></c:forEach></select>
                <button class="btn btn-ghost btn-sm" name="action" value="pasar">Anotar</button>
              </form></li>
          </c:forEach>
        </ul>
      </c:otherwise>
    </c:choose>
  </div>
  <div class="card"><h2>🧰 Mis tareas</h2>
    <c:choose>
      <c:when test="${empty tareas}"><p class="empty">No tienes tareas pendientes.</p></c:when>
      <c:otherwise>
        <ul class="tareas">
          <c:forEach var="t" items="${tareas}">
            <li><form method="post" action="${ctx}/tengo"><input type="hidden" name="_csrf" value="${sessionScope.csrf}"><input type="hidden" name="tarea" value="${t.id}">
              <button class="tcheck" name="action" value="marcar" aria-label="Marcar como hecha">☐</button>
              <span><c:out value="${t.texto}"/><small class="muted" style="display:block"><c:out value="${t.plan}"/>${empty t.fechaTexto ? '' : ' · para el '.concat(t.fechaTexto)}<c:if test="${t.vencida}"><b class="c-rojo"> · atrasada</b></c:if></small></span></form></li>
          </c:forEach>
        </ul>
      </c:otherwise>
    </c:choose>
  </div>
</div>
<%@ include file="/WEB-INF/jsp/includes/bottom.jspf" %>
