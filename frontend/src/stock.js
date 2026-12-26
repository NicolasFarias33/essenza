// Un producto con el stock vacío se vende sin límite.

export const llegoAlTope = ({ stock, cantidad }) => stock != null && cantidad >= stock;

export const superaElStock = ({ stock, cantidad }) => stock != null && cantidad > stock;

// Al menos una unidad, y no más de las que hay.
export const limitarCantidad = (cantidad, stock) => Math.max(1, Math.min(cantidad, stock ?? Infinity));

// Qué decirle al cliente que no puede sumar más unidades, o null si todavía puede.
export function avisoDeStock(item) {
  if (!llegoAlTope(item)) return null;
  if (item.stock === 0) return 'Sin stock';
  return item.stock === 1 ? 'Solo queda 1 unidad' : `Solo quedan ${item.stock} unidades`;
}
