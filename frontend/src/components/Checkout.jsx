import { Link } from 'react-router-dom';
import logoEssenza from '../assets/essenza-logo.jpg';

export default function Checkout({ children }) {
  return (
    <div className="min-vh-100">
      <header className="border-bottom py-3 mb-4" style={{ borderColor: '#222' }}>
        <div className="container d-flex justify-content-between align-items-center">
          <Link to="/" className="text-decoration-none">
            <img
              src={logoEssenza}
              alt="Logo Essenza"
              style={{ height: '65px', width: '65px', objectFit: 'cover', borderRadius: '18px' }}
            />
          </Link>
          <h1 className="m-0" style={{ fontFamily: 'var(--font-titles)', color: 'var(--essenza-gold)', fontSize: '2.2rem' }}>
            Essenza
          </h1>
          <Link to="/" className="btn btn-outline-secondary btn-sm rounded-pill">
            ← Volver al catálogo
          </Link>
        </div>
      </header>

      <main className="container" style={{ maxWidth: '600px' }}>
        {children}
      </main>
    </div>
  );
}