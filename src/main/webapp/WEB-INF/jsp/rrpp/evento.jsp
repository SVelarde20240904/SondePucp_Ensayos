<c:set var="titulo" value="${e.nuevo ? 'Nuevo evento' : e.nombre}"/><c:set var="menu" value="RRPP"/>
<%@ include file="/WEB-INF/jsp/includes/top.jspf" %>
<section class="hero"><div class="titles"><span class="kicker"><a href="${ctx}/agenda">← Agenda de casino</a></span>
  <h1><c:choose><c:when test="${e.nuevo}">${e.tipo == 'FIJO' ? 'Nuevo evento fijo' : 'Nuevo evento'}</c:when><c:otherwise><c:out value="${e.nombre}"/></c:otherwise></c:choose></h1>
  <p><c:choose><c:when test="${e.nuevo and e.tipo == 'FIJO'}">Algo que se repite: una rueda que se baila todos los domingos, una noche de casino el primer viernes del mes…</c:when>
    <c:when test="${e.nuevo}">Algo que pasa una sola vez: un festival, un taller abierto, un aniversario de otra rueda…</c:when>
    <c:otherwise>${e.tipo == 'FIJO' ? e.repeticion : e.fechaTexto} · ${e.horario}</c:otherwise></c:choose></p></div>
  <span class="star"></span></section>
<c:set var="grupo" value="rrpp"/><c:set var="sub" value="agenda"/><%@ include file="/WEB-INF/jsp/includes/subtabs.jspf" %>

<div class="row top">
  <form class="card grow" method="post" action="${ctx}/agenda/evento"><input type="hidden" name="_csrf" value="${sessionScope.csrf}">
    <c:if test="${not e.nuevo}"><input type="hidden" name="id" value="${e.id}"></c:if>
    <div class="pills">
      <label class="pill"><input type="radio" name="tipo" value="FIJO" ${e.tipo == 'FIJO' ? 'checked' : ''}><span>Se repite</span></label>
      <label class="pill"><input type="radio" name="tipo" value="UNICO" ${e.tipo != 'FIJO' ? 'checked' : ''}><span>Una sola vez</span></label>
    </div>
    <div class="field"><label for="nombre">Nombre</label><input class="input" id="nombre" name="nombre" maxlength="120" required value="<c:out value='${e.nombre}'/>" placeholder="Ej: Rueda del Parque Kennedy"></div>
    <div class="form-row solo-fijo">
      <div class="field"><label for="diaSemana">Día</label><select class="input" id="diaSemana" name="diaSemana">
        <c:forEach begin="1" end="7" var="i"><option value="${i}" ${e.diaSemana == i ? 'selected' : ''}>${dias[i]}</option></c:forEach></select></div>
      <div class="field"><label for="semanaMes">¿Cada cuánto?</label><select class="input" id="semanaMes" name="semanaMes">
        <option value="">Todas las semanas</option>
        <c:forEach var="o" items="1:El primero del mes,2:El segundo del mes,3:El tercero del mes,4:El cuarto del mes,5:El último del mes">
          <c:set var="k" value="${fn:substringBefore(o, ':')}"/><option value="${k}" ${e.semanaMes == k ? 'selected' : ''}>${fn:substringAfter(o, ':')}</option></c:forEach></select></div>
    </div>
    <div class="field solo-unico"><label for="fecha">Fecha</label><input class="input" type="date" id="fecha" name="fecha" value="${e.fechaIso}"></div>
    <div class="form-row">
      <div class="field"><label for="horaInicio">Desde</label><input class="input" type="time" id="horaInicio" name="horaInicio" value="${e.horaInicioIso}"></div>
      <div class="field"><label for="horaFin">Hasta <span class="muted">(opcional)</span></label><input class="input" type="time" id="horaFin" name="horaFin" value="${e.horaFinIso}"></div>
    </div>
    <div class="field"><label for="idContacto">Rueda o academia del directorio <span class="muted">(opcional)</span></label>
      <select class="input" id="idContacto" name="idContacto"><option value="">— Ninguna —</option>
        <c:forEach var="k" items="${contactos}"><option value="${k.id}" ${e.idContacto == k.id ? 'selected' : ''}><c:out value="${k.nombre}"/></option></c:forEach></select>
      <span class="muted xs">Si no pones link de Maps, se ubica donde está la rueda en el directorio.</span></div>
    <div class="field"><label for="lugar">Lugar</label><input class="input" id="lugar" name="lugar" maxlength="200" value="<c:out value='${e.lugar}'/>" placeholder="Ej: Parque Kennedy, Miraflores (frente a la iglesia)"></div>
    <div class="field"><label for="linkMapa">Google Maps <span class="muted">(link o coordenadas)</span></label>
      <input class="input" id="linkMapa" name="linkMapa" maxlength="500" value="${fn:escapeXml(e.linkMapa)}" placeholder="https://maps.app.goo.gl/… o -12.1211, -77.0297">
      <c:if test="${not e.nuevo}"><span class="xs ${e.ubicado ? 'muted' : ''}" style="${e.ubicado ? '' : 'color:var(--rojo)'}">${e.ubicado ? '📍 Sale en el mapa' : 'Todavía no sale en el mapa: pega el link de Google Maps o las coordenadas.'}</span></c:if></div>
    <div class="form-row">
      <div class="field"><label for="organizador">Organiza <span class="muted">(opcional)</span></label><input class="input" id="organizador" name="organizador" maxlength="120" value="<c:out value='${e.organizador}'/>" placeholder="Ej: Casino Lima"></div>
      <div class="field"><label for="costo">Costo <span class="muted">(opcional)</span></label><input class="input" id="costo" name="costo" maxlength="80" value="<c:out value='${e.costo}'/>" placeholder="Ej: Libre · S/ 10"></div>
    </div>
    <div class="field"><label for="linkInfo">Link de info <span class="muted">(Instagram, Facebook…)</span></label><input class="input" type="url" id="linkInfo" name="linkInfo" maxlength="500" value="${fn:escapeXml(e.linkInfo)}" placeholder="https://www.instagram.com/…"></div>
    <div class="field"><label for="notas">Notas <span class="muted">(opcional)</span></label><textarea class="input" id="notas" name="notas" rows="3" maxlength="500" placeholder="Ej: se baila más tarde, llevar agua, nivel intermedio…"><c:out value="${e.notas}"/></textarea></div>
    <div class="inline"><button class="btn btn-primary" name="action" value="${e.nuevo ? 'crear' : 'guardar'}">${e.nuevo ? 'Agregar a la agenda' : 'Guardar'}</button>
      <a class="btn btn-ghost" href="${ctx}/agenda">Volver</a></div>
  </form>
  <c:if test="${not e.nuevo}">
  <div class="stack w-440">
    <div class="card"><h2>Opciones</h2>
      <form method="post" action="${ctx}/agenda/evento" class="inline"><input type="hidden" name="_csrf" value="${sessionScope.csrf}"><input type="hidden" name="id" value="${e.id}">
        <c:choose><c:when test="${e.activo}"><button class="btn btn-secondary btn-sm" name="action" value="desactivar">Ocultar de la agenda</button></c:when>
          <c:otherwise><button class="btn btn-primary btn-sm" name="action" value="activar">Volver a mostrar</button></c:otherwise></c:choose>
        <c:if test="${puedeModerar}"><button class="btn btn-ghost btn-sm" name="action" value="eliminar" onclick="return confirm('¿Eliminar este evento? No se puede deshacer.')">Eliminar</button></c:if>
      </form>
      <p class="muted xs">Ocultar sirve cuando una rueda deja de bailarse por un tiempo: se puede volver a mostrar.</p>
    </div>
  </div>
  </c:if>
</div>
<script>
(function () {
  function mostrar() {
    var fijo = document.querySelector('input[name=tipo][value=FIJO]').checked;
    document.querySelectorAll('.solo-fijo').forEach(function (x) { x.style.display = fijo ? '' : 'none'; });
    document.querySelectorAll('.solo-unico').forEach(function (x) { x.style.display = fijo ? 'none' : ''; });
    document.getElementById('fecha').required = !fijo;
  }
  document.querySelectorAll('input[name=tipo]').forEach(function (r) { r.addEventListener('change', mostrar); });
  mostrar();
})();
</script>
<%@ include file="/WEB-INF/jsp/includes/bottom.jspf" %>
