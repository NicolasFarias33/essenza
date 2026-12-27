package com.essenza.backend.security;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.resource.ResourceHttpRequestHandler;

/** Exige sesión de administrador en todo endpoint que no esté marcado con @Publico. */
@Component
public class AdminInterceptor implements HandlerInterceptor {

    private static final Logger log = LoggerFactory.getLogger(AdminInterceptor.class);
    private static final String PREFIJO = "Bearer ";

    /** Nombre de la cookie HttpOnly donde viaja el token de sesión. */
    public static final String COOKIE_SESION = "essenza_admin_token";

    /**
     * Header que el frontend agrega a toda request que escribe. La cookie de sesión viaja sola
     * en cada pedido, así que este header propio es lo que prueba que la request viene de
     * nuestro frontend y no de otra página que intente usar la sesión robada (CSRF).
     */
    public static final String HEADER_ANTI_CSRF = "X-Essenza-Admin";

    private final AdminAuthService auth;

    public AdminInterceptor(AdminAuthService auth) {
        this.auth = auth;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        cabecerasDeSeguridad(response);

        if (handler instanceof HandlerMethod metodo
                && (metodo.hasMethodAnnotation(Publico.class)
                    || metodo.getBeanType().isAnnotationPresent(Publico.class))) {
            return true;
        }
        if (handler instanceof ResourceHttpRequestHandler) {
            return true; // los recursos estáticos no necesitan sesión
        }
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true; // solo informa qué métodos acepta la ruta: no ejecuta nada
        }
        if (handler instanceof HandlerMethod) {
            String header = request.getHeader("Authorization");
            if (header != null && header.startsWith(PREFIJO)
                    && auth.tokenValido(header.substring(PREFIJO.length()))) {
                return true; // el bearer no es una cookie ambiental: no necesita el candado anti-CSRF
            }
            if (cookieSesionValida(request)) {
                if (esMetodoSeguro(request.getMethod())
                        || "1".equals(request.getHeader(HEADER_ANTI_CSRF))) {
                    return true;
                }
                log.warn("Pedido con sesión de administrador pero sin el header anti-CSRF: {} {}",
                    request.getMethod(), request.getRequestURI());
                response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                return false;
            }
        }
        log.warn("Pedido sin sesión de administrador: {} {}", request.getMethod(), request.getRequestURI());
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        return false;
    }

    private static boolean esMetodoSeguro(String metodo) {
        return "GET".equalsIgnoreCase(metodo) || "HEAD".equalsIgnoreCase(metodo);
    }

    private static void cabecerasDeSeguridad(HttpServletResponse response) {
        response.setHeader("Strict-Transport-Security", "max-age=31536000; includeSubDomains");
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("X-Frame-Options", "DENY");
        response.setHeader("Referrer-Policy", "no-referrer");
        // La API pasa por el CDN de la web: ninguna respuesta puede quedar guardada para otro visitante.
        response.setHeader("Cache-Control", "no-store");
    }

    private boolean cookieSesionValida(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies(); // null-safe: puede no venir ninguna
        if (cookies == null) {
            return false;
        }
        for (Cookie cookie : cookies) {
            if (COOKIE_SESION.equals(cookie.getName()) && auth.tokenValido(cookie.getValue())) {
                return true;
            }
        }
        return false;
    }
}