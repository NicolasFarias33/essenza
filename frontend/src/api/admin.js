const API_URL = import.meta.env.VITE_API_URL || 'http://localhost:8080';
const TOKEN_KEY = 'essenza_admin_token';

export const SESION_VENCIDA = 'essenza:sesion-vencida';

export const haySesion = () => sessionStorage.getItem(TOKEN_KEY) !== null;
export const cerrarSesion = () => sessionStorage.removeItem(TOKEN_KEY);

// Devuelve null si pudo entrar, o el mensaje de error para mostrar.
export async function iniciarSesion(password) {
  try {
    const response = await fetch(`${API_URL}/api/admin/login`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ password })
    });
    if (response.status === 401) return 'Contraseña incorrecta';
    if (response.status === 429) return 'Demasiados intentos. Esperá un minuto y probá de nuevo.';
    if (!response.ok) return 'No se pudo iniciar sesión. Intentá de nuevo.';
    const { token } = await response.json();
    sessionStorage.setItem(TOKEN_KEY, token);
    return null;
  } catch (error) {
    console.error('Error al iniciar sesión:', error);
    return 'Error de conexión con el servidor.';
  }
}

// fetch para las operaciones de administración: agrega el token de la sesión.
export async function adminFetch(ruta, opciones = {}) {
  const response = await fetch(`${API_URL}${ruta}`, {
    ...opciones,
    headers: { ...opciones.headers, Authorization: `Bearer ${sessionStorage.getItem(TOKEN_KEY)}` }
  });
  if (response.status === 401) {
    cerrarSesion();
    window.dispatchEvent(new Event(SESION_VENCIDA));
    throw new Error('Sesión vencida');
  }
  return response;
}
