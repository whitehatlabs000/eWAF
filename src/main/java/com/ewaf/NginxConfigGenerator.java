package com.ewaf;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;

public class NginxConfigGenerator {

    private static final Logger log = LoggerFactory.getLogger(NginxConfigGenerator.class);

    private static boolean isSafePath(String path) {
        if (path == null || path.isBlank()) return false;
        if (!path.startsWith("/") || path.contains("..") || path.contains("//")) return false;
        // Permite subcarpetas y guiones (ej. /api/v1 o /github)
        return path.matches("^/[A-Za-z0-9_/-]{1,128}$");
    }

    public static synchronized void regenerate(DataSource ds, String outputDir) {
        if (outputDir == null || outputDir.isBlank()) {
            log.info("eWAF NginxConfigGenerator: 'nginx.generated.path' no configurado. Generación deshabilitada.");
            return;
        }

        Path dir = Paths.get(outputDir);
        if (!Files.isDirectory(dir)) {
            try {
                Files.createDirectories(dir);
            } catch (IOException e) {
                log.warn("eWAF NginxConfigGenerator: No se pudo crear el directorio '{}'. Omitiendo generación.", outputDir);
                return;
            }
        }

        List<String> paths = new ArrayList<>();
        // BUSCAMOS LAS RUTAS CON WAF APAGADO (use_modsecurity = 0) PARA GENERAR SU EXCLUSIÓN
        String sql = "SELECT incoming_path FROM proxy_routes WHERE active = 1 AND use_modsecurity = 0";

        try (Connection cn = ds.getConnection();
             PreparedStatement ps = cn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                String p = rs.getString("incoming_path");
                if (p != null && isSafePath(p.trim())) {
                    paths.add(p.trim());
                }
            }
        } catch (Exception e) {
            log.error("eWAF NginxConfigGenerator: Error al consultar rutas en la BD.", e);
            return;
        }

        StringBuilder sb = new StringBuilder();
        sb.append("# ==========================================================\n");
        sb.append("# EXCLUSIONES AUTOGENERADAS POR eWAF - NO EDITAR MANUALMENTE\n");
        sb.append("# Apaga el WAF (ruleEngine=Off) para las rutas especificadas.\n");
        sb.append("# ==========================================================\n\n");

        int ruleId = 1000000; // IDs únicos y altos para no colisionar con OWASP

        for (String p : paths) {
            // 1. Exclusión por Ruta Tradicional (Ej: /github)
            sb.append("SecRule REQUEST_URI \"@beginsWith ").append(p).append("\" ")
                    .append("\"id:").append(ruleId++).append(",phase:1,pass,nolog,ctl:ruleEngine=Off\"\n");

            // 2. Exclusión por Subdominio (Ej: github.localhost)
            String sub = p.substring(1);
            if (!sub.isEmpty()) {
                sb.append("SecRule REQUEST_HEADERS:Host \"@beginsWith ").append(sub).append(".\" ")
                        .append("\"id:").append(ruleId++).append(",phase:1,pass,nolog,ctl:ruleEngine=Off\"\n\n");
            }
        }

        try {
            Path fin = dir.resolve("ewaf-modsec-exclusions.conf");
            Files.writeString(fin, sb.toString(), StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);

            // Señal para recargar NGINX
            Files.write(dir.resolve("reload.trigger"), new byte[0],
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);

            log.info("eWAF NginxConfigGenerator: Exclusiones de WAF actualizadas. {} rutas ignoradas.", paths.size());
        } catch (Exception e) {
            log.error("eWAF NginxConfigGenerator: Error al escribir el archivo de configuración.", e);
        }
    }
}