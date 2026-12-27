export const SESION_VENCIDA = 'essenza:sesion-vencida';

// La sesión vive en una cookie HttpOnly que el backend fija al iniciar sesión:
// el JavaScript no puede leerla ni guardarla en storage.

// true si la cookie que trajo el navegador sigue siendo una sesión válida.
export async function verificarSesion() {
  try {
    const response = await fetch('/api/admin/sesion');
    return response.ok;
  } catch (error) {
    console.error('Error al verificar la sesión:', error);
    return false;
  }
}

export async function cerrarSesion() {
  try {
    await fetch('/api/admin/logout', { method: 'POST' });
  } catch (error) {
    // Aunque falle el pedido de logout, la sesión local ya se da por cerrada.
    console.error('Error al cerrar sesión:', error);
  }
}

// Devuelve null si pudo entrar, o el mensaje de error para mostrar.
export async function iniciarSesion(password) {
  try {
    const response = await fetch('/api/admin/login', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ password })
    });
    if (response.status === 401) return 'Contraseña incorrecta';
    if (response.status === 429) return 'Demasiados intentos. Esperá un minuto y probá de nuevo.';
    if (!response.ok) return 'No se pudo iniciar sesión. Intentá de nuevo.';
    return null;
  } catch (error) {
    console.error('Error al iniciar sesión:', error);
    return 'Error de conexión con el servidor.';
  }
}

// fetch para las operaciones de administración: la sesión viaja en la cookie HttpOnly.
// El header anti-CSRF va después del spread para que ningún llamada lo pueda quitar.
export async function adminFetch(ruta, opciones = {}) {
  const response = await fetch(ruta, {
    ...opciones,
    headers: { ...opciones.headers, 'X-Essenza-Admin': '1' }
  });
  if (response.status === 401) {
    cerrarSesion();
    window.dispatchEvent(new Event(SESION_VENCIDA));
    throw new Error('Sesión vencida');
  }
  return response;
}