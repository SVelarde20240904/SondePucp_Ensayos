<c:set var="titulo" value="Figuras enseñadas"/><c:set var="menu" value="Figuras enseñadas"/>
<%@ include file="/WEB-INF/jsp/includes/top.jspf" %>
<form method="post" action="${ctx}/ensayos/figuras" class="stack" style="gap:24px"><input type="hidden" name="_csrf" value="${sessionScope.csrf}">
<input type="hidden" name="idEnsayo" value="${ensayo.idEnsayo}">
<section class="hero"><div class="titles"><span class="kicker">Ensayos</span><h1>¿Qué figuras se enseñaron?</h1>
  <p>${ensayo.fechaLarga} · al guardar, cada asistente puede hacer su autoevaluación del ensayo</p></div>
  <div class="actions"><button class="btn btn-primary" type="submit">Guardar y habilitar autoevaluación</button></div><span class="star"></span></section>
<c:set var="tab" value="figuras"/><%@ include file="/WEB-INF/jsp/includes/ensayo-tabs.jspf" %>

<div class="card" id="quien"><h2>¿Cómo se trabajó y quién enseñó?</h2>
  <div class="pills">
    <label class="pill"><input type="radio" name="porNiveles" value="1" ${ensayo.porNiveles ? 'checked' : ''}><span>Por niveles</span></label>
    <label class="pill"><input type="radio" name="porNiveles" value="0" ${ensayo.porNiveles ? '' : 'checked'}><span>Todos juntos, sin niveles</span></label>
  </div>
  <p class="muted small">Sin niveles: cada asistente autoevalúa todas las figuras que se vieron. Por niveles: las de la parte todos juntos + las de su nivel (y las de otro nivel si en Asistencia marcaste que también estuvo ahí).</p>
  <div class="dicto-filas" data-modo="niveles">
    <c:forEach var="lv" items="${['AZUL','VERDE','AMARILLO','ROJO']}">
      <div class="dicto-fila"><span class="inline" style="gap:6px"><sdp:chip color="${lv}"/></span>
        <div class="pills">
          <c:forEach var="m" items="${equipo}"><label class="pill sm"><input type="checkbox" name="dicto_${lv}" value="${m.idMiembro}" ${dicto[lv].contains(m.idMiembro) ? 'checked' : ''}><span><c:out value="${m.nombre}"/></span></label></c:forEach>
        </div></div>
    </c:forEach>
  </div>
  <div class="dicto-filas">
    <div class="dicto-fila"><b class="small" id="lblTodos">Parte todos juntos</b>
      <div class="pills">
        <c:forEach var="m" items="${equipo}"><label class="pill sm"><input type="checkbox" name="dicto_TODOS" value="${m.idMiembro}" ${dicto['TODOS'].contains(m.idMiembro) ? 'checked' : ''}><span><c:out value="${m.nombre}"/></span></label></c:forEach>
      </div></div>
  </div>
  <p class="muted xs">Marca a todos los que dictaron: pueden ser varios en un nivel (ej. Antony + Sergio en Rueda) y uno en varios niveles.</p>
</div>


<c:if test="${not empty sugeridas}"><div class="card"><h2>Sugeridas por el cronograma</h2><p>Las que más asistentes necesitan (márcalas abajo, en su nivel)</p>
  <div class="inline"><c:forEach var="f" items="${sugeridas}"><span class="tag info role"><c:out value="${f.figura}"/> · ${f.NAsistentes}</span></c:forEach></div></div></c:if>

<%-- Opciones de "+ Agregar otra figura": toda la matriz, por color --%>
<c:set var="opcionesFig"><option value="">+ Agregar otra figura…</option>
  <c:forEach var="col" items="${['AZUL','VERDE','AMARILLO','ROJO','SIN']}"><c:if test="${not empty porNivel[col]}">
    <optgroup label="${col == 'SIN' ? 'Sin color aún' : (col == 'AZUL' ? 'Azul' : (col == 'VERDE' ? 'Verde' : (col == 'AMARILLO' ? 'Amarillo' : 'Rojo')))}">
      <c:forEach var="f" items="${porNivel[col]}"><option value="${f.idFigura}" data-color="${fn:toLowerCase(col)}"><c:out value="${f.nombre}"/></option></c:forEach>
    </optgroup></c:if></c:forEach></c:set>

<div class="card grupo-fig" data-grupo="TODOS" style="gap:8px">
  <div class="inline"><sdp:chip color="TODOS"/><h2 style="font-family:var(--display);font-size:18px">Todos juntos</h2></div>
  <p style="margin-top:-6px" id="subTodos">Lo que se enseñó con todos los niveles juntos</p>
  <div class="lista-fig pills">
    <c:forEach var="id" items="${marcadas['TODOS']}"><c:set var="f" value="${todasFig[id]}"/><c:if test="${not empty f}">
      <label class="check-item"><input type="checkbox" name="fig_TODOS" value="${f.idFigura}" checked><c:out value="${f.nombre}"/><span class="dot ${empty f.color ? 'sin' : fn:toLowerCase(f.color)}"></span></label></c:if></c:forEach>
    <c:if test="${empty marcadas['TODOS']}"><p class="empty">Si hubo una parte con todos (ej. Carrusel), agrégala aquí.</p></c:if>
  </div>
  <select class="input input-sm agregar-fig" aria-label="Agregar figura a la parte todos juntos">${opcionesFig}</select>
</div>

<div class="grid-4" style="align-items:start">
  <c:forEach var="lv" items="${['AZUL','VERDE','AMARILLO','ROJO']}">
    <div class="card grupo-fig" data-grupo="${lv}" style="gap:8px"><div class="inline"><sdp:chip color="${lv}"/><h2 style="font-family:var(--display);font-size:18px">Nivel ${lv}</h2></div>
      <p style="margin-top:-6px">${abiertos.contains(lv) ? 'Nivel abierto hoy' : 'No se abrió hoy'}</p>
      <div class="lista-fig stack" style="gap:8px">
        <c:forEach var="f" items="${porNivel[lv]}">
          <label class="check-item"><input type="checkbox" name="fig_${lv}" value="${f.idFigura}" ${marcadas[lv].contains(f.idFigura) ? 'checked' : ''}><c:out value="${f.nombre}"/></label>
        </c:forEach>
        <%-- figuras de otro color que se enseñaron en este nivel --%>
        <c:forEach var="id" items="${marcadas[lv]}"><c:set var="f" value="${todasFig[id]}"/><c:if test="${not empty f and f.color != lv}">
          <label class="check-item"><input type="checkbox" name="fig_${lv}" value="${f.idFigura}" checked><c:out value="${f.nombre}"/><span class="dot ${empty f.color ? 'sin' : fn:toLowerCase(f.color)}" title="Figura de otro nivel"></span></label></c:if></c:forEach>
        <c:if test="${empty porNivel[lv]}"><p class="empty">Sin figuras de este color.</p></c:if>
      </div>
      <select class="input input-sm agregar-fig" aria-label="Agregar figura de otro nivel al nivel ${lv}">${opcionesFig}</select>
    </div>
  </c:forEach>
</div>
<script>
  (function () {
    var radios = document.querySelectorAll('input[name=porNiveles]');
    function modo() {
      var sin = document.querySelector('input[name=porNiveles]:checked').value === '0';
      document.querySelector('.dicto-filas[data-modo=niveles]').style.display = sin ? 'none' : '';
      document.getElementById('lblTodos').textContent = sin ? 'Enseñaron' : 'Parte todos juntos';
      document.querySelectorAll('.grupo-fig[data-grupo]').forEach(function (c) { if (c.dataset.grupo !== 'TODOS') c.style.display = sin ? 'none' : ''; });
      document.getElementById('subTodos').textContent = sin ? 'Todo el ensayo' : 'Lo que se enseñó con todos los niveles juntos';
    }
    radios.forEach(function (r) { r.addEventListener('change', modo); }); modo();
    // "+ Agregar otra figura": cualquier figura de la matriz en cualquier grupo
    document.querySelectorAll('select.agregar-fig').forEach(function (sel) {
      sel.addEventListener('change', function () {
        var id = sel.value; if (!id) return;
        var card = sel.closest('.grupo-fig'), g = card.dataset.grupo;
        var ya = card.querySelector('input[name="fig_' + g + '"][value="' + id + '"]');
        if (ya) { ya.checked = true; }
        else {
          var op = sel.options[sel.selectedIndex];
          var lab = document.createElement('label'); lab.className = 'check-item';
          var inp = document.createElement('input'); inp.type = 'checkbox'; inp.name = 'fig_' + g; inp.value = id; inp.checked = true;
          var dot = document.createElement('span'); dot.className = 'dot ' + (op.dataset.color || 'sin'); dot.title = op.parentNode.label;
          lab.appendChild(inp); lab.appendChild(document.createTextNode(op.textContent)); lab.appendChild(dot);
          card.querySelector('.lista-fig').appendChild(lab);
          var vacio = card.querySelector('.lista-fig .empty'); if (vacio) vacio.remove();
        }
        sel.value = '';
      });
    });
  })();
</script>
</form>
<%@ include file="/WEB-INF/jsp/includes/bottom.jspf" %>
