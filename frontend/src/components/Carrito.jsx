import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useCart } from '../context/CartContext';
import { crearPedido, iniciarPago, obtenerMedios } from '../api/pagos';
import { avisoDeStock, llegoAlTope, superaElStock } from '../stock';

export default function PantallaCarrito() {
  const { cart, cartTotal, cartCount, updateQuantity, removeFromCart, clearCart, cargarProductos } = useCart();
  const [tipoEntrega, setTipoEntrega] = useState('RETIRO_LOCAL');
  const [loading, setLoading] = useState(false);
  const [pedidoConfirmado, setPedidoConfirmado] = useState(null); // ← nuevo estado
  const [cliente, setCliente] = useState({ nombre: '', email: '', telefono: '', domicilio: '' });
  const [error, setError] = useState('');
  const [medios, setMedios] = useState({ mercadoPago: false, qr: false });
  const [medioElegido, setMedioElegido] = useState(null);
  const navigate = useNavigate();

  useEffect(() => {
    // Si falla, el cliente puede comprar igual y acordar el pago
    obtenerMedios().then(setMedios).catch(() => {});
  }, []);

  useEffect(() => {
    cargarProductos();
  }, [cargarProductos]);

  const faltaStock = cart.some(superaElStock);
  const medioPago = medioElegido ?? (medios.mercadoPago ? 'MERCADO_PAGO' : 'ACORDAR');
  const opcionesPago = [
    medios.mercadoPago && {
      valor: 'MERCADO_PAGO', nombre: 'Mercado Pago', detalle: 'Tarjeta, dinero en cuenta o efectivo'
    },
    medios.qr && {
      valor: 'QR', nombre: 'Código QR', detalle: 'Lo mostramos en esta pantalla para escanearlo con otro celular'
    },
    { valor: 'ACORDAR', nombre: 'Acordar el pago', detalle: 'Te contactamos para coordinarlo' }
  ].filter(Boolean);

  const esEnvio = tipoEntrega === 'ENVIO_DOMICILIO';

  const handleClienteChange = (e) => {
    setCliente({ ...cliente, [e.target.name]: e.target.value });
  };

  const procesarCompra = async (e) => {
    e.preventDefault();
    setError('');
    setLoading(true);

    const payload = {
      tipoEntrega: tipoEntrega,
      medioPago,
      cliente: { ...cliente, domicilio: esEnvio ? cliente.domicilio : null },
      carrito: cart.map(item => ({
        productoId: item.id,
        cantidad: item.cantidad
      }))
    };

    try {
      const pedidoGuardado = await crearPedido(payload);
      if (medioPago === 'ACORDAR') {
        setPedidoConfirmado(pedidoGuardado); // ← guardamos el pedido para mostrarlo
      } else {
        await irAPagar(pedidoGuardado.codigoPago);
      }
      clearCart();
    } catch (error) {
      setError(error.message);
    } finally {
      setLoading(false);
      cargarProductos(); // El stock cambió con esta compra, o con la de otro que se adelantó
    }
  };

  // El pedido ya está guardado: si algo falla, se reintenta el pago desde su página.
  const irAPagar = async (codigo) => {
    try {
      const { checkoutUrl, qr } = await iniciarPago(codigo, medioPago);
      // Primero la página del pedido, para que "Atrás" en Mercado Pago vuelva a ella
      navigate(`/pago/${codigo}`, { state: { qr } });
      if (checkoutUrl) window.location.assign(checkoutUrl);
    } catch (error) {
      navigate(`/pago/${codigo}`, { state: { error: error.message } });
    }
  };

  // Si hay un pedido confirmado, mostramos la confirmación elegante
  if (pedidoConfirmado) {
    return (
      <div className="card border-0 shadow-lg rounded-3 p-5 text-center" style={{ backgroundColor: 'var(--essenza-card-bg)', color: '#fff' }}>
        <div className="mb-4">
          <span style={{ fontSize: '3rem', color: 'var(--essenza-gold)' }}>✨</span>
        </div>
        <h2 className="h3 mb-3" style={{ fontFamily: 'var(--font-titles)', color: 'var(--essenza-gold)' }}>
          ¡Pedido Confirmado!
        </h2>
        <p className="lead mb-4">
          Tu pedido <strong>#{pedidoConfirmado.id}</strong> por <strong>${pedidoConfirmado.total.toLocaleString('es-AR')}</strong> fue registrado con éxito.
        </p>
        <p className="text-muted small mb-4">
          {pedidoConfirmado.tipoEntrega === 'RETIRO_LOCAL' 
            ? 'Podés retirar en nuestro local cuando quieras.' 
            : `Te contactaremos para coordinar la entrega en ${pedidoConfirmado.domicilioEnvio}.`}
          <br />
          Te enviamos los detalles a {pedidoConfirmado.clienteEmail}. Si no lo ves, revisá el correo no deseado.
        </p>
        <button 
          onClick={() => setPedidoConfirmado(null)} 
          className="btn btn-gold rounded-pill px-4"
        >
          Volver al catálogo
        </button>
      </div>
    );
  }

  return (
    <div className="card border-0 shadow-lg rounded-3 p-4" style={{ backgroundColor: 'var(--essenza-card-bg)', color: '#fff' }}>
      <h2 className="h4 mb-4" style={{ fontFamily: 'var(--font-titles)', color: 'var(--essenza-gold)' }}>
        Tu Carrito {cartCount > 0 && <span className="badge bg-warning text-dark ms-2">{cartCount}</span>}
      </h2>

      {cart.length === 0 ? (
        <p className="text-muted text-center my-4">
          Tu carrito está vacío. ¡Explorá nuestro catálogo de aromas! 🌸
        </p>
      ) : (
        <>
          {cart.map(item => (
            <div key={item.id} className="d-flex align-items-center justify-content-between border-bottom py-3" style={{ borderColor: '#333 !important' }}>
              <div className="flex-grow-1">
                <div className="fw-bold">{item.nombre}</div>
                <small className="text-muted">${item.precio.toLocaleString('es-AR')} c/u</small>
                {avisoDeStock(item) && <small className="d-block text-warning">{avisoDeStock(item)}</small>}
              </div>

              {/* Controles de cantidad */}
              <div className="d-flex align-items-center gap-2 mx-3">
                <button onClick={() => updateQuantity(item.id, -1)} className="btn btn-sm btn-outline-secondary rounded-pill px-2">−</button>
                <span className="fw-bold" style={{ minWidth: '24px', textAlign: 'center' }}>{item.cantidad}</span>
                <button onClick={() => updateQuantity(item.id, 1)} disabled={llegoAlTope(item)} className="btn btn-sm btn-outline-secondary rounded-pill px-2">+</button>
              </div>

              <div className="text-end me-3">
                <span className="fw-bold">${(item.precio * item.cantidad).toLocaleString('es-AR')}</span>
              </div>

              <button
                onClick={() => removeFromCart(item.id)}
                className="btn btn-sm btn-outline-danger rounded-pill"
                title="Quitar del carrito"
              >
                ✕
              </button>
            </div>
          ))}

          <div className="d-flex justify-content-between align-items-center mt-4 fs-4 fw-bold">
            <span>Total:</span>
            <span style={{ color: 'var(--essenza-gold)' }}>${cartTotal.toLocaleString('es-AR')}</span>
          </div>

          <form onSubmit={procesarCompra}>
          <h3 className="h5 mt-4 mb-3">Tus datos</h3>
          <div className="mb-3">
            <label htmlFor="cliente-nombre" className="form-label small text-legible">Nombre y apellido</label>
            <input id="cliente-nombre" name="nombre" type="text" autoComplete="name" required minLength={2} maxLength={100}
              className="form-control campo-oscuro" value={cliente.nombre} onChange={handleClienteChange} />
          </div>
          <div className="mb-3">
            <label htmlFor="cliente-email" className="form-label small text-legible">Mail</label>
            <input id="cliente-email" name="email" type="email" autoComplete="email" required maxLength={254}
              className="form-control campo-oscuro" value={cliente.email} onChange={handleClienteChange} />
          </div>
          <div className="mb-3">
            <label htmlFor="cliente-telefono" className="form-label small text-legible">Número de celular</label>
            <input id="cliente-telefono" name="telefono" type="tel" autoComplete="tel" required minLength={8} maxLength={30}
              className="form-control campo-oscuro" placeholder="Ej.: 351 555 1234" value={cliente.telefono} onChange={handleClienteChange} />
          </div>

          <div className="mb-3">
            <label htmlFor="tipo-entrega" className="form-label small text-legible">Método de entrega</label>
            <select
              id="tipo-entrega"
              value={tipoEntrega}
              onChange={(e) => setTipoEntrega(e.target.value)}
              className="form-select campo-oscuro"
            >
              <option value="RETIRO_LOCAL">Retiro en local</option>
              <option value="ENVIO_DOMICILIO">Envío a domicilio</option>
            </select>
          </div>

          {esEnvio && (
            <div className="mb-3">
              <label htmlFor="cliente-domicilio" className="form-label small text-legible">Domicilio de envío</label>
              <input id="cliente-domicilio" name="domicilio" type="text" autoComplete="street-address" required minLength={5} maxLength={250}
                className="form-control campo-oscuro" placeholder="Calle, número, piso, barrio y localidad" value={cliente.domicilio} onChange={handleClienteChange} />
            </div>
          )}

          {opcionesPago.length > 1 && (
            <fieldset className="mb-3">
              <legend className="form-label small text-legible">Medio de pago</legend>
              {opcionesPago.map(({ valor, nombre, detalle }) => (
                <label key={valor} className={`opcion-pago ${medioPago === valor ? 'elegida' : ''}`}>
                  <input type="radio" name="medio-pago" value={valor} className="form-check-input mt-1 flex-shrink-0"
                    checked={medioPago === valor} onChange={() => setMedioElegido(valor)} />
                  <span>
                    <span className="d-block fw-bold">{nombre}</span>
                    <small className="text-legible">{detalle}</small>
                  </span>
                </label>
              ))}
            </fieldset>
          )}

          {error && <div className="alert alert-danger py-2 small" role="alert">{error}</div>}
          {faltaStock && (
            <p className="text-warning small" role="status">
              No hay stock suficiente de algún producto. Ajustá la cantidad o quitalo para seguir.
            </p>
          )}

          <button
            type="submit"
            disabled={loading || faltaStock}
            className="btn btn-gold w-100 mt-2 rounded-pill fw-bold py-2"
          >
            {loading ? (
              <>
                <span className="spinner-border spinner-border-sm me-2" role="status"></span>
                Procesando...
              </>
            ) : medioPago === 'ACORDAR' ? 'Confirmar Compra' : `Pagar $${cartTotal.toLocaleString('es-AR')}`}
          </button>
          </form>
        </>
      )}
    </div>
  );
}