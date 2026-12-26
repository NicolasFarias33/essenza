const API_URL = import.meta.env.VITE_API_URL || 'http://localhost:8080';

// Devuelve la respuesta, o lanza un Error con el mensaje para mostrarle al cliente.
async function pedir(ruta, opciones) {
  let response;
  try {
    response = await fetch(`${API_URL}${ruta}`, opciones);
  } catch (error) {
    console.error('Falló la conexión con el backend:', error);
    throw new Error('Error de conexión con el servidor.');
  }
  const datos = await response.json().catch(() => ({}));
  if (!response.ok) {
    const error = new Error(datos.mensaje || 'Ocurrió un error. Intentá de nuevo.');
    error.status = response.status;
    throw error;
  }
  return datos;
}

const enviar = (ruta, cuerpo) => pedir(ruta, {
  method: 'POST',
  headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify(cuerpo)
});

export const crearPedido = (pedido) => enviar('/api/pedidos', pedido);

// { mercadoPago, qr }: qué medios online están configurados.
export const obtenerMedios = () => pedir('/api/pagos/medios');

// medio: 'MERCADO_PAGO' devuelve { checkoutUrl }, 'QR' devuelve { qr }.
export const iniciarPago = (codigo, medio) => enviar(`/api/pagos/${codigo}`, { medio });

export const consultarPago = (codigo) => pedir(`/api/pagos/${codigo}`);
