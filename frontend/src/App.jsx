import React, { useState, useEffect } from 'react';
import { BrowserRouter, Routes, Route } from 'react-router-dom';
import Carrito from './components/Carrito';
import Checkout from './components/Checkout';
import Pago from './components/Pago';
import { useCart } from './context/CartContext';
import logoEssenza from './assets/essenza-logo.jpg';
import StickyBar from './components/StickyBar';
import BenefitsGrid from './components/BenefitsGrid';
import SidebarCarrito from './components/SidebarCarrito';
import LoginAdmin from './components/LoginAdmin';
import { adminFetch, cerrarSesion, verificarSesion, SESION_VENCIDA } from './api/admin';
import { llegoAlTope } from './stock';
import { prepararFoto } from './foto';

const ESTADOS_PAGO = {
  APROBADO: { texto: 'Pagado', color: 'bg-success' },
  PENDIENTE: { texto: 'Sin pagar', color: 'bg-warning text-dark' },
  RECHAZADO: { texto: 'Rechazado', color: 'bg-danger' },
  VENCIDO: { texto: 'Vencido', color: 'bg-secondary' },
  DEVUELTO: { texto: 'Devuelto', color: 'bg-secondary' }
};

function Catalogo() {
  const whatsappContacto = "5490000000000"; // Número de ejemplo
  const { cart, addToCart, productos, cargarProductos } = useCart();

  useEffect(() => {
    cargarProductos();
  }, [cargarProductos]);

  return (
    <div className={`min-vh-100 ${cart.length > 0 ? 'contenido-con-sidebar' : ''}`}>
      <header className="border-bottom py-3 mb-4" style={{ borderColor: '#222' }}>
        <div className="container d-flex justify-content-between align-items-center">
          <img
            src={logoEssenza}
            alt="Logo Essenza"
            style={{ height: '65px', width: '65px', objectFit: 'cover', borderRadius: '18px' }}
          />
          <h1 className="m-0" style={{ fontFamily: 'var(--font-titles)', color: 'var(--essenza-gold)', fontSize: '2.2rem', letterSpacing: '1px' }}>
            Essenza
          </h1>
        </div>
      </header>

      <div className="container text-center mb-5">
        <p className="lead fw-light" style={{ color: '#aaa', letterSpacing: '0.5px', fontSize: '1.1rem' }}>
          El aroma es el vendedor invisible que fideliza al cliente.
        </p>
      </div>

      <main className="container pb-5">
        <h2 className="text-center text-uppercase fw-light tracking-widest mb-5" style={{ fontSize: '1.5rem', color: 'rgba(181,160,114,0.7)' }}>Nuestro Catálogo</h2>

        <div className="row g-4">
          {productos.map((perfume) => {
            const mensajeWa = encodeURIComponent(`¡Hola Essenza! Me interesa el perfume "${perfume.nombre}" (${perfume.categoria}). ¿Tenés stock disponible?`);
            const urlWhatsapp = `https://wa.me/${whatsappContacto}?text=${mensajeWa}`;
            const enCarrito = cart.find(item => item.id === perfume.id)?.cantidad ?? 0;
            const agotado = perfume.stock === 0;
            const sinMasUnidades = llegoAlTope({ stock: perfume.stock, cantidad: enCarrito });

            return (
              <div key={perfume.id} className="col-11 col-sm-6 col-md-4 mx-auto">
                <div className="card h-100 border-0 rounded-3 overflow-hidden shadow card-gold-trim" style={{ backgroundColor: 'var(--essenza-card-bg)' }}>

                  <div className="d-flex align-items-center justify-content-center" style={{ height: '240px', borderBottom: '1px solid #222', backgroundColor: '#000' }}>
                    {perfume.urlImagen ? (
                      <img
                        src={perfume.urlImagen}
                        alt={perfume.nombre}
                        style={{ width: '100%', height: '100%', objectFit: 'cover' }}
                      />
                    ) : (
                      <span className="text-uppercase small tracking-widest" style={{ color: 'rgba(181,160,114,0.4)', fontSize: '0.7rem' }}>Sin imagen</span>
                    )}
                  </div>

                  <div className="card-body d-flex flex-column p-4">
                    <div className="d-flex justify-content-between align-items-start mb-2">
                      <span className={`badge rounded-pill fw-normal px-3 py-2 ${perfume.categoria === 'Textil' ? 'bg-info bg-opacity-10 text-info' : 'bg-warning bg-opacity-10 text-warning'
                        }`}>
                        {perfume.categoria}
                      </span>
                    </div>

                    <h3 className="card-title fw-bold mb-2">{perfume.nombre}</h3>
                    <p className="card-text text-muted small flex-grow-1 line-height-base fw-light">
                      {perfume.descripcion}
                    </p>

                    <div className="pt-3 border-top d-flex align-items-center justify-content-between mt-3">
                      <span className="fs-4 fw-bold" style={{ color: '#fff' }}>
                        ${perfume.precio ? perfume.precio.toLocaleString('es-AR') : '0'}
                      </span>
                      <button
                        onClick={() => addToCart(perfume)}
                        disabled={sinMasUnidades}
                        className="btn btn-gold rounded-pill px-4 btn-sm tracking-wide text-uppercase fw-bold"
                        style={{ fontSize: '0.75rem' }}
                      >
                        {agotado ? 'Sin stock' : 'Agregar 🛒'}
                      </button>
                      <a
                        href={urlWhatsapp}
                        target="_blank"
                        rel="noopener noreferrer"
                        className="btn btn-gold rounded-pill px-4 btn-sm tracking-wide text-uppercase fw-bold"
                        style={{ fontSize: '0.75rem' }}
                      >
                        Consultar 💬
                      </a>
                    </div>
                    {sinMasUnidades && !agotado && (
                      <small className="text-warning mt-2">Ya agregaste todas las unidades disponibles.</small>
                    )}
                  </div>
                </div>
              </div>
            );
          })}
          {/* En el celular, ese lugar lo ocupa el carrito cuando tiene algo */}
          <div className={cart.length > 0 ? 'd-none d-lg-block' : ''}>
            <StickyBar whatsappContacto={whatsappContacto} />
          </div>
        </div>
      </main>
      <SidebarCarrito />
      <BenefitsGrid />
      <footer className="text-center pt-4 border-top text-muted small" style={{ paddingBottom: '120px' }}>
        <p className="mb-0">hola@example.com</p>
        <p className="mb-0">&copy; {new Date().getFullYear()} Essenza - Fragancias de Autor.</p>
      </footer>
    </div>
  );
}

const PRODUCTO_NUEVO = { nombre: '', categoria: 'Textil', descripcion: '', precio: '', stock: '' };

// stockAnterior permite detectar si hubo una venta mientras se editaba
const stockDelFormulario = ({ stock }) => ({ stock: stock ?? '', stockAnterior: stock });

const mensajeDeError = (response, porDefecto) => response.json()
  .then(datos => datos.mensaje || porDefecto)
  .catch(() => porDefecto);

function PanelAdmin({ onLogout }) {
  const [tabActiva, setTabActiva] = useState('productos'); // 
  const [pedidos, setPedidos] = useState([]);
  const [loadingPedidos, setLoadingPedidos] = useState(false);

  const [formData, setFormData] = useState(PRODUCTO_NUEVO);
  const [imagen, setImagen] = useState(null);
  const [productos, setProductos] = useState([]);

  const [editandoId, setEditandoId] = useState(null);

  const cargarProductos = async () => {
    try {
      const response = await fetch('/api/productos');
      const data = await response.json();
      setProductos(data);
      return data;
    } catch (error) {
      console.error('Error al cargar productos:', error);
      return [];
    }
  };
  useEffect(() => {
    cargarProductos();
  }, []);

  const handleChange = (e) => {
    setFormData({ ...formData, [e.target.name]: e.target.value });
  };

  const handleFileChange = (e) => {
    setImagen(e.target.files[0]);
  };

  const handleSubmit = async (e) => {
    e.preventDefault();

    let foto = null;
    if (imagen) {
      try {
        foto = await prepararFoto(imagen);
      } catch (error) {
        console.error('Error al leer la foto:', error);
        alert('No se pudo leer la foto. Probá con otra en JPG, PNG o WebP.');
        return;
      }
    }

    try {
      let response;

      if (editandoId) {
        if (foto) {
          const formDataImagen = new FormData();
          formDataImagen.append('imagen', foto);
          const respImagen = await adminFetch(`/api/productos/${editandoId}/imagen`, {
            method: 'POST',
            body: formDataImagen
          });
          if (!respImagen.ok) {
            alert(await mensajeDeError(respImagen, 'No se pudo subir la foto. Los cambios no se guardaron.'));
            return;
          }
        }

        response = await adminFetch(`/api/productos/${editandoId}`, {
          method: 'PUT',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({
            nombre: formData.nombre,
            categoria: formData.categoria,
            descripcion: formData.descripcion,
            precio: parseFloat(formData.precio),
            stock: formData.stock === '' ? null : Number(formData.stock),
            stockAnterior: formData.stockAnterior
          })
        });
      } else {
        if (!foto) {
          alert('Seleccioná una imagen para el producto');
          return;
        }

        const data = new FormData();
        data.append('nombre', formData.nombre);
        data.append('categoria', formData.categoria);
        data.append('descripcion', formData.descripcion);
        data.append('precio', formData.precio);
        data.append('stock', formData.stock);
        data.append('imagen', foto);

        response = await adminFetch(`/api/productos`, {
          method: 'POST',
          body: data
        });
      }

      if (response.ok) {
        alert(editandoId ? '¡Producto actualizado!' : '¡Perfume guardado con imagen en la nube!');
        handleCancelarEdicion();
        cargarProductos();
      } else {
        alert(await mensajeDeError(response, 'Error al guardar el producto'));
        if (response.status === 409) {
          // Se vendió mientras se editaba: el formulario pasa a mostrar el stock actual
          const actual = (await cargarProductos()).find(p => p.id === editandoId);
          if (actual) setFormData({ ...formData, ...stockDelFormulario(actual) });
        }
      }
    } catch (error) {
      console.error('Error:', error);
      alert('Error al guardar el producto');
    }
  };

  const handleDelete = async (id) => {
    if (window.confirm('¿Estás seguro de que querés eliminar este perfume del catálogo?')) {
      try {
        const response = await adminFetch(`/api/productos/${id}`, {
          method: 'DELETE'
        });
        if (response.ok) {
          cargarProductos();
        }
      } catch (error) {
        console.error('Error al eliminar:', error);
      }
    }
  };

  const handleEditar = (producto) => {

    setFormData({
      nombre: producto.nombre,
      categoria: producto.categoria,
      descripcion: producto.descripcion,
      precio: producto.precio,
      ...stockDelFormulario(producto)
    });
    setEditandoId(producto.id);
    window.scrollTo({ top: 0, behavior: 'smooth' });
  };

  const handleCancelarEdicion = () => {
    setFormData(PRODUCTO_NUEVO);
    setImagen(null);
    setEditandoId(null);
    document.getElementById('imagenInput').value = '';
  };

  const cargarPedidos = async () => {
    setLoadingPedidos(true);
    try {
      const response = await adminFetch(`/api/pedidos`);
      const data = await response.json();
      setPedidos(data);
    } catch (error) {
      console.error('Error al cargar pedidos:', error);
    } finally {
      setLoadingPedidos(false);
    }
  };

  useEffect(() => {
    if (tabActiva === 'pedidos') {
      cargarPedidos();
    }
  }, [tabActiva]);

  const cambiarEstadoPedido = async (pedidoId, nuevoEstado) => {
    try {
      const response = await adminFetch(`/api/pedidos/${pedidoId}/estado`, {
        method: 'PATCH',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ estado: nuevoEstado })
      });
      if (!response.ok) {
        alert(await mensajeDeError(response, 'No se pudo cambiar el estado del pedido'));
      }
      cargarPedidos();
    } catch (error) {
      console.error('Error al cambiar estado:', error);
    }
  };

  return (
    <div className="min-vh-100 py-5" style={{ backgroundColor: 'var(--essenza-black)', color: 'var(--essenza-gold)' }}>
      <div className="container">
        {/* Header con navegación */}
        <div className="d-flex justify-content-between align-items-center mb-4">
          <h1 style={{ fontFamily: 'var(--font-titles)' }}>Panel de Administración</h1>
          <div className="d-flex gap-2">
            <a href="/" className="btn btn-outline-secondary btn-sm">← Volver al catálogo</a>
            <button
              onClick={onLogout}
              className="btn btn-outline-danger btn-sm"
            >
              Cerrar sesión
            </button>
          </div>
        </div>

        <ul className="nav nav-tabs mb-4" style={{ borderColor: '#333' }}>
          <li className="nav-item">
            <button
              className={`nav-link ${tabActiva === 'productos' ? 'active' : ''}`}
              style={{
                backgroundColor: tabActiva === 'productos' ? 'var(--essenza-card-bg)' : 'transparent',
                color: tabActiva === 'productos' ? 'var(--essenza-gold)' : '#888',
                borderColor: '#333'
              }}
              onClick={() => setTabActiva('productos')}
            >
              📦 Productos
            </button>
          </li>
          <li className="nav-item">
            <button
              className={`nav-link ${tabActiva === 'pedidos' ? 'active' : ''}`}
              style={{
                backgroundColor: tabActiva === 'pedidos' ? 'var(--essenza-card-bg)' : 'transparent',
                color: tabActiva === 'pedidos' ? 'var(--essenza-gold)' : '#888',
                borderColor: '#333'
              }}
              onClick={() => setTabActiva('pedidos')}
            >
              🛒 Pedidos {pedidos.length > 0 && <span className="badge bg-warning text-dark ms-2">{pedidos.length}</span>}
            </button>
          </li>
        </ul>

        {tabActiva === 'productos' && (
          <div className="row justify-content-center g-4">
            {/* Formulario de nuevo producto */}
            <div className="col-md-5">
              <div className="card border-0 shadow-lg h-100" style={{ backgroundColor: 'var(--essenza-card-bg)' }}>
                <div className="card-header border-bottom py-3" style={{ borderColor: '#333 !important', backgroundColor: 'transparent' }}>
                  <h2 className="h4 mb-0 text-center" style={{ fontFamily: 'var(--font-titles)' }}>Nuevo Producto</h2>
                </div>
                <div className="card-body p-4">
                  <form onSubmit={handleSubmit}>
                    {editandoId && (
                      <div className="alert alert-warning mb-3">
                        <small>✏️ Editando: <strong>{formData.nombre}</strong></small>
                        <button
                          type="button"
                          onClick={handleCancelarEdicion}
                          className="btn btn-sm btn-outline-secondary ms-2"
                        >
                          Cancelar
                        </button>
                      </div>
                    )}
                    <div className="mb-3">
                      <label className="form-label small text-legible">Nombre</label>
                      <input type="text" className="form-control campo-oscuro" name="nombre" value={formData.nombre} onChange={handleChange} required maxLength={200} />
                    </div>
                    <div className="mb-3">
                      <label className="form-label small text-legible">Categoría</label>
                      <select className="form-select campo-oscuro" name="categoria" value={formData.categoria} onChange={handleChange}>
                        <option value="Textil">Textil</option>
                        <option value="Personal">Personal</option>
                      </select>
                    </div>
                    <div className="mb-3">
                      <label className="form-label small text-legible">Descripción</label>
                      <textarea className="form-control campo-oscuro" name="descripcion" rows="2" value={formData.descripcion} onChange={handleChange} required maxLength={255}></textarea>
                    </div>
                    <div className="mb-3">
                      <label className="form-label small text-legible">Precio ($)</label>
                      <input type="number" className="form-control campo-oscuro" name="precio" value={formData.precio} onChange={handleChange} required min="1" />
                    </div>
                    <div className="mb-3">
                      <label htmlFor="stock" className="form-label small text-legible">
                        Stock <small>(dejá vacío para vender sin control de stock)</small>
                      </label>
                      <input id="stock" type="number" className="form-control campo-oscuro" name="stock" value={formData.stock} onChange={handleChange} min="0" step="1" />
                    </div>
                    <div className="mb-4">
                      <label className="form-label small text-legible">
                        Foto del Perfume {editandoId && <small>(dejá vacío para mantener la actual)</small>}
                      </label>
                      <input
                        id="imagenInput"
                        type="file"
                        className="form-control campo-oscuro"
                        accept="image/jpeg,image/png,image/webp" // Sin image/*: así el iPhone entrega JPEG y no HEIC
                        onChange={handleFileChange}
                      />
                    </div>
                    <button type="submit" className="btn btn-gold w-100 rounded-pill fw-bold">Guardar y Subir</button>
                  </form>
                </div>
              </div>
            </div>

            {/* Tabla de inventario */}
            <div className="col-md-7">
              <div className="card border-0 shadow-lg h-100" style={{ backgroundColor: 'var(--essenza-card-bg)' }}>
                <div className="card-header border-bottom py-3" style={{ borderColor: '#333 !important', backgroundColor: 'transparent' }}>
                  <h2 className="h4 mb-0 text-center" style={{ fontFamily: 'var(--font-titles)' }}>Inventario Actual</h2>
                </div>
                <div className="card-body p-0 overflow-auto" style={{ maxHeight: '500px' }}>
                  <table className="table table-essenza table-hover mb-0">
                    <thead style={{ position: 'sticky', top: 0, zIndex: 1 }}>
                      <tr>
                        <th>Foto</th>
                        <th>Nombre</th>
                        <th>Cat</th>
                        <th>Precio</th>
                        <th>Stock</th>
                        <th className="text-center">Acción</th>
                      </tr>
                    </thead>
                    <tbody>
                      {productos.map(p => (
                        <tr key={p.id}>
                          <td className="align-middle">
                            {p.urlImagen ? (
                              <img
                                src={p.urlImagen}
                                alt={p.nombre}
                                style={{ width: '40px', height: '40px', objectFit: 'cover', borderRadius: '4px' }}
                              />
                            ) : (
                              <span className="badge bg-secondary">Sin foto</span>
                            )}
                          </td>
                          <td className="align-middle">{p.nombre}</td>
                          <td className="align-middle"><span className="badge badge-categoria">{p.categoria}</span></td>
                          <td className="align-middle">${p.precio}</td>
                          <td className="align-middle">
                            {p.stock === 0 ? <span className="badge bg-danger">Sin stock</span> : p.stock ?? <small>Sin control</small>}
                          </td>
                          <td className="text-center align-middle">
                            <button
                              onClick={() => handleEditar(p)}
                              className="btn btn-sm btn-outline-warning rounded-pill px-3 me-1"
                              title="Editar producto"
                            >
                              ✏️
                            </button>
                            <button
                              onClick={() => handleDelete(p.id)}
                              className="btn btn-sm btn-outline-danger rounded-pill px-3"
                              title="Eliminar producto"
                            >
                              🗑️
                            </button>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              </div>
            </div>
          </div>
        )}

        {tabActiva === 'pedidos' && (
          <div className="row">
            <div className="col-12">
              <div className="card border-0 shadow-lg" style={{ backgroundColor: 'var(--essenza-card-bg)' }}>
                <div className="card-header border-bottom py-3" style={{ borderColor: '#333 !important', backgroundColor: 'transparent' }}>
                  <h2 className="h5 mb-0">Pedidos Recibidos</h2>
                </div>
                <div className="card-body p-0">
                  {loadingPedidos ? (
                    <div className="text-center py-5">
                      <div className="spinner-border text-warning"></div>
                    </div>
                  ) : pedidos.length === 0 ? (
                    <div className="text-center py-5 text-muted">
                      <p className="mb-0">No hay pedidos recibidos todavía</p>
                    </div>
                  ) : (
                    <div className="table-responsive">
                      <table className="table table-essenza table-hover mb-0">
                        <thead>
                          <tr>
                            <th>#</th>
                            <th>Fecha</th>
                            <th>Cliente</th>
                            <th>Entrega</th>
                            <th>Total</th>
                            <th>Pago</th>
                            <th>Estado</th>
                            <th>Detalle</th>
                            <th>Acciones</th>
                          </tr>
                        </thead>
                        <tbody>
                          {pedidos.map(pedido => (
                            <tr key={pedido.id}>
                              <td className="align-middle">#{pedido.id}</td>
                              <td className="align-middle">
                                {new Date(pedido.fechaCreacion).toLocaleDateString('es-AR')}
                              </td>
                              <td className="align-middle">
                                {pedido.clienteNombre ? (
                                  <>
                                    <div className="fw-bold">{pedido.clienteNombre}</div>
                                    <small className="d-block">{pedido.clienteTelefono}</small>
                                    <small className="d-block text-break">{pedido.clienteEmail}</small>
                                  </>
                                ) : (
                                  <small>Sin datos</small>
                                )}
                              </td>
                              <td className="align-middle">
                                <span className={`badge ${pedido.tipoEntrega === 'RETIRO_LOCAL' ? 'bg-info' : 'bg-primary'}`}>
                                  {pedido.tipoEntrega === 'RETIRO_LOCAL' ? 'Retiro' : 'Envío'}
                                </span>
                                {pedido.domicilioEnvio && <small className="d-block mt-1">{pedido.domicilioEnvio}</small>}
                              </td>
                              <td className="align-middle fw-bold">${pedido.total.toLocaleString('es-AR')}</td>
                              <td className="align-middle">
                                {ESTADOS_PAGO[pedido.estadoPago] ? (
                                  <>
                                    <span className={`badge ${ESTADOS_PAGO[pedido.estadoPago].color}`}>
                                      {ESTADOS_PAGO[pedido.estadoPago].texto}
                                    </span>
                                    <small className="d-block mt-1">{pedido.medioPago === 'QR' ? 'QR' : 'Mercado Pago'}</small>
                                    {pedido.faltaStock && (
                                      <small className="d-block mt-1 text-warning" title="El pago entró cuando el pedido ya no tenía stock reservado. Si no lo podés entregar, devolvé el pago desde Mercado Pago.">
                                        ⚠ Sin stock reservado
                                      </small>
                                    )}
                                  </>
                                ) : (
                                  <small>A acordar</small>
                                )}
                              </td>
                              <td className="align-middle">
                                <span className={`badge ${pedido.estado === 'PENDIENTE' ? 'bg-warning text-dark' :
                                  pedido.estado === 'ENTREGADO' ? 'bg-success' : 'bg-danger'
                                  }`}>
                                  {pedido.estado}
                                </span>
                              </td>
                              <td className="align-middle">
                                <small>
                                  {pedido.detalles?.map(d => `${d.productoNombre} x${d.cantidad}`).join(', ') || 'Sin detalles'}
                                </small>
                              </td>
                              <td className="align-middle">
                                {pedido.estado === 'PENDIENTE' && (
                                  <>
                                    <button
                                      onClick={() => cambiarEstadoPedido(pedido.id, 'ENTREGADO')}
                                      className="btn btn-sm btn-success me-1"
                                      title="Marcar como entregado"
                                    >
                                      ✓
                                    </button>
                                    <button
                                      onClick={() => cambiarEstadoPedido(pedido.id, 'CANCELADO')}
                                      className="btn btn-sm btn-outline-danger"
                                      title="Cancelar pedido"
                                    >
                                      ✕
                                    </button>
                                  </>
                                )}
                              </td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>
                  )}
                </div>
              </div>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}

function Admin() {
  const [autenticado, setAutenticado] = useState(null); // null: todavía no contestó el backend

  // Al abrir el panel se pregunta al backend si la cookie trae una sesión viva.
  useEffect(() => {
    verificarSesion().then(setAutenticado);
  }, []);

  useEffect(() => {
    const alVencer = () => {
      alert('Tu sesión venció. Volvé a ingresar.');
      setAutenticado(false);
    };
    window.addEventListener(SESION_VENCIDA, alVencer);
    return () => window.removeEventListener(SESION_VENCIDA, alVencer);
  }, []);

  const handleLogout = async () => {
    await cerrarSesion();
    setAutenticado(false);
  };

  if (autenticado === null) return null;
  return autenticado
    ? <PanelAdmin onLogout={handleLogout} />
    : <LoginAdmin onLogin={() => setAutenticado(true)} />;
}

function App() {
  return (
    <BrowserRouter>
      <Routes>
        <Route path="/" element={<Catalogo />} />
        <Route path="/admin" element={<Admin />} />
        <Route path="/carrito" element={<Checkout><Carrito /></Checkout>} />
        <Route path="/pago/:codigo" element={<Checkout><Pago /></Checkout>} />
      </Routes>
    </BrowserRouter>
  );
}

export default App;
