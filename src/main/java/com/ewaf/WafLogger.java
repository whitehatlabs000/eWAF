package com.ewaf;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

public class WafLogger {

    private static final Logger log = LoggerFactory.getLogger(WafLogger.class);

    // Instancia Singleton
    private static WafLogger instance;

    private final DataSource ds;
    // Pool de hilos dedicado para no bloquear el flujo de los requests web
    private final ExecutorService executor;

    private WafLogger(DataSource ds) {
        this.ds = ds;
        // Un solo hilo garantiza el orden FIFO de los logs (evita que un redirect
        // se guarde antes que el login que lo originó).
        // Cola ACOTADA (10.000): bajo un flood sostenido preferimos descartar los logs
        // más antiguos (DiscardOldestPolicy) antes que dejar crecer la cola sin límite
        // y agotar el heap. Así conservamos siempre los eventos de ataque más recientes,
        // y el hilo del request NUNCA se bloquea esperando a la BD.
        this.executor = new ThreadPoolExecutor(
                1, 1,
                0L, TimeUnit.MILLISECONDS,
                new LinkedBlockingQueue<>(10_000),
                new ThreadPoolExecutor.DiscardOldestPolicy()
        );
    }

    /**
     * Se llama una sola vez al arrancar la app (AppLifecycleListener)
     */
    public static synchronized void init(DataSource ds) {
        if (instance == null) {
            instance = new WafLogger(ds);
            log.info("eWAF WafLogger initialized successfully with async thread pool.");
        }
    }

    /**
     * Acceso global para los Filtros
     */
    public static WafLogger getInstance() {
        if (instance == null) {
            log.error("CRITICAL: WafLogger accessed before initialization!");
            throw new IllegalStateException("WafLogger not initialized");
        }
        return instance;
    }

    /**
     * Registra un evento de seguridad de forma totalmente asíncrona.
     * Retorna instantáneamente, delegando la inserción SQL al Executor.
     */
    public void logAsync(String ip, String username, String eventType, String targetPath, String httpMethod, String details) {
        if (executor.isShutdown()) {
            log.warn("Cannot log event, WafLogger is shutting down.");
            return;
        }

        // VALIDACIÓN TEMPRANA (Escudo SQL Truncation): Alineamos todas las columnas al esquema de access_logs
        final String safeIp = (ip == null || ip.isBlank()) ? "UNKNOWN" : (ip.length() > 45 ? ip.substring(0, 45) : ip);
        final String safeUser = (username != null && username.length() > 50) ? username.substring(0, 50) : username;
        final String safeEvent = (eventType == null || eventType.isBlank()) ? "UNKNOWN" : (eventType.length() > 50 ? eventType.substring(0, 50) : eventType);
        final String safePath = (targetPath != null && targetPath.length() > 250) ? targetPath.substring(0, 247) + "..." : targetPath;
        final String safeDetails = (details != null && details.length() > 250) ? details.substring(0, 247) + "..." : details;
        final String safeMethod = (httpMethod != null && httpMethod.length() > 10) ? httpMethod.substring(0, 10) : httpMethod;

        // Encolamos la tarea
        executor.submit(() -> {
            String sql = "INSERT INTO access_logs (ip_address, username, event_type, target_path, http_method, details) VALUES (?, ?, ?, ?, ?, ?)";

            try (Connection conn = ds.getConnection();
                 PreparedStatement ps = conn.prepareStatement(sql)) {

                ps.setString(1, safeIp);
                ps.setString(2, safeUser);
                ps.setString(3, safeEvent);  // Ej: PAGE_VIEW, XSS_BLOCKED, SQL_INJECTION
                ps.setString(4, safePath);
                ps.setString(5, safeMethod); // Ej: GET, POST (VARCHAR(10))
                ps.setString(6, safeDetails);

                ps.executeUpdate();

            } catch (SQLException e) {
                // Si la BD falla, logueamos en el archivo pero el request del usuario NUNCA se entera ni se frena
                log.error("Database error saving asynchronous WAF log for IP: {}", ip, e);
            }
        });
    }

    /**
     * Apagado ordenado para evitar pérdida de logs al reiniciar Tomcat
     */
    public void shutdown() {
        log.info("Shutting down eWAF WafLogger async pool...");
        executor.shutdown();
        try {
            // Esperamos hasta 2 segundos para que los logs pendientes se guarden
            if (!executor.awaitTermination(2, TimeUnit.SECONDS)) {
                log.warn("Forcing shutdown of WafLogger executor...");
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}