import { useCart } from '../context/CartContext';
import { Link } from 'react-router-dom';
import { avisoDeStock, llegoAlTope } from '../stock';

export default function SidebarCarrito() {
  const { cart, cartTotal, cartCount, updateQuantity, removeFromCart } = useCart();

  // Aparece recién con el primer producto
  if (cart.length === 0) return null;

  const titulo = (
    <h5 className="mb-0" style={{ fontFamily: 'var(--font-titles)', color: 'var(--essenza-gold)' }}>
      🛒 Tu Carrito <span className="badge bg-warning text-dark ms-1">{cartCount}</span>
    </h5>
  );

  return (
    <>
      <aside className="panel-carrito panel-carrito-lateral d-none d-lg-block px-3" aria-label="Tu carrito">
        <div className="mb-3">{titulo}</div>
        <div style={{ maxHeight: '55vh', overflowY: 'auto' }}>
          {cart.map(item => (
            <div key={item.id} className="border-bottom py-3" style={{ borderColor: '#333 !important' }}>
              <div className="d-flex justify-content-between align-items-start">
                <small className="fw-bold" style={{ color: '#fff' }}>{item.nombre}</small>
                <button
                  onClick={() => removeFromCart(item.id)}
                  className="btn btn-sm text-danger p-0 ms-2"
                  style={{ fontSize: '0.7rem', lineHeight: 1 }}
                  title="Quitar"
                >
                  ✕
                </button>
              </div>

              <div className="d-flex justify-content-between align-items-center mt-2">
                {/* Controles de cantidad */}
                <div className="d-flex align-items-center gap-2">
                  <button
                    onClick={() => updateQuantity(item.id, -1)}
                    className="btn btn-sm btn-outline-secondary rounded-pill px-2 py-0"
                  >
                    −
                  </button>
                  <span className="fw-bold" style={{ minWidth: '20px', textAlign: 'center', fontSize: '0.85rem' }}>
                    {item.cantidad}
                  </span>
                  <button
                    onClick={() => updateQuantity(item.id, 1)}
                    disabled={llegoAlTope(item)}
                    className="btn btn-sm btn-outline-secondary rounded-pill px-2 py-0"
                  >
                    +
                  </button>
                </div>

                <small className="text-muted">${(item.precio * item.cantidad).toLocaleString('es-AR')}</small>
              </div>
              {avisoDeStock(item) && <small className="d-block mt-1 text-warning">{avisoDeStock(item)}</small>}
            </div>
          ))}
        </div>

        {/* Total */}
        <div className="d-flex justify-content-between align-items-center mt-3 pt-3 border-top" style={{ borderColor: '#333 !important' }}>
          <span className="fw-bold">Total:</span>
          <span className="fw-bold fs-5" style={{ color: 'var(--essenza-gold)' }}>
            ${cartTotal.toLocaleString('es-AR')}
          </span>
        </div>

        <Link
          to="/carrito"
          className="btn btn-gold w-100 rounded-pill mt-3 fw-bold btn-sm"
        >
          Finalizar compra →
        </Link>
      </aside>

      {/* En el celular es una barra: el detalle se ve en /carrito */}
      <aside className="panel-carrito panel-carrito-inferior d-lg-none px-3" aria-label="Tu carrito">
        <div className="d-flex justify-content-between align-items-center">
          <div>
            {titulo}
            <small style={{ color: '#fff' }}>Total: ${cartTotal.toLocaleString('es-AR')}</small>
          </div>
          <Link to="/carrito" className="btn btn-gold rounded-pill fw-bold">Ver carrito →</Link>
        </div>
      </aside>
    </>
  );
}