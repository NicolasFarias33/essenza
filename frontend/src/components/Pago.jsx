import { useEffect, useState } from 'react';
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom';
import { QRCodeSVG } from 'qrcode.react';
import { consultarPago, iniciarPago, obtenerMedios } from '../api/pagos';

const PAUSA_CONSULTA = 4000;

const TEXTOS = {
  APROBADO: { icono: '✨', titulo: '¡Pago aprobado!' },
  PENDIENTE: { icono: '⏳', titulo: 'Esperando tu pago' },
  RECHAZADO: { icono: '✕', titulo: 'El pago fue rechazado' },
  VENCIDO: { icono: '⌛', titulo: 'El pago venció' },
  DEVUELTO: { icono: '↩', titulo: 'El pago fue devuelto' }
};

export default function Pago() {
  const { codigo } = useParams();
  const navigate = useNavigate();
  const { state } = useLocation();
  const [pedido, setPedido] = useState(null);
  const [medios, setMedios] = useState({ mercadoPago: false, qr: false });
  const [noExiste, setNoExiste] = useState(false);
  const [generando, setGenerando] = useState(false);
  const [error, setError] = useState(state?.error || '');

  const estado = pedido?.estadoPago;
  const qr = estado === 'PENDIENTE' ? state?.qr : null;

  useEffect(() => {
    obtenerMedios().then(setMedios).catch(() => {});
  }, []);

  // Consulta hasta que el pago se resuelve.
  useEffect(() => {
    if (noExiste || (estado && estado !== 'PENDIENTE')) return;
    let vigente = true;
    const consultar = () => consultarPago(codigo)
      .then((datos) => vigente && setPedido(datos))
      .catch((e) => vigente && e.status === 404 && setNoExiste(true));
    if (!estado) consultar();
    const reloj = setInterval(consultar, PAUSA_CONSULTA);
    return () => {
      vigente = false;
      clearInterval(reloj);
    };
  }, [codigo, estado, noExiste]);

  const pagar = async (medio) => {
    setError('');
    setGenerando(true);
    try {
      const pago = await iniciarPago(codigo, medio);
      navigate(`/pago/${codigo}`, { replace: true, state: { qr: pago.qr } });
      if (pago.checkoutUrl) {
        window.location.assign(pago.checkoutUrl);
      } else {
        setPedido({ ...pedido, estadoPago: 'PENDIENTE' });
      }
    } catch (e) {
      setError(e.message);
      consultarPago(codigo).then(setPedido).catch(() => {});
    } finally {
      setGenerando(false);
    }
  };

  if (noExiste) {
    return (
      <Tarjeta>
        <h2 className="h4 mb-3">No encontramos ese pedido</h2>
        <Link to="/" className="btn btn-gold rounded-pill px-4">Volver al catálogo</Link>
      </Tarjeta>
    );
  }

  if (!pedido) {
    return (
      <Tarjeta>
        <div className="spinner-border text-warning" role="status">
          <span className="visually-hidden">Cargando tu pedido</span>
        </div>
      </Tarjeta>
    );
  }

  const { icono, titulo } = TEXTOS[estado];
  const sePuedePagar = ['PENDIENTE', 'RECHAZADO', 'VENCIDO'].includes(estado);

  return (
    <Tarjeta>
      {!qr && <div className="mb-3" style={{ fontSize: '2.5rem', color: 'var(--essenza-gold)' }} aria-hidden="true">{icono}</div>}
      <h2 className="h3 mb-3" role="status">{qr ? 'Escaneá para pagar' : titulo}</h2>
      <p className="lead mb-4">
        Pedido <strong>#{pedido.pedidoId}</strong> por <strong>${pedido.total.toLocaleString('es-AR')}</strong>
      </p>

      {qr && (
        <>
          <div className="bg-white rounded-3 align-self-center p-3 mb-3">
            <QRCodeSVG value={qr} size={240} title="Código QR para pagar el pedido" style={{ maxWidth: '100%', height: 'auto' }} />
          </div>
          <p className="text-legible small">
            Abrí Mercado Pago u otra billetera en tu celular y escaneá el código. Vence a los 15 minutos.
          </p>
          <p className="text-legible small mb-4">
            <span className="spinner-border spinner-border-sm me-2" aria-hidden="true"></span>
            Cuando pagues, esta página se actualiza sola.
          </p>
        </>
      )}

      {estado === 'PENDIENTE' && !qr && !error && (
        <p className="text-legible small mb-4">
          Si ya pagaste, esperá unos segundos: esta página se actualiza sola. Si elegiste pagar en efectivo,
          se confirma cuando uses el cupón. Si generás otro pago, el anterior queda anulado.
        </p>
      )}

      {estado === 'APROBADO' && (
        <p className="text-legible small mb-4">
          {pedido.tipoEntrega === 'RETIRO_LOCAL'
            ? 'Te vamos a contactar para coordinar el retiro en el local.'
            : `Te vamos a contactar para coordinar la entrega en ${pedido.domicilioEnvio}.`}
          <br />
          Te enviamos los detalles por mail. Si no lo ves, revisá el correo no deseado.
        </p>
      )}

      {error && <div className="alert alert-danger py-2 small" role="alert">{error}</div>}

      {sePuedePagar && (
        <div className="d-grid gap-2">
          {medios.mercadoPago && (
            <button type="button" className={`btn rounded-pill fw-bold ${qr ? 'btn-outline-secondary' : 'btn-gold'}`}
              disabled={generando} onClick={() => pagar('MERCADO_PAGO')}>
              Pagar con tarjeta o cuenta de Mercado Pago
            </button>
          )}
          {medios.qr && !qr && (
            <button type="button" className="btn btn-outline-secondary rounded-pill"
              disabled={generando} onClick={() => pagar('QR')}>
              Pagar con código QR
            </button>
          )}
        </div>
      )}

      {!sePuedePagar && <Link to="/" className="btn btn-gold rounded-pill px-4">Volver al catálogo</Link>}
    </Tarjeta>
  );
}

function Tarjeta({ children }) {
  return (
    <div className="card border-0 shadow-lg rounded-3 p-4 p-sm-5 text-center" style={{ backgroundColor: 'var(--essenza-card-bg)', color: '#fff' }}>
      {children}
    </div>
  );
}
