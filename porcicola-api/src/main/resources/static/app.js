/* ============================================================
   Porcícola — cliente web del CRUD
   La interfaz se arma sola a partir de GET /api/meta, por eso
   funciona igual para las 14 tablas.
   ============================================================ */
'use strict';

const API = '/api';

const state = {
  meta: [],          // tablas (de /api/meta)
  tabla: null,       // tabla activa
  page: 0,
  size: 10,
  q: '',
  totalPaginas: 0,
  editId: null,      // null = creando
  deleteId: null,
  opciones: {}       // cache de listas desplegables por slug
};

let toastTimer = null;
let buscarTimer = null;

const $ = id => document.getElementById(id);

// ───────────────────── Utilidades ─────────────────────

function esc(v) {
  return String(v ?? '').replace(/[&<>"']/g, c =>
    ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
}

function mostrarToast(msg, tipo = 'info', ms = 4000) {
  const t = $('toast');
  t.className = `toast ${tipo}`;
  t.textContent = msg;
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => t.classList.add('hidden'), ms);
}

async function api(path, opciones = {}) {
  const resp = await fetch(API + path, {
    headers: { 'Content-Type': 'application/json' },
    ...opciones
  });
  let data = null;
  try { data = await resp.json(); } catch (e) { /* sin cuerpo */ }
  if (!resp.ok) {
    throw new Error((data && data.mensaje) || `Error HTTP ${resp.status}`);
  }
  return data;
}

function nombreCampo(col) {
  const s = col.replace(/_/g, ' ');
  return s.charAt(0).toUpperCase() + s.slice(1);
}

function formatoValor(col, v) {
  if (v === null || v === undefined || v === '') return '<span class="muted">—</span>';
  if (col.type === 'BOOL') {
    return `<span class="badge ${v ? 'badge-active' : 'badge-inactive'}">${v ? 'Sí' : 'No'}</span>`;
  }
  if (col.type === 'TIMESTAMP') return esc(String(v).replace('T', ' ').slice(0, 16));
  const s = String(v);
  return s.length > 60 ? `<span title="${esc(s)}">${esc(s.slice(0, 57))}…</span>` : esc(s);
}

// ───────────────────── Arranque ─────────────────────

async function iniciar() {
  try {
    state.meta = await api('/meta');
    $('statusDot').className = 'status-dot online';
    $('statusLabel').textContent = 'API conectada';
  } catch (e) {
    $('statusDot').className = 'status-dot offline';
    $('statusLabel').textContent = 'Sin conexión';
    mostrarToast('No se pudo conectar con la API: ' + e.message, 'error', 8000);
    return;
  }

  $('tabs').innerHTML = state.meta
    .map(t => `<button class="tab" data-slug="${t.slug}">${esc(t.label)}</button>`).join('');
  $('tabs').addEventListener('click', e => {
    const b = e.target.closest('.tab');
    if (b) seleccionarTabla(b.dataset.slug);
  });

  $('busqueda').addEventListener('input', () => {
    clearTimeout(buscarTimer);
    buscarTimer = setTimeout(() => { state.q = $('busqueda').value.trim(); cargar(0); }, 300);
  });
  $('pageSize').addEventListener('change', () => { state.size = +$('pageSize').value; cargar(0); });
  $('btnRecargar').addEventListener('click', () => { state.opciones = {}; cargar(state.page); });
  $('btnNuevo').addEventListener('click', () => abrirForm(null));

  $('btnPrimera').addEventListener('click', () => cargar(0));
  $('btnAnterior').addEventListener('click', () => cargar(state.page - 1));
  $('btnSiguiente').addEventListener('click', () => cargar(state.page + 1));
  $('btnUltima').addEventListener('click', () => cargar(state.totalPaginas - 1));

  $('registroForm').addEventListener('submit', guardar);
  $('btnCerrarForm').addEventListener('click', cerrarForm);
  $('btnCancelarForm').addEventListener('click', cerrarForm);
  $('btnCancelarEliminar').addEventListener('click', cerrarEliminar);
  $('btnConfirmarEliminar').addEventListener('click', ejecutarEliminacion);

  // Delegación de eventos para los botones de cada fila
  $('tableBody').addEventListener('click', e => {
    const b = e.target.closest('button[data-accion]');
    if (!b) return;
    const id = +b.dataset.id;
    if (b.dataset.accion === 'editar') abrirForm(id);
    if (b.dataset.accion === 'eliminar') pedirEliminar(id);
  });

  seleccionarTabla(state.meta[0].slug);
}

function seleccionarTabla(slug) {
  state.tabla = state.meta.find(t => t.slug === slug);
  state.q = '';
  $('busqueda').value = '';
  document.querySelectorAll('.tab').forEach(b => b.classList.toggle('active', b.dataset.slug === slug));
  $('tituloTabla').textContent = state.tabla.label;
  cargar(0);
}

// ───────────────────── Listado ─────────────────────

async function cargar(pagina) {
  const t = state.tabla;
  state.page = Math.max(0, pagina);
  $('spinner').classList.remove('hidden');
  $('tableWrap').style.display = 'none';
  $('emptyState').classList.add('hidden');
  $('pagination').style.display = 'none';

  try {
    const qs = `?page=${state.page}&size=${state.size}` + (state.q ? `&q=${encodeURIComponent(state.q)}` : '');
    const data = await api(`/${t.slug}${qs}`);
    if (t !== state.tabla) return;           // el usuario cambió de pestaña mientras cargaba
    state.totalPaginas = data.totalPaginas;
    await resolverEtiquetas(t, data.datos);
    renderTabla(t, data.datos);
    renderPaginacion(data);
  } catch (e) {
    mostrarToast(e.message, 'error');
  } finally {
    $('spinner').classList.add('hidden');
  }
}

/** Para las llaves foráneas muestra "nombre (id)" en vez de solo el número. */
async function resolverEtiquetas(t, filas) {
  for (const c of t.columns) {
    if (c.ref && filas.some(f => f[c.name] != null)) await cargarOpciones(c.ref);
  }
}

async function cargarOpciones(slug) {
  if (!state.opciones[slug]) state.opciones[slug] = await api(`/${slug}/opciones`);
  return state.opciones[slug];
}

function etiquetaFk(c, v) {
  const op = (state.opciones[c.ref] || []).find(o => o.id === v);
  return op ? `${op.label} (#${v})` : String(v);
}

function renderTabla(t, filas) {
  const cols = t.columns.filter(c => !c.hidden && c.type !== 'JSON');
  $('tableHead').innerHTML = '<tr>' + cols.map(c => `<th>${esc(nombreCampo(c.name))}</th>`).join('') + '<th>Acciones</th></tr>';

  if (!filas.length) {
    $('emptyState').classList.remove('hidden');
    return;
  }

  $('tableBody').innerHTML = filas.map(f => {
    const id = f[t.pk];
    const celdas = cols.map(c => {
      const v = f[c.name];
      if (c.ref && v != null) return `<td>${esc(etiquetaFk(c, v))}</td>`;
      return `<td>${formatoValor(c, v)}</td>`;
    }).join('');
    return `<tr>${celdas}<td class="acciones">
      <button class="btn-icon-edit" data-accion="editar" data-id="${id}" title="Editar">&#9998;</button>
      <button class="btn-icon-delete" data-accion="eliminar" data-id="${id}" title="Eliminar">&#128465;</button>
    </td></tr>`;
  }).join('');
  $('tableWrap').style.display = 'block';
}

function renderPaginacion(d) {
  if (d.totalRegistros === 0) return;
  $('pagination').style.display = 'flex';
  $('pagInfo').textContent = `${d.totalRegistros} registro(s)`;
  $('pagActual').textContent = `Página ${d.paginaActual + 1} de ${d.totalPaginas}`;
  $('btnPrimera').disabled = $('btnAnterior').disabled = d.esPrimera;
  $('btnSiguiente').disabled = $('btnUltima').disabled = d.esUltima;
}

// ───────────────────── Crear / editar ─────────────────────

async function abrirForm(id) {
  const t = state.tabla;
  state.editId = id;
  let fila = {};

  try {
    if (id !== null) fila = (await api(`/${t.slug}/${id}`)).datos;
    for (const c of t.columns) if (c.ref) await cargarOpciones(c.ref);
  } catch (e) {
    mostrarToast(e.message, 'error');
    return;
  }

  $('formModalTitle').textContent = (id === null ? 'Nuevo registro — ' : `Editar #${id} — `) + t.label;
  $('formCampos').innerHTML = t.columns
    .filter(c => !c.readOnly)
    .map(c => campoHtml(c, fila[c.name], id === null))
    .join('');
  $('formModalOverlay').classList.remove('hidden');
  const primero = $('formCampos').querySelector('input, select, textarea');
  if (primero) primero.focus();
}

function campoHtml(c, valor, creando) {
  const idc = 'f_' + c.name;
  const obligatorio = c.required && !(c.hidden && !creando);
  const label = `<label for="${idc}">${esc(nombreCampo(c.name))}${obligatorio ? ' <span class="required">*</span>' : ''}</label>`;
  const req = obligatorio ? 'required' : '';
  const v = valor ?? '';
  let input;

  if (c.ref) {
    const ops = state.opciones[c.ref] || [];
    input = `<select id="${idc}" name="${c.name}" class="input-form" ${req}>
      <option value="">— Seleccionar —</option>` +
      ops.map(o => `<option value="${o.id}" ${o.id === valor ? 'selected' : ''}>${esc(o.label)} (#${o.id})</option>`).join('') +
      `</select>`;
  } else if (c.allowed) {
    input = `<select id="${idc}" name="${c.name}" class="input-form" ${req}>
      <option value="">— Seleccionar —</option>` +
      c.allowed.map(a => `<option ${a === valor ? 'selected' : ''}>${esc(a)}</option>`).join('') + `</select>`;
  } else if (c.type === 'BOOL') {
    input = `<select id="${idc}" name="${c.name}" class="input-form">
      <option value="">—</option>
      <option value="true" ${valor === true ? 'selected' : ''}>Sí</option>
      <option value="false" ${valor === false ? 'selected' : ''}>No</option></select>`;
  } else if (c.type === 'DATE') {
    input = `<input type="date" id="${idc}" name="${c.name}" class="input-form" value="${esc(v)}" ${req} />`;
  } else if (c.type === 'INT') {
    input = `<input type="number" step="1" id="${idc}" name="${c.name}" class="input-form" value="${esc(v)}" ${req} />`;
  } else if (c.type === 'DECIMAL') {
    input = `<input type="number" step="0.01" id="${idc}" name="${c.name}" class="input-form" value="${esc(v)}" ${req} />`;
  } else if (c.type === 'JSON') {
    return `<div class="form-group full-width">${label}
      <textarea id="${idc}" name="${c.name}" class="input-form textarea-form" rows="3" placeholder='[]'>${esc(v)}</textarea></div>`;
  } else if (c.hidden) {   // contraseña
    const ph = creando ? '' : 'Dejar vacío para no cambiarla';
    input = `<input type="password" id="${idc}" name="${c.name}" class="input-form" autocomplete="new-password" placeholder="${ph}" ${req} />`;
  } else if (c.maxLength === null && c.type === 'TEXT') {
    return `<div class="form-group full-width">${label}
      <textarea id="${idc}" name="${c.name}" class="input-form textarea-form" rows="3">${esc(v)}</textarea></div>`;
  } else {
    const max = c.maxLength ? `maxlength="${c.maxLength}"` : '';
    input = `<input type="text" id="${idc}" name="${c.name}" class="input-form" value="${esc(v)}" ${max} ${req} />`;
  }
  return `<div class="form-group">${label}${input}</div>`;
}

async function guardar(ev) {
  ev.preventDefault();
  const t = state.tabla;
  const body = {};

  for (const c of t.columns.filter(c => !c.readOnly)) {
    const el = $('f_' + c.name);
    if (!el) continue;
    let v = el.value;
    if (v === '') {
      // Al editar, vacío = limpiar el campo (excepto contraseña: se omite para no cambiarla)
      if (c.hidden) continue;
      body[c.name] = null;
      continue;
    }
    if (c.type === 'BOOL') v = v === 'true';
    else if (c.type === 'INT') v = parseInt(v, 10);
    else if (c.type === 'DECIMAL') v = parseFloat(v);
    else if (c.type === 'JSON') {
      try { JSON.parse(v); } catch (e) { mostrarToast(`'${c.name}' no es un JSON válido.`, 'error'); return; }
    }
    body[c.name] = v;
  }

  $('btnGuardar').disabled = true;
  try {
    const editando = state.editId !== null;
    const r = await api(editando ? `/${t.slug}/${state.editId}` : `/${t.slug}`, {
      method: editando ? 'PUT' : 'POST',
      body: JSON.stringify(body)
    });
    mostrarToast(r.mensaje, 'success');
    cerrarForm();
    state.opciones = {};
    cargar(editando ? state.page : 0);
  } catch (e) {
    mostrarToast(e.message, 'error', 6000);
  } finally {
    $('btnGuardar').disabled = false;
  }
}

function cerrarForm() {
  $('formModalOverlay').classList.add('hidden');
}

// ───────────────────── Eliminar ─────────────────────

function pedirEliminar(id) {
  state.deleteId = id;
  $('modalBody').innerHTML = `¿Eliminar el registro <strong>#${id}</strong> de <strong>${esc(state.tabla.label)}</strong>?<br/>Esta acción no se puede deshacer.`;
  $('modalOverlay').classList.remove('hidden');
}

function cerrarEliminar() {
  $('modalOverlay').classList.add('hidden');
  state.deleteId = null;
}

async function ejecutarEliminacion() {
  const t = state.tabla;
  const id = state.deleteId;
  cerrarEliminar();
  try {
    const r = await api(`/${t.slug}/${id}`, { method: 'DELETE' });
    mostrarToast(r.mensaje, 'success');
    state.opciones = {};
    // si se borró el último de la página, retroceder una
    cargar(state.page);
  } catch (e) {
    mostrarToast(e.message, 'error', 7000);
  }
}

document.addEventListener('keydown', e => {
  if (e.key === 'Escape') { cerrarForm(); cerrarEliminar(); }
});

iniciar();
