import { useState } from 'react';
import { iniciarSesion } from '../api/admin';

export default function LoginAdmin({ onLogin }) {
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [ingresando, setIngresando] = useState(false);

  const handleSubmit = async (e) => {
    e.preventDefault();
    setIngresando(true);
    const mensajeError = await iniciarSesion(password);
    setIngresando(false);
    if (mensajeError) {
      setError(mensajeError);
      setPassword('');
    } else {
      onLogin();
    }
  };

  return (
    <div className="min-vh-100 d-flex align-items-center justify-content-center" style={{ backgroundColor: 'var(--essenza-black)' }}>
      <div className="card border-0 shadow-lg p-4" style={{ backgroundColor: 'var(--essenza-card-bg)', maxWidth: '400px', width: '100%' }}>
        <div className="text-center mb-4">
          <h2 style={{ fontFamily: 'var(--font-titles)', color: 'var(--essenza-gold)' }}>
            🔐 Panel Essenza
          </h2>
          <p className="text-muted small mb-0">Acceso exclusivo para administración</p>
        </div>

        <form onSubmit={handleSubmit}>
          <div className="mb-3">
            <label className="form-label small text-muted">Contraseña</label>
            <input
              type="password"
              className="form-control bg-dark text-white border-secondary"
              value={password}
              onChange={(e) => { setPassword(e.target.value); setError(''); }}
              placeholder="Ingresá la contraseña"
              autoFocus
            />
          </div>

          {error && (
            <div className="alert alert-danger py-2 small">{error}</div>
          )}

          <button type="submit" className="btn btn-gold w-100 rounded-pill fw-bold" disabled={ingresando}>
            {ingresando ? 'Ingresando...' : 'Ingresar'}
          </button>
        </form>

        <div className="text-center mt-3">
          <a href="/" className="text-muted small text-decoration-none">
            ← Volver al catálogo
          </a>
        </div>
      </div>
    </div>
  );
}
