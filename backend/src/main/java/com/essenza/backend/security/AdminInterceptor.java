package com.essenza.backend.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/** Exige sesión de administrador en todo endpoint que no esté marcado con @Publico. */
@Component
public class AdminInterceptor implements HandlerInterceptor {

    private static final String PREFIJO = "Bearer ";

    private final AdminAuthService auth;

    public AdminInterceptor(AdminAuthService auth) {
        this.auth = auth;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod metodo) || metodo.hasMethodAnnotation(Publico.class)) {
            return true;
        }
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith(PREFIJO)
                && auth.tokenValido(header.substring(PREFIJO.length()))) {
            return true;
        }
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        return false;
    }
}
