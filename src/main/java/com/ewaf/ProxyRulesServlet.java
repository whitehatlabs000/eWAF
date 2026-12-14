package com.ewaf;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import jakarta.servlet.ServletContext;
import javax.sql.DataSource;
import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@WebServlet("/proxy-rules")
public class ProxyRulesServlet extends HttpServlet {

    private static final Logger log = LoggerFactory.getLogger(ProxyRulesServlet.class);

    private DataSource ds;

    // Rutas internas reservadas por eWAF. Ninguna regla proxy puede apropiarse de
    // estos prefijos; de lo contrario secuestraría el panel de administración o la
    // autenticación (el GlobalRouterFilter enruta ANTES que los servlets nativos, así
    // que una regla "/login" redirigiría el login real hacia un servidor externo).
    private static final java.util.Set<String> RESERVED_PATHS = java.util.Set.of(
            "/login", "/logout", "/home", "/index",
            "/proxy-rules", "/admin-dashboard", "/admin-logs", "/admin-block-ip",
            "/admin-manage_users", "/admin-create_account", "/admin-maintenance",
            "/admin-waf-stats", "/admin-stats", "/admin_change_password",
            "/delete_user", "/toggle_account",
            "/api", "/internal-proxy", "/internal-nginx-proxy",
            "/internal-nginx-proxy-modsec", "/internal-spring-proxy",
            "/internal-waf-logger", "/fugitive-recovery", "/css", "/js", "/scripts", "/images",
            "/webfonts", "/favicon.ico", "/robots.txt", "/sitemap.xml"
    );

    @Override
    public void init() throws ServletException {
        ServletContext context = getServletContext();
        this.ds = (DataSource) context.getAttribute("dbDataSource");

        if (this.ds == null) {
            log.error("Critical failure: DataSource not found in context for eWAF ProxyRulesServlet.");
            throw new ServletException("Critical failure: DataSource not found in context for eWAF ProxyRulesServlet.");
        }
        log.info("eWAF ProxyRulesServlet initialized successfully.");
    }


    public static class ProxyRoute {
        private int id;
        private String incomingPath;
        private String targetUrl;
        private boolean active;
        private String customReplacements;
        private String engineType;
        private int cacheTtlSeconds;
        private boolean useModSecurity;

        public ProxyRoute(int id, String incomingPath, String targetUrl, boolean active, String customReplacements, String engineType, int cacheTtlSeconds, boolean useModSecurity) {
            this.id = id;
            this.incomingPath = incomingPath;
            this.targetUrl = targetUrl;
            this.active = active;
            this.customReplacements = customReplacements;
            this.engineType = engineType != null ? engineType.toUpperCase() : "NATIVE";
            this.cacheTtlSeconds = cacheTtlSeconds;
            this.useModSecurity = useModSecurity;
        }

        public int getId() { return id; }
        public String getIncomingPath() { return incomingPath; }
        public String getTargetUrl() { return targetUrl; }
        public boolean isActive() { return active; }
        public String getCustomReplacements() { return customReplacements; }
        public String getEngineType() { return engineType; }
        public int getCacheTtlSeconds() { return cacheTtlSeconds; }
        public boolean isUseModSecurity() { return useModSecurity; } // NUEVO GETTER

        // Prepara el string para ser puesto dentro de un onclick de JS: onclick="func('...')"
        public String getEscapedCustomReplacements() {
            if (customReplacements == null || customReplacements.isEmpty()) {
                return "";
            }
            // 1. Escapar barras invertidas existentes (para JSON)
            String safe = customReplacements.replace("\\", "\\\\");
            // 2. Escapar comillas simples (porque el onclick usa ')
            safe = safe.replace("'", "\\'");
            // 3. Escapar comillas dobles (para no romper el HTML attribute)
            safe = safe.replace("\"", "&quot;");
            // 4. Quitar saltos de línea para que no rompa el JS
            safe = safe.replace("\r", "").replace("\n", "\\n");
            return safe;
        }
    }

    private boolean isAdminSession(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        HttpSession session = req.getSession(false);
        if (session == null || session.getAttribute("user") == null) {
            resp.sendRedirect(req.getContextPath() + "/login");
            return false;
        }
        String role = (String) session.getAttribute("tipoUsuario");
        if (role == null || !"admin".equalsIgnoreCase(role)) {
            String user = (String) session.getAttribute("user");
            log.warn("SECURITY WARNING: Non-admin user '{}' attempted to access eWAF Proxy Rules.", user);
            resp.sendError(HttpServletResponse.SC_FORBIDDEN, "Access denied");
            return false;
        }
        return true;
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        if (!isAdminSession(req, resp)) return;

        List<ProxyRoute> routes = new ArrayList<>();

        String sql = "SELECT id, incoming_path, target_url, active, custom_replacements, engine_type, cache_ttl_seconds, use_modsecurity FROM proxy_routes ORDER BY id DESC";

        try (Connection cn = ds.getConnection();
             PreparedStatement ps = cn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                routes.add(new ProxyRoute(
                        rs.getInt("id"),
                        rs.getString("incoming_path"),
                        rs.getString("target_url"),
                        rs.getBoolean("active"),
                        rs.getString("custom_replacements"),
                        rs.getString("engine_type"),
                        rs.getInt("cache_ttl_seconds"),
                        rs.getBoolean("use_modsecurity") // NUEVO PARÁMETRO
                ));
            }

        } catch (SQLException e) {
            req.setAttribute("error", "Error loading rules.");
            log.error("Database error while loading proxy rules in eWAF.", e);
        }

        req.setAttribute("routes", routes);
        req.getRequestDispatcher("/WEB-INF/jsp/proxy_rules.jsp").forward(req, resp);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        if (!isAdminSession(req, resp)) return;
        req.setCharacterEncoding("UTF-8");

        String action = req.getParameter("action");
        String path = req.getParameter("incomingPath");
        String target = req.getParameter("targetUrl");
        String replacements = req.getParameter("customReplacements");
        boolean active = req.getParameter("active") != null;

        // Leer y limpiar el motor seleccionado
        String engineTypeRaw = req.getParameter("engineType");
        String engineType = (engineTypeRaw != null && !engineTypeRaw.isEmpty()) ? engineTypeRaw.toUpperCase() : "NATIVE";

        // Leer los segundos de caché (con fallback a 0 si hay error)
        String cacheTtlRaw = req.getParameter("cacheTtlSeconds");
        int cacheTtl = 0;
        try {
            if (cacheTtlRaw != null && !cacheTtlRaw.isEmpty()) {
                cacheTtl = Integer.parseInt(cacheTtlRaw);
            }
        } catch (NumberFormatException e) {
            log.debug("Invalid cache TTL received, assigning 0");
        }

        // Capturar el switch de ModSecurity
        boolean useModSecurity = req.getParameter("useModSecurity") != null;

        // PROTECCIÓN ANTI-SHADOWING: Impedir que una regla proxy secuestre las rutas
        // internas del propio panel (login, admin, pasillos internos, etc.).
        // Comparamos SOLO el primer segmento de la ruta (ej: "/login/x" -> "/login").
        if (("create".equals(action) || "update".equals(action)) && path != null) {
            String normalizedPath = path.trim().toLowerCase();
            String firstSegment = normalizedPath;
            int secondSlash = normalizedPath.indexOf('/', 1);
            if (secondSlash > 0) {
                firstSegment = normalizedPath.substring(0, secondSlash);
            }
            if (RESERVED_PATHS.contains(firstSegment)) {
                log.warn("SECURITY BLOCK: Admin '{}' attempted to create a proxy rule on RESERVED path '{}' in eWAF.", req.getSession().getAttribute("user"), path);
                resp.sendError(HttpServletResponse.SC_CONFLICT, "The path '" + path + "' is reserved by eWAF and cannot be used as a proxy route.");
                return;
            }
        }

        // VALIDACIÓN TEMPRANA: Proteger base de datos contra Data Truncation y payloads gigantes (DoS)
        if (path != null && path.length() > 255) {
            log.warn("DoS SHIELD: Blocked extremely long incoming path (length: {}) in eWAF proxy rule creation.", path.length());
            resp.sendError(HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE, "The Incoming Path exceeds the 255-character limit.");
            return;
        }
        if (target != null && target.length() > 2048) { //Largo maximo URLS
            log.warn("DoS SHIELD: Blocked extremely long target URL (length: {}) in eWAF proxy rule creation.", target.length());
            resp.sendError(HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE, "The target URL exceeds the safe limit of 2,048 characters.");
            return;
        }
        if (replacements != null && replacements.length() > 5000) {
            log.warn("DoS SHIELD: Blocked extremely long JSON replacements payload (length: {}) in eWAF proxy rule creation.", replacements.length());
            resp.sendError(HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE, "The JSON rules exceed the 5,000-character limit.");
            return;
        }

        try (Connection cn = ds.getConnection()) {
            boolean routesChanged = false; // Bandera para saber si alteramos la DB

            if ("create".equals(action)) {
                if(path != null && !path.isEmpty() && target != null && !target.isEmpty()) {
                    String sql = "INSERT INTO proxy_routes (incoming_path, target_url, active, custom_replacements, engine_type, cache_ttl_seconds, use_modsecurity) VALUES (?, ?, ?, ?, ?, ?, ?)";
                    try (PreparedStatement ps = cn.prepareStatement(sql)) {
                        ps.setString(1, path.trim());
                        ps.setString(2, target.trim());
                        ps.setBoolean(3, active);
                        ps.setString(4, replacements != null ? replacements.trim() : "");
                        ps.setString(5, engineType);
                        ps.setInt(6, cacheTtl);
                        ps.setBoolean(7, useModSecurity);
                        ps.executeUpdate();
                        routesChanged = true; // Marcar cambio
                    }
                }
            } else if ("update".equals(action)) {
                String idStr = req.getParameter("id");
                if (idStr != null && path != null && !path.isEmpty()) {
                    int id = Integer.parseInt(idStr);
                    String sql = "UPDATE proxy_routes SET incoming_path=?, target_url=?, active=?, custom_replacements=?, engine_type=?, cache_ttl_seconds=?, use_modsecurity=? WHERE id=?";
                    try (PreparedStatement ps = cn.prepareStatement(sql)) {
                        ps.setString(1, path.trim());
                        ps.setString(2, target.trim());
                        ps.setBoolean(3, active);
                        ps.setString(4, replacements != null ? replacements.trim() : "");
                        ps.setString(5, engineType);
                        ps.setInt(6, cacheTtl);
                        ps.setBoolean(7, useModSecurity);
                        ps.setInt(8, id);
                        ps.executeUpdate();
                        routesChanged = true; // Marcar cambio
                    }
                }
            } else if ("delete".equals(action)) {
                String idStr = req.getParameter("id");
                if (idStr != null) {
                    int id = Integer.parseInt(idStr);
                    try (PreparedStatement ps = cn.prepareStatement("DELETE FROM proxy_routes WHERE id=?")) {
                        ps.setInt(1, id);
                        ps.executeUpdate();
                        routesChanged = true; // Marcar cambio
                    }
                }
            }

            // Sincronización de Memoria RAM en Tiempo Real
            // Si creamos, editamos o borramos una regla con éxito, le avisamos al filtro
            // que recargue su ConcurrentHashMap inmediatamente.
            if (routesChanged) {
                GlobalRouterFilter.refreshMemoryMap(this.ds);
                log.info("eWAF ProxyRulesServlet: Modified rules. An instruction was issued to refresh the GlobalRouter's RAM map.");

                String nginxGenPath = (String) getServletContext().getAttribute("nginx.generated.path");
                NginxConfigGenerator.regenerate(this.ds, nginxGenPath);
            }

            resp.sendRedirect(req.getContextPath() + "/proxy-rules?msg=success");

        } catch (NumberFormatException e) {
            // Manejo limpio si alteran el HTML y envían un ID que no es numérico (Previene Error 500)
            log.warn("SECURITY WARNING: Invalid ID format received in eWAF ProxyRulesServlet. Possible manipulation attempt.", e);
            resp.sendError(HttpServletResponse.SC_BAD_REQUEST, "Invalid ID.");
        } catch (Exception e) {
            log.error("Internal server error while processing proxy rule in eWAF.", e);
            resp.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Internal Server Error.");
        }
    }
}