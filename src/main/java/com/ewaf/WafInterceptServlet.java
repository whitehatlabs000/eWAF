package com.ewaf;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * SERVLET DE INTERCEPCIÓN WAF (Edge Security)
 * NGINX envía aquí internamente el tráfico que ModSecurity bloqueó.
 * Esto permite centralizar los logs y métricas en MySQL y aplicar baneos.
 */
@WebServlet("/internal-waf-logger")
public class WafInterceptServlet extends HttpServlet {

    private static final Logger log = LoggerFactory.getLogger(WafInterceptServlet.class);

    @Override
    protected void service(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {

        // 0. Validar que la petición provenga exclusivamente del canal interno de NGINX
        if (!IPUtils.isInternalWafLoggerRequest(req)) {
            log.warn("eWAF SECURITY BLOCK: Unauthorized direct access attempt to /internal-waf-logger from remote '{}'", req.getRemoteAddr());
            resp.sendError(HttpServletResponse.SC_FORBIDDEN, "Forbidden");
            return;
        }

        // 1. Extraer datos reales del atacante (proveídos por NGINX)
        String attackerIp = IPUtils.getClientIp(req);
        String originalUri = req.getHeader("X-Original-URI");
        String originalMethod = req.getHeader("X-Original-Method");

        if (originalUri == null) originalUri = "UNKNOWN_URI";
        if (originalMethod == null) originalMethod = req.getMethod();

        // 1.5. Cortocircuito anti-flood: si la IP ya está baneada en RAM, responder rápido sin saturar logs, disco ni JSP
        if (IPBlockManager.getBlockedIPs().contains(attackerIp)) {
            log.debug("eWAF EDGE SHIELD: Already-banned IP '{}' hit ModSecurity again on '{}'. Dropping fast.", attackerIp, originalUri);
            resp.setStatus(HttpServletResponse.SC_FORBIDDEN);
            resp.setContentType("text/plain; charset=UTF-8");
            resp.getWriter().write("403 Forbidden");
            return;
        }

        // 2. Verificar Lista Blanca antes de registrar y aplicar baneo
        @SuppressWarnings("unchecked")
        java.util.Set<String> whitelistedIps = (java.util.Set<String>) getServletContext().getAttribute("whitelistedIps");
        boolean isWhitelisted = whitelistedIps != null && whitelistedIps.contains(attackerIp);

        String logDetails = isWhitelisted
                ? "Blocked by ModSecurity Edge WAF. Ban bypassed (Whitelisted IP)."
                : "Blocked by ModSecurity Edge WAF. Permanent Ban Applied.";

        // 3. Registrar asíncronamente en la BD de auditoría (MySQL)
        WafLogger.getInstance().logAsync(
                attackerIp,
                null,
                "MODSEC_BLOCKED",
                originalUri,
                originalMethod,
                logDetails
        );

        if (isWhitelisted) {
            log.warn("eWAF WHITELIST: Attack detected from IP '{}' targeting URI '{}', but it is whitelisted. Bypassing permanent ban.", attackerIp, originalUri);
        } else {
            log.error("eWAF EDGE SHIELD: ModSecurity intercepted an attack from IP '{}' targeting URI '{}'. Applying permanent ban.", attackerIp, originalUri);
            // Como superaron a ModSecurity (ataque grave de SQLi/XSS etc), los baneamos de inmediato
            // para que Tomcat/NGINX dropeen sus futuras peticiones instantáneamente.
            IPBlockManager.addIP(attackerIp);
        }

        // 4. Mostrar la página 403 oficial de eWAF
        resp.setStatus(HttpServletResponse.SC_FORBIDDEN);
        try {
            req.getRequestDispatcher("/WEB-INF/jsp/errors/403.jsp").forward(req, resp);
        } catch (Exception e) {
            // Fallback en caso de que la página JSP falle
            resp.setContentType("text/plain; charset=UTF-8");
            resp.getWriter().write("eWAF: Error 403 - Forbidden by Edge WAF.");
        }
    }
}