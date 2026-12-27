package com.essenza.backend.controller;

import com.essenza.backend.security.AdminAuthService;
import com.essenza.backend.security.AdminInterceptor;
import com.essenza.backend.security.IpCliente;
import com.essenza.backend.security.LimitadorPeticiones;
import com.essenza.backend.security.Publico;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private static final Logger log = LoggerFactory.getLogger(AdminController.class);
    /** Por IP y no en total: si no, cualquiera podría dejar al dueño sin entrar errando la clave a propósito. */
    public static final int MAX_FALLOS_POR_IP = 10;
    private static final Duration VENTANA_FALLOS = Duration.ofMinutes(1);

    private final AdminAuthService auth;
    private final LimitadorPeticiones limite;
    private final IpCliente ipCliente;

    public AdminController(AdminAuthService auth, LimitadorPeticiones limite, IpCliente ipCliente) {
        this.auth = auth;
        this.limite = limite;
        this.ipCliente = ipCliente;
    }

    @Publico
    @PostMapping("/login")
    public ResponseEntity<Map<String, String>> login(@RequestBody Map<String, String> body,
                                                     HttpServletRequest request) {
        String ip = ipCliente.de(request);
        String clave = "login:" + ip;
        if (limite.demasiado(clave, MAX_FALLOS_POR_IP, VENTANA_FALLOS)) {
            log.warn("Login de administrador rechazado por exceso de intentos desde {}", ip);
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }
        if (!auth.passwordCorrecta(body.get("password"))) {
            limite.registrar(clave);
            log.warn("Login de administrador fallido desde {}", ip);
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        // El token no viaja en el cuerpo: vive en una cookie HttpOnly que el JavaScript no puede leer.
        return ResponseEntity.ok()
            .header(HttpHeaders.SET_COOKIE, cookieSesion(auth.crearToken(), request).toString())
            .body(Map.of("autenticado", "true"));
    }

    @Publico
    @PostMapping("/logout")
    public ResponseEntity<Map<String, String>> logout(
        @CookieValue(name = AdminInterceptor.COOKIE_SESION, required = false) String token, HttpServletRequest request) {
        auth.cerrarSesion(token);
        return ResponseEntity.ok()
            .header(HttpHeaders.SET_COOKIE, cookieSesion("", request).toString())
            .body(Map.of("autenticado", "false"));
    }

    /** Le dice al frontend si la cookie que trajo sigue siendo una sesión válida. */
    @GetMapping("/sesion")
    public ResponseEntity<Map<String, String>> sesion() {
        return ResponseEntity.ok(Map.of("autenticado", "true"));
    }

    private static ResponseCookie cookieSesion(String token, HttpServletRequest request) {
        // La web y la API comparten dominio, así que la cookie nunca hace falta desde otro sitio.
        // Con más de un proxy, X-Forwarded-Proto puede traer una lista: "https,https".
        String protocolo = request.getHeader("X-Forwarded-Proto");
        boolean seguro = request.isSecure() || (protocolo != null && protocolo.startsWith("https"));
        return ResponseCookie.from(AdminInterceptor.COOKIE_SESION, token)
            .httpOnly(true)
            .sameSite("Strict")
            .path("/")
            .maxAge(token.isEmpty() ? Duration.ZERO : AdminAuthService.DURACION_SESION)
            .secure(seguro)
            .build();
    }
}