const MAX_BYTES = 2 * 1024 * 1024; // El mismo máximo que acepta el backend
const MAX_LADO = 1600;
const FORMATOS = ['image/jpeg', 'image/png', 'image/webp', 'image/avif'];

// Las fotos de celular pesan más que el máximo: se achican acá, así también carga más rápido el catálogo.
// Lanza un error si el navegador no puede leer el archivo como imagen.
export async function prepararFoto(archivo) {
  if (archivo.size <= MAX_BYTES && FORMATOS.includes(archivo.type)) return archivo;

  const direccion = URL.createObjectURL(archivo);
  try {
    const imagen = await abrirImagen(direccion);
    const escala = Math.min(1, MAX_LADO / Math.max(imagen.naturalWidth, imagen.naturalHeight));
    const lienzo = document.createElement('canvas');
    lienzo.width = Math.round(imagen.naturalWidth * escala);
    lienzo.height = Math.round(imagen.naturalHeight * escala);
    const contexto = lienzo.getContext('2d');
    contexto.fillStyle = '#000'; // JPEG no tiene transparencia: se usa el fondo de las tarjetas
    contexto.fillRect(0, 0, lienzo.width, lienzo.height);
    contexto.drawImage(imagen, 0, 0, lienzo.width, lienzo.height);
    const blob = await new Promise(resolve => lienzo.toBlob(resolve, 'image/jpeg', 0.85));
    if (!blob) throw new Error('No se pudo convertir la foto');
    return new File([blob], 'foto.jpg', { type: 'image/jpeg' });
  } finally {
    URL.revokeObjectURL(direccion);
  }
}

// Con <img> y no con createImageBitmap: en iPhone, ese no abre fotos HEIC ni de más de 16 megapíxeles.
function abrirImagen(direccion) {
  return new Promise((resolve, reject) => {
    const imagen = new Image();
    imagen.onload = () => resolve(imagen);
    imagen.onerror = () => reject(new Error('El navegador no pudo abrir la foto'));
    imagen.src = direccion;
  });
}
