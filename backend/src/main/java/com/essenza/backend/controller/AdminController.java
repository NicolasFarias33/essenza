package com.essenza.backend.controller;

import com.essenza.backend.security.AdminAuthService;
import com.essenza.backend.security.Publico;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/admin")
@CrossOrigin(origins = "*")
public class AdminController {

    private final AdminAuthService auth;

    public AdminController(AdminAuthService auth) {
        this.auth = auth;
    }

    @Publico
    @PostMapping("/login")
    public ResponseEntity<Map<String, String>> login(@RequestBody Map<String, String> body) {
        if (auth.demasiadosIntentos()) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }
        if (!auth.passwordCorrecta(body.get("password"))) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseEntity.ok(Map.of("token", auth.crearToken()));
    }
}
