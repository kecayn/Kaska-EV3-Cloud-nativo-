import { useCallback, useEffect, useMemo, useState } from 'react';
import { AuthenticatedTemplate, UnauthenticatedTemplate, useMsal, useIsAuthenticated } from '@azure/msal-react';
import { loginRequest } from './authConfig.js';
import { llamarApi, obtenerToken, decodificarClaims } from './api.js';

/* Acciones permitidas por estado (flujo EP1). La regla "no resolver sin EN_PROCESO" la aplica ms-solicitudes. */
const ACCIONES = {
  CREADA: [['ASIGNADA', 'Asignar'], ['CANCELADA', 'Cancelar']],
  ASIGNADA: [['EN_PROCESO', 'Iniciar Proceso'], ['CANCELADA', 'Cancelar']],
  EN_PROCESO: [['RESUELTA', 'Resolver'], ['CANCELADA', 'Cancelar']],
  RESUELTA: [['CERRADA', 'Cerrar Ticket'], ['EN_PROCESO', 'Reabrir']],
  CERRADA: [],
  CANCELADA: [],
};
const ESTADOS = ['ASIGNADA', 'EN_PROCESO', 'RESUELTA', 'CERRADA', 'CANCELADA'];

const MENSAJES_ERROR = {
  401: 'No autenticado: falta el token o expiró (API Gateway / BFF).',
  403: 'Acceso denegado: tu rol no permite esta operación.',
  409: 'Regla de negocio: transición de estado no permitida.',
  422: 'La categoría aún no está disponible en Solicitudes (llega por RabbitMQ).',
  502: 'El microservicio no responde (BFF no pudo llegar a él).',
  503: 'Guardado en RDS, pero el broker no confirmó el evento.',
};

export default function App() {
  const { instance, accounts } = useMsal();
  const autenticado = useIsAuthenticated();
  const cuenta = instance.getActiveAccount() || accounts[0];

  const [claims, setClaims] = useState(null);
  const [version, setVersion] = useState('v2');
  const [tab, setTab] = useState('solicitudes');
  const [aviso, setAviso] = useState(null);
  const [respuesta, setRespuesta] = useState(null);
  const [verClaims, setVerClaims] = useState(false);

  useEffect(() => {
    if (!autenticado) return;
    obtenerToken(instance).then((t) => setClaims(decodificarClaims(t))).catch(() => setClaims(null));
  }, [autenticado, instance]);

  const roles = claims?.roles || [];
  const esAdmin = roles.includes('ADMINISTRADOR');
  const esOperador = roles.includes('OPERADOR') || esAdmin;

  /** Llama a API Gateway, guarda la respuesta técnica y muestra un aviso legible. */
  const api = useCallback(async (metodo, ruta, cuerpo, { sinToken = false, silencioso = false, exito } = {}) => {
    let r;
    try {
      r = await llamarApi(instance, metodo, ruta, cuerpo, { sinToken });
    } catch (e) {
      r = { status: 'ERROR', ok: false, datos: String(e.message || e), metodo, ruta };
    }
    setRespuesta(r);
    if (!silencioso || !r.ok) {
      const detalle = r.datos?.error || r.datos?.message || (typeof r.datos === 'string' ? r.datos : '');
      setAviso(r.ok
        ? { tipo: 'ok', texto: exito || `${metodo} ${ruta} → ${r.status}`, kafka: r.datos?.kafka, eventId: r.datos?.eventId }
        : { tipo: 'error', texto: `${r.status} · ${MENSAJES_ERROR[r.status] || 'Error'}${detalle ? ' — ' + detalle : ''}` });
    }
    return r;
  }, [instance]);

  return (
    <div className="app">
      <h1>MesaTech Cloud <span className="sub">EP3 · Kafka</span></h1>

      <UnauthenticatedTemplate>
        <section className="card usuario">
          <div>
            <h2>Bienvenido(a)</h2>
            <p>Inicia sesión con tu cuenta de Microsoft Entra ID. Todas las operaciones pasan por AWS API Gateway y el BFF.</p>
            <span className="badge no">No autenticado</span>
          </div>
          <div className="botones">
            <button className="btn verde" onClick={() => instance.loginRedirect(loginRequest)}>Iniciar Sesión</button>
            <button className="btn gris" onClick={() => api('GET', '/v1/solicitudes/mias', null, { sinToken: true })}>Probar llamada SIN token</button>
          </div>
        </section>
      </UnauthenticatedTemplate>

      <AuthenticatedTemplate>
        <section className="card usuario">
          <div>
            <h2>¡Bienvenido(a), {cuenta?.name}!</h2>
            <p><b>Correo/Usuario:</b> {cuenta?.username}</p>
            <p><b>Roles:</b> {roles.length ? roles.map((r) => <span key={r} className="badge rol">{r}</span>) : <span className="badge no">sin rol asignado</span>}</p>
            <p><b>ID de Inquilino (tid):</b> {claims?.tid || cuenta?.idTokenClaims?.tid}</p>
          </div>
          <div className="botones">
            <label className="version">Versión API
              <select value={version} onChange={(e) => setVersion(e.target.value)}>
                <option value="v1">v1</option>
                <option value="v2">v2</option>
              </select>
            </label>
            <button className="btn verde" onClick={() => api('GET', '/v1/me', null, { exito: 'BFF alcanzado: el token fue validado por API Gateway y Spring Security.' })}>Probar Conexión con BFF</button>
            <button className="btn gris" onClick={() => setVerClaims(!verClaims)}>{verClaims ? 'Ocultar' : 'Ver'} claims del token</button>
            <button className="btn gris" onClick={() => api('GET', '/v1/solicitudes/mias', null, { sinToken: true })}>Llamar SIN token</button>
            <button className="btn rojo" onClick={() => instance.logoutRedirect()}>Cerrar Sesión</button>
          </div>
          {verClaims && claims && (
            <pre className="claims">{JSON.stringify({ aud: claims.aud, iss: claims.iss, scp: claims.scp, roles: claims.roles, ver: claims.ver, exp: new Date(claims.exp * 1000).toISOString() }, null, 2)}</pre>
          )}
        </section>

        <nav>
          <button className={tab === 'solicitudes' ? 'activo' : ''} onClick={() => setTab('solicitudes')}>Solicitudes</button>
          <button className={tab === 'catalogo' ? 'activo' : ''} onClick={() => setTab('catalogo')}>Catálogo</button>
          {esOperador && <button className={tab === 'kafka' ? 'activo' : ''} onClick={() => setTab('kafka')}>Panel Kafka / Operación</button>}
        </nav>
      </AuthenticatedTemplate>

      {aviso && (
        <div className={`aviso ${aviso.tipo}`}>
          <span>{aviso.texto}</span>
          {aviso.kafka && (
            <span className="kafka-chip">
              Kafka → key <b>{aviso.kafka.key ?? '-'}</b> · partición <b>{aviso.kafka.particion}</b> · offset <b>{aviso.kafka.offset}</b>
            </span>
          )}
          {aviso.eventId && <span className="kafka-chip">eventId <code>{aviso.eventId}</code></span>}
          <button className="cerrar" onClick={() => setAviso(null)}>×</button>
        </div>
      )}

      <AuthenticatedTemplate>
        {tab === 'solicitudes' && <Solicitudes api={api} version={version} esOperador={esOperador} />}
        {tab === 'catalogo' && <Catalogo api={api} version={version} esAdmin={esAdmin} />}
        {tab === 'kafka' && esOperador && <PanelKafka api={api} esAdmin={esAdmin} />}
      </AuthenticatedTemplate>

      {respuesta && (
        <details className="card tecnica">
          <summary>Respuesta técnica: {respuesta.metodo} {respuesta.ruta} → <b className={respuesta.ok ? 'ok' : 'err'}>{respuesta.status}</b> {respuesta.ms != null && `(${respuesta.ms} ms)`}</summary>
          <pre>{typeof respuesta.datos === 'string' ? respuesta.datos : JSON.stringify(respuesta.datos, null, 2)}</pre>
        </details>
      )}
    </div>
  );
}

/* ============================== SOLICITUDES ============================== */
function Solicitudes({ api, version, esOperador }) {
  const [categorias, setCategorias] = useState([]);
  const [prioridades, setPrioridades] = useState([]);
  const [lista, setLista] = useState([]);
  const [form, setForm] = useState({ titulo: '', descripcion: '', categoriaId: '', prioridadCodigo: 'ALTA' });
  const [historial, setHistorial] = useState(null);

  const nombreCategoria = useMemo(() => Object.fromEntries(categorias.map((c) => [c.categoriaId, c.nombre])), [categorias]);

  const cargarCategorias = useCallback(async () => {
    const [c, p] = await Promise.all([
      api('GET', '/v1/solicitudes/categorias', null, { silencioso: true }),
      api('GET', '/v1/solicitudes/prioridades', null, { silencioso: true }),
    ]);
    if (c.ok) setCategorias(c.datos);
    if (p.ok) setPrioridades(p.datos);
  }, [api]);

  const cargarLista = useCallback(async () => {
    const ruta = esOperador ? `/${version}/solicitudes` : `/${version}/solicitudes/mias`;
    const r = await api('GET', ruta, null, { silencioso: true });
    if (r.ok) setLista(version === 'v2' ? r.datos.items : r.datos);
  }, [api, version, esOperador]);

  useEffect(() => { cargarCategorias(); }, [cargarCategorias]);
  useEffect(() => { cargarLista(); }, [cargarLista]);

  const crear = async () => {
    const r = await api('POST', '/v1/solicitudes', { ...form, categoriaId: Number(form.categoriaId) },
      { exito: 'Solicitud creada → evento publicado en mesatech.solicitud.creada' });
    if (r.ok) {
      setForm({ ...form, titulo: '', descripcion: '' });
      setTimeout(cargarLista, 1500); // el consumidor Kafka decide la atención en segundo plano
    }
  };

  const cambiarEstado = async (id, estado) => {
    const r = await api('PATCH', `/v1/solicitudes/${id}/estado`, { estado },
      { exito: `Solicitud #${id} → ${estado}. Evento publicado en mesatech.solicitud.estado-cambiado` });
    if (r.ok) setTimeout(cargarLista, 1500);
    if (historial?.solicitud?.id === id) setTimeout(() => verHistorial(id), 1500);
  };

  const verHistorial = async (id) => {
    const r = await api('GET', `/v2/solicitudes/${id}/seguimiento`, null, { silencioso: true });
    if (r.ok) setHistorial(r.datos);
  };

  const nombrePrioridad = (codigo) => prioridades.find((p) => p.codigo === codigo)?.nombre || codigo;

  return (
    <>
      <section className="card">
        <h3>Crear Nueva Solicitud</h3>
        <div className="form-fila">
          <input placeholder="Título (ej: Sin internet en la oficina)" value={form.titulo} onChange={(e) => setForm({ ...form, titulo: e.target.value })} />
          <select value={form.categoriaId} onChange={(e) => setForm({ ...form, categoriaId: e.target.value })}>
            <option value="">— Categoría —</option>
            {categorias.map((c) => <option key={c.categoriaId} value={c.categoriaId}>{c.nombre}</option>)}
          </select>
          <select value={form.prioridadCodigo} onChange={(e) => setForm({ ...form, prioridadCodigo: e.target.value })}>
            {['ALTA', 'MEDIA', 'BAJA'].map((c) => <option key={c} value={c}>{c} · {nombrePrioridad(c)}</option>)}
          </select>
        </div>
        <div className="form-fila">
          <input placeholder="Descripción del problema (mínimo 10 caracteres)" value={form.descripcion} onChange={(e) => setForm({ ...form, descripcion: e.target.value })} />
          <button className="btn azul" disabled={!form.titulo || !form.categoriaId || !form.descripcion} onClick={crear}>Crear Ticket</button>
        </div>
        <p className="nota">
          Categorías disponibles en Solicitudes (copia recibida por RabbitMQ):{' '}
          {categorias.map((c) => <span key={c.categoriaId} className="badge ok">#{c.categoriaId} {c.nombre}</span>)}
          <button className="link" onClick={cargarCategorias}>actualizar</button>
        </p>
      </section>

      <section className="card">
        <h3>
          {esOperador ? 'Listado de Solicitudes' : 'Mis Solicitudes'} <span className="badge gris">/{version}</span>
          <button className="btn gris peq" onClick={cargarLista}>Actualizar</button>
        </h3>
        <table>
          <thead>
            <tr>
              <th>ID</th><th>Problema</th><th>Categoría</th><th>Prioridad</th><th>Estado</th>
              {version === 'v2' && <><th>Atención (T1)</th><th>Seguimiento (T2)</th></>}
              {esOperador && <th>Acciones (Roles)</th>}
            </tr>
          </thead>
          <tbody>
            {lista.length === 0 && <tr><td colSpan="9" className="vacio">Sin solicitudes</td></tr>}
            {lista.map((s) => (
              <tr key={s.id}>
                <td>{s.id}</td>
                <td>{s.titulo}</td>
                <td>{nombreCategoria[s.categoriaId] || `#${s.categoriaId}`}</td>
                <td><span className={`badge prio-${s.prioridadCodigo}`}>{s.prioridadCodigo}</span></td>
                <td><b>{s.estado}</b></td>
                {version === 'v2' && (
                  <>
                    <td><span className={`badge ${s.tipoAtencion === 'PREFERENTE' ? 'pref' : s.tipoAtencion === 'NORMAL' ? 'gris' : 'no'}`}>{s.tipoAtencion}</span></td>
                    <td>{s.ultimoSeguimiento ? <span className={`badge ${s.ultimoSeguimiento === 'SALIDA_ATENCION' ? 'ok' : 'gris'}`}>{s.ultimoSeguimiento}</span> : '—'}</td>
                  </>
                )}
                {esOperador && (
                  <td className="acciones">
                    {(ACCIONES[s.estado] || []).map(([estado, txt]) => (
                      <button key={estado} className={`mini ${estado === 'CANCELADA' ? 'rojo-txt' : ''}`} onClick={() => cambiarEstado(s.id, estado)}>{txt}</button>
                    ))}
                    <select className="mini" value="" onChange={(e) => e.target.value && cambiarEstado(s.id, e.target.value)} title="Forzar un estado (para probar la regla de negocio)">
                      <option value="">otro…</option>
                      {ESTADOS.map((e) => <option key={e} value={e}>{e}</option>)}
                    </select>
                    <button className="mini" onClick={() => verHistorial(s.id)}>Historial</button>
                  </td>
                )}
              </tr>
            ))}
          </tbody>
        </table>
      </section>

      {historial && (
        <section className="card">
          <h3>Historial Kafka de la solicitud #{historial.solicitud.id} <button className="btn gris peq" onClick={() => setHistorial(null)}>Cerrar</button></h3>
          {historial.atencion
            ? <p><b>Tópico 1 · creación:</b> <span className={`badge ${historial.atencion.tipoAtencion === 'PREFERENTE' ? 'pref' : 'gris'}`}>{historial.atencion.tipoAtencion}</span> · partición <b>{historial.atencion.particion}</b> · offset <b>{historial.atencion.offsetKafka}</b> · eventId <code>{historial.atencion.eventId}</code></p>
            : <p className="nota">Tópico 1: aún sin procesar (pendiente o rechazado).</p>}
          <table>
            <thead><tr><th>#</th><th>Estado anterior → nuevo</th><th>Resultado</th><th>Partición</th><th>Offset</th><th>eventId</th><th>Registrado (UTC)</th></tr></thead>
            <tbody>
              {historial.seguimiento.length === 0 && <tr><td colSpan="7" className="vacio">Sin cambios de estado</td></tr>}
              {historial.seguimiento.map((h, i) => (
                <tr key={h.id}>
                  <td>{i + 1}</td>
                  <td>{h.estadoAnterior} → <b>{h.estadoNuevo}</b></td>
                  <td><span className={`badge ${h.resultado === 'SALIDA_ATENCION' ? 'ok' : 'gris'}`}>{h.resultado}</span></td>
                  <td>{h.particion}</td><td>{h.offsetKafka}</td>
                  <td><code>{h.eventId}</code></td>
                  <td>{String(h.fechaRegistro).replace('T', ' ').slice(0, 19)}</td>
                </tr>
              ))}
            </tbody>
          </table>
          <p className="nota">Key = ID de la solicitud: todos sus eventos caen en la misma partición y con offsets crecientes (orden garantizado).</p>
        </section>
      )}
    </>
  );
}

/* ============================== CATÁLOGO ============================== */
function Catalogo({ api, version, esAdmin }) {
  const [categorias, setCategorias] = useState([]);
  const [prioridades, setPrioridades] = useState([]);
  const [nueva, setNueva] = useState({ nombre: '', descripcion: '' });
  const [renombre, setRenombre] = useState({ id: '1', nombre: '' });

  const cargar = useCallback(async () => {
    const [c, p] = await Promise.all([
      api('GET', `/${version}/catalogo/categorias`, null, { silencioso: true }),
      api('GET', '/v1/catalogo/prioridades', null, { silencioso: true }),
    ]);
    if (c.ok) setCategorias(version === 'v2' ? c.datos.items : c.datos);
    if (p.ok) setPrioridades(p.datos);
  }, [api, version]);

  useEffect(() => { cargar(); }, [cargar]);

  const crear = async () => {
    const r = await api('POST', '/v1/catalogo/categorias', nueva,
      { exito: `Categoría guardada en RDS Catálogo y publicada en RabbitMQ (catalogo.exchange → categoria.creada)` });
    if (r.ok) { setNueva({ nombre: '', descripcion: '' }); cargar(); }
  };

  const renombrar = async () => {
    const r = await api('PATCH', `/v1/catalogo/prioridades/${renombre.id}/nombre`, { nombre: renombre.nombre },
      { exito: 'Prioridad renombrada → evento publicado en mesatech.prioridad.nombre-cambiado' });
    if (r.ok) { setRenombre({ ...renombre, nombre: '' }); cargar(); }
  };

  return (
    <div className="grid2">
      <section className="card">
        <h3>Categorías <span className="badge gris">/{version}</span> <button className="btn gris peq" onClick={cargar}>Actualizar</button></h3>
        <table>
          <thead><tr><th>ID</th><th>Nombre</th><th>Descripción</th>{version === 'v2' && <th>Creada (UTC)</th>}</tr></thead>
          <tbody>{categorias.map((c) => (
            <tr key={c.id}><td>{c.id}</td><td>{c.nombre}</td><td>{c.descripcion}</td>
              {version === 'v2' && <td>{String(c.fechaCreacion).replace('T', ' ').slice(0, 19)}</td>}</tr>
          ))}</tbody>
        </table>
        {esAdmin ? (
          <>
            <h4>Crear categoría → RDS Catálogo + RabbitMQ</h4>
            <div className="form-fila">
              <input placeholder="Nombre (ej: Redes)" value={nueva.nombre} onChange={(e) => setNueva({ ...nueva, nombre: e.target.value })} />
              <input placeholder="Descripción" value={nueva.descripcion} onChange={(e) => setNueva({ ...nueva, descripcion: e.target.value })} />
              <button className="btn azul" disabled={nueva.nombre.trim().length < 3} onClick={crear}>Crear</button>
            </div>
          </>
        ) : <p className="nota">Solo el ADMINISTRADOR puede modificar el catálogo.</p>}
      </section>

      <section className="card">
        <h3>Prioridades</h3>
        <table>
          <thead><tr><th>ID</th><th>Código</th><th>Nombre visible</th><th>Nivel</th></tr></thead>
          <tbody>{prioridades.map((p) => (
            <tr key={p.id}><td>{p.id}</td><td><span className={`badge prio-${p.codigo}`}>{p.codigo}</span></td><td><code>"{p.nombre}"</code></td><td>{p.nivel}</td></tr>
          ))}</tbody>
        </table>
        {esAdmin && (
          <>
            <h4>Renombrar prioridad → Kafka tópico 3</h4>
            <div className="form-fila">
              <select value={renombre.id} onChange={(e) => setRenombre({ ...renombre, id: e.target.value })}>
                {prioridades.map((p) => <option key={p.id} value={p.id}>{p.id} · {p.codigo}</option>)}
              </select>
              <input placeholder='Nuevo nombre (ej: "ALTA" o "Crítica")' value={renombre.nombre} onChange={(e) => setRenombre({ ...renombre, nombre: e.target.value })} />
              <button className="btn azul" disabled={!renombre.nombre.trim()} onClick={renombrar}>Renombrar</button>
            </div>
            <p className="nota">Solo mayúsculas/espacios ("Alta" → "ALTA") = <b>CORRECCION_FORMATO</b> · otro texto ("Alta" → "Crítica") = <b>REQUIERE_REVISION</b>.</p>
          </>
        )}
      </section>
    </div>
  );
}

/* ============================== PANEL KAFKA ============================== */
function PanelKafka({ api, esAdmin }) {
  const [eventId, setEventId] = useState('');
  const [evento, setEvento] = useState(null);
  const [preferentes, setPreferentes] = useState([]);
  const [revisiones, setRevisiones] = useState([]);

  const buscar = async () => {
    setEvento(null);
    const r = await api('GET', `/v2/operacion/eventos/${encodeURIComponent(eventId.trim())}`, null,
      { exito: 'Evento encontrado en RDS Solicitudes (tabla evento_procesado)' });
    if (r.ok) setEvento(r.datos);
  };

  const cargar = useCallback(async () => {
    const p = await api('GET', '/v2/solicitudes/atencion-preferente', null, { silencioso: true });
    if (p.ok) setPreferentes(p.datos);
    if (esAdmin) {
      const r = await api('GET', '/v2/solicitudes/revisiones-prioridad', null, { silencioso: true });
      if (r.ok) setRevisiones(r.datos);
    }
  }, [api, esAdmin]);

  useEffect(() => { cargar(); }, [cargar]);

  return (
    <>
      <section className="card">
        <h3>Tópicos Kafka (3 particiones cada uno)</h3>
        <table>
          <thead><tr><th>Tópico</th><th>Key</th><th>Productor</th><th>Grupo consumidor</th><th>Regla</th></tr></thead>
          <tbody>
            <tr><td><code>mesatech.solicitud.creada</code></td><td>solicitudId</td><td>ms-solicitudes</td><td>mesatech-solicitudes-atencion</td><td>ALTA → PREFERENTE · otra → NORMAL</td></tr>
            <tr><td><code>mesatech.solicitud.estado-cambiado</code></td><td>solicitudId</td><td>ms-solicitudes</td><td>mesatech-solicitudes-seguimiento</td><td>RESUELTA/CERRADA → SALIDA_ATENCION · otro → CONTINUA_SEGUIMIENTO</td></tr>
            <tr><td><code>mesatech.prioridad.nombre-cambiado</code></td><td>prioridadId</td><td>ms-catalogo</td><td>mesatech-solicitudes-revision-prioridad</td><td>solo formato → CORRECCION_FORMATO · otro → REQUIERE_REVISION</td></tr>
            <tr><td><code>mesatech.eventos.rechazados</code></td><td>key original</td><td>listeners</td><td>—</td><td>DTO inválido (campo + motivo), sin escritura en RDS</td></tr>
          </tbody>
        </table>
        <p className="nota">Mensajes, particiones, offsets y consumer lag en <b>Kafka UI</b>: <a href="http://54.159.230.92:8085" target="_blank" rel="noreferrer">http://l54.159.230.92:8085</a> (por el túnel SSH).</p>
      </section>

      <div className="grid2">
        <section className="card">
          <h3>Buscar un evento por eventId</h3>
          <div className="form-fila">
            <input placeholder="eventId (UUID)" value={eventId} onChange={(e) => setEventId(e.target.value)} />
            <button className="btn azul" disabled={!eventId.trim()} onClick={buscar}>Buscar</button>
          </div>
          {evento && (
            <table className="ficha"><tbody>
              <tr><th>eventId</th><td><code>{evento.eventId}</code></td></tr>
              <tr><th>Tópico</th><td>{evento.topico}</td></tr>
              <tr><th>Partición / Offset</th><td>{evento.particion} / {evento.offsetKafka}</td></tr>
              <tr><th>Key</th><td>{evento.clave}</td></tr>
              <tr><th>Decisión del service</th><td><b>{evento.resultado}</b></td></tr>
              <tr><th>Procesado (UTC)</th><td>{String(evento.fechaProceso).replace('T', ' ').slice(0, 19)}</td></tr>
            </tbody></table>
          )}
          <p className="nota">Si no aparece: fue RECHAZADO por validación (ver log/tópico de rechazos) o está pendiente por lag.</p>
        </section>

        <section className="card">
          <h3>Operador: atención preferente <button className="btn gris peq" onClick={cargar}>Actualizar</button></h3>
          <table>
            <thead><tr><th>Solicitud</th><th>Prioridad</th><th>Partición</th><th>Offset</th><th>Registrado (UTC)</th></tr></thead>
            <tbody>
              {preferentes.length === 0 && <tr><td colSpan="5" className="vacio">Sin solicitudes preferentes</td></tr>}
              {preferentes.map((a) => (
                <tr key={a.id}><td>#{a.solicitudId}</td><td><span className="badge prio-ALTA">{a.prioridadCodigo}</span></td><td>{a.particion}</td><td>{a.offsetKafka}</td><td>{String(a.fechaRegistro).replace('T', ' ').slice(0, 19)}</td></tr>
              ))}
            </tbody>
          </table>
        </section>
      </div>

      {esAdmin && (
        <section className="card">
          <h3>Catálogo: revisiones de cambios de nombre de prioridad</h3>
          <table>
            <thead><tr><th>#</th><th>Prioridad</th><th>Anterior → Nuevo</th><th>Resultado</th><th>Partición</th><th>Offset</th><th>Registrado (UTC)</th></tr></thead>
            <tbody>
              {revisiones.length === 0 && <tr><td colSpan="7" className="vacio">Sin cambios registrados</td></tr>}
              {revisiones.map((r) => (
                <tr key={r.id}>
                  <td>{r.id}</td><td>{r.prioridadId}</td>
                  <td><code>"{r.nombreAnterior}"</code> → <code>"{r.nombreNuevo}"</code></td>
                  <td><span className={`badge ${r.resultado === 'REQUIERE_REVISION' ? 'pref' : 'ok'}`}>{r.resultado}</span></td>
                  <td>{r.particion}</td><td>{r.offsetKafka}</td>
                  <td>{String(r.fechaRegistro).replace('T', ' ').slice(0, 19)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </section>
      )}
    </>
  );
}
