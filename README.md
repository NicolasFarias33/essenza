# Essenza

Tienda online de perfumes para un emprendimiento de Córdoba, Argentina: catálogo, carrito, pago con
Mercado Pago, control de stock y panel de administración.

<!-- Demo: pegar acá la dirección pública de la tienda -->

![Catálogo con el carrito abierto](docs/capturas/catalogo.jpg)

| Compra | Pago con QR |
|---|---|
| ![Carrito con los datos del cliente y los medios de pago](docs/capturas/compra.jpg) | ![Código QR para pagar el pedido](docs/capturas/pago-qr.jpg) |

| Panel: productos y stock | Panel: pedidos y pagos |
|---|---|
| ![Alta de productos e inventario](docs/capturas/panel-productos.jpg) | ![Lista de pedidos con el estado del pago](docs/capturas/panel-pedidos.jpg) |

Las capturas usan productos y clientes de ejemplo, y un Mercado Pago simulado.

## Qué hace

**Para el cliente**
- Compra sin crear una cuenta, con retiro en el local o envío a domicilio.
- Paga con Mercado Pago (tarjeta, dinero en cuenta o efectivo), con QR, o acuerda el pago con el dueño.
- Si el pago falla o vence, lo reintenta desde la página de su pedido.
- Recibe un mail con los detalles.

**Para el dueño**
- Carga perfumes con foto, precio y stock.
- Ve los pedidos con los datos de contacto y el estado del pago, y los entrega o cancela.
- Recibe un mail por cada pedido.

## Tecnologías

- **Frontend:** React 19, React Router, Vite y Bootstrap.
- **Backend:** Java 17, Spring Boot 4, Spring Data JPA y PostgreSQL.
- **Servicios:** Mercado Pago (pagos), Cloudinary (fotos) y Brevo (mails).
- **Pruebas:** JUnit, con H2 en memoria.

```mermaid
flowchart LR
  U[Cliente y dueño] --> F[Frontend<br>React]
  F -->|API REST| B[Backend<br>Spring Boot]
  B --> D[(PostgreSQL)]
  B <-->|órdenes y avisos firmados| M[Mercado Pago]
  B -->|fotos| C[Cloudinary]
  B -->|mails| E[Brevo]
```

## Decisiones técnicas

- **Un pedido se marca como pagado solo después de consultarlo con Mercado Pago**, nunca por lo que diga el
  navegador. Los avisos se validan con su firma HMAC, y los datos de la tarjeta no pasan por el servidor.
  Ver [PagoService](backend/src/main/java/com/essenza/backend/service/PagoService.java).
- **Dos compras simultáneas no pueden llevarse la última unidad.** El stock se descuenta con una actualización
  condicional, en la misma transacción que crea el pedido.
  Ver [StockService](backend/src/main/java/com/essenza/backend/service/StockService.java).
- **Los pedidos online sin pagar reservan el stock por un tiempo limitado.** Al vencer, se anula la orden de pago
  y las unidades vuelven a la venta una sola vez.
- **Los avisos repetidos no duplican nada:** el estado cambia solo si nadie lo cambió antes, así que el mail de
  confirmación sale una vez.
- **Los endpoints son privados por defecto.** Los públicos se marcan uno por uno con `@Publico`, así que olvidarse
  la anotación cierra el acceso en vez de abrirlo.
  Ver [security](backend/src/main/java/com/essenza/backend/security).
- **La sesión del panel está fuera del alcance de JavaScript.** Viaja en una cookie `HttpOnly` y `SameSite=Strict`, y
  cada cambio exige un header propio contra CSRF. La web y la API comparten dominio, así que la cookie funciona también
  en Safari, que bloquea las de terceros.
- **Los límites por IP no le creen al cliente.** `X-Forwarded-For` se puede inventar: solo se usa si el pedido prueba
  que pasó por el proxy de la web.
  Ver [IpCliente](backend/src/main/java/com/essenza/backend/security/IpCliente.java).

## Probarla en tu computadora

El modo demostración trae perfumes de ejemplo y una base en memoria: no hacen falta cuentas ni claves.
Requiere **Java 17** o posterior y **Node.js 22.12** o posterior.

1. Backend, en una terminal:

   ```bash
   cd backend
   ./mvnw spring-boot:test-run -Dspring-boot.run.profiles=demo
   ```

   En Windows, con PowerShell:

   ```powershell
   cd backend
   .\mvnw.cmd spring-boot:test-run "-Dspring-boot.run.profiles=demo"
   ```

2. Frontend, en otra terminal:

   ```bash
   cd frontend
   npm install
   npm run dev
   ```

3. Abrir <http://localhost:5173>. El panel está en <http://localhost:5173/admin>, con la contraseña
   `demostracion`.

En este modo no se cobra online, no se envían mails y no se pueden subir fotos. Los datos se borran al cerrarlo.

### Con servicios reales

Copiar `.env.example` como `.env`, completarlo con una base PostgreSQL y las claves de cada servicio, y levantar el
backend con `./mvnw spring-boot:run`. El frontend le reenvía `/api` a `http://localhost:8080`.

Para publicarla, `frontend/vercel.json` reenvía `/api` al backend. Necesita dos variables en Vercel: `VITE_API_URL`, con
la dirección del backend, y `PROXY_SECRET`, con la misma clave que en el backend.

## Pruebas

```bash
cd backend
./mvnw test
```

Son 87 pruebas de pedidos, pagos, stock y acceso al panel. Entre otros casos, cubren avisos falsos o repetidos,
pagos que llegan tarde y dos clientes comprando la última unidad al mismo tiempo.

## Estado

La tienda está publicada. Este repositorio es su versión para portafolio: el mismo código, sin los datos de contacto
ni la configuración del negocio. La integración con Mercado Pago está probada contra un simulador; falta la prueba con
credenciales reales.

## Autores

Desarrollada por [Nicolás Farias](https://github.com/NicolasFarias33).
