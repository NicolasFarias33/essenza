import { createContext, useState, useContext, useEffect, useCallback } from 'react';
import { obtenerProductos } from '../api/productos';
import { limitarCantidad } from '../stock';

const CartContext = createContext();
const CART_STORAGE_KEY = 'essenza_cart'; 

export const CartProvider = ({ children }) => {
  const [cart, setCart] = useState(() => {
    try {
      const storedCart = localStorage.getItem(CART_STORAGE_KEY);
      return storedCart ? JSON.parse(storedCart) : [];
    } catch (error) {
      console.error('Error al leer el carrito guardado:', error);
      return []; 
    }
  });

  useEffect(() => {
    try {
      localStorage.setItem(CART_STORAGE_KEY, JSON.stringify(cart));
    } catch (error) {
      console.error('Error al guardar el carrito:', error);
    }
  }, [cart]);

  const [productos, setProductos] = useState([]);

  const cargarProductos = useCallback(() => obtenerProductos()
    .then(setProductos)
    .catch(error => console.error('Error al obtener los productos:', error)), []);

  const stockDe = (productId) => productos.find(p => p.id === productId)?.stock;

  const addToCart = (product) => {
    setCart((prevCart) => {
      const existingProduct = prevCart.find(item => item.id === product.id);
      if (existingProduct) {
        return prevCart.map(item =>
          item.id === product.id ? { ...item, cantidad: limitarCantidad(item.cantidad + 1, product.stock) } : item
        );
      }
      return [...prevCart, { ...product, cantidad: 1 }];
    });
  };

  const removeFromCart = (productId) => {
    setCart(prevCart => prevCart.filter(item => item.id !== productId));
  };

  const updateQuantity = (productId, amount) => {
    const stock = stockDe(productId);
    setCart(prevCart => prevCart.map(item =>
      item.id === productId ? { ...item, cantidad: limitarCantidad(item.cantidad + amount, stock) } : item
    ));
  };

  const clearCart = () => setCart([]);

  // El carrito guardado puede tener días: el stock sale siempre del catálogo recién cargado
  const cartConStock = cart.map(item => ({ ...item, stock: stockDe(item.id) }));
  const cartTotal = cart.reduce((total, item) => total + (item.precio * item.cantidad), 0);
  const cartCount = cart.reduce((count, item) => count + item.cantidad, 0);

  return (
    <CartContext.Provider value={{
      cart: cartConStock, addToCart, removeFromCart, updateQuantity, clearCart, cartTotal, cartCount,
      productos, cargarProductos
    }}>
      {children}
    </CartContext.Provider>
  );
};

export const useCart = () => useContext(CartContext);