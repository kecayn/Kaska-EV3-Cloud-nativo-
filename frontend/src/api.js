import { InteractionRequiredAuthError } from '@azure/msal-browser';
import { apiRequest, API_BASE_URL } from './authConfig.js';

/** Obtiene un Access Token para la API (silencioso; si se requiere interacción, redirige). */
export async function obtenerToken(instance) {
  const account = instance.getActiveAccount();
  if (!account) throw new Error('No hay sesión activa');
  try {
    const r = await instance.acquireTokenSilent({ ...apiRequest, account });
    return r.accessToken;
  } catch (e) {
    if (e instanceof InteractionRequiredAuthError) {
      await instance.acquireTokenRedirect({ ...apiRequest, account });
    }
    throw e;
  }
}

/** Decodifica el payload del JWT SOLO para mostrar claims (la validación real la hacen API Gateway y el BFF). */
export function decodificarClaims(token) {
  try {
    const payload = token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/');
    const json = decodeURIComponent(
      atob(payload).split('').map((c) => '%' + ('00' + c.charCodeAt(0).toString(16)).slice(-2)).join(''),
    );
    return JSON.parse(json);
  } catch {
    return null;
  }
}

/**
 * Llama a AWS API Gateway (único punto de entrada del frontend) con Authorization: Bearer.
 * sinToken=true permite demostrar el rechazo 401 (prueba de seguridad).
 */
export async function llamarApi(instance, metodo, ruta, cuerpo, { sinToken = false } = {}) {
  const headers = { 'Content-Type': 'application/json' };
  if (!sinToken) headers.Authorization = `Bearer ${await obtenerToken(instance)}`;
  const inicio = performance.now();
  const res = await fetch(`${API_BASE_URL}${ruta}`, {
    method: metodo,
    headers,
    body: cuerpo ? JSON.stringify(cuerpo) : undefined,
  });
  const texto = await res.text();
  let datos;
  try { datos = texto ? JSON.parse(texto) : null; } catch { datos = texto; }
  return { status: res.status, ok: res.ok, datos, metodo, ruta, ms: Math.round(performance.now() - inicio) };
}
