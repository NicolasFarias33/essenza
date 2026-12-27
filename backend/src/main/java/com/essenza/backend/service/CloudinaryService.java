package com.essenza.backend.service;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class CloudinaryService {

    private static final Logger log = LoggerFactory.getLogger(CloudinaryService.class);
    private static final Set<String> TIPOS_ACEPTADOS = Set.of("image/jpeg", "image/png", "image/webp", "image/avif");
    private static final long MAX_BYTES = 2 * 1024 * 1024;

    private final Cloudinary cloudinary;

    public CloudinaryService(
            @Value("${cloudinary.cloud_name}") String cloudName, 
            @Value("${cloudinary.api_key}") String apiKey,
            @Value("${cloudinary.api_secret}") String apiSecret) {
        
        cloudinary = new Cloudinary(ObjectUtils.asMap(
                "cloud_name", cloudName,
                "api_key", apiKey,
                "api_secret", apiSecret
        ));
    }

    public String subirImagen(MultipartFile archivo) {
        if (archivo == null || archivo.isEmpty()) {
            throw new ImagenInvalidaException("Elegí una imagen para el producto.");
        }
        // El tamaño se revisa antes de leer los bytes: un archivo enorme no llega a memorizarse.
        if (archivo.getSize() > MAX_BYTES) {
            throw new ImagenInvalidaException("La imagen supera los 2 MB permitidos.");
        }
        String tipo = archivo.getContentType();
        if (tipo == null || !TIPOS_ACEPTADOS.contains(tipo.toLowerCase(Locale.ROOT))) {
            throw new ImagenInvalidaException("Formato de imagen no válido: usá JPEG, PNG, WebP o AVIF.");
        }
        try {
            Map subida = cloudinary.uploader().upload(archivo.getBytes(), ObjectUtils.emptyMap());
            return subida.get("secure_url").toString();
        } catch (IOException e) {
            log.error("No se pudo conectar con Cloudinary", e);
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                "No se pudo conectar con el servicio de fotos. Probá de nuevo en un rato.");
        } catch (RuntimeException e) {
            // Así avisa la librería que Cloudinary rechazó el pedido, casi siempre por la clave
            log.error("Cloudinary rechazó la foto: {}", e.getMessage());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                "Cloudinary rechazó la foto. Revisá en Render CLOUDINARY_API_KEY y CLOUDINARY_API_SECRET.");
        }
    }
}