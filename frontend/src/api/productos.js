const API_URL = import.meta.env.VITE_API_URL || 'http://localhost:8080';

let enCurso = null;

// Si ya hay una consulta en curso la comparte: el catálogo y el carrito la piden al mismo tiempo.
export function obtenerProductos() {
  enCurso ??= fetch(`${API_URL}/api/productos`)
    .then(response => {
      if (!response.ok) throw new Error(`Error ${response.status}`);
      return response.json();
    })
    .finally(() => { enCurso = null; });
  return enCurso;
}
