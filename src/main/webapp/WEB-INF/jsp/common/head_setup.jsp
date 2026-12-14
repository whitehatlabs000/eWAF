<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>

<%-- Script de Tema (Dark/Light Mode) --%>
<script>
    (() => {
        // Función para establecer el tema en el HTML.
        const setTheme = (theme) => {
            document.documentElement.setAttribute('data-bs-theme', theme);
        };

        // --- PRIORIDAD 1: Verificar si el usuario ya guardó un tema.
        const storedTheme = localStorage.getItem('bs-theme');
        if (storedTheme) {
            setTheme(storedTheme);
            return;
        }

        // Si no hay tema guardado, el valor por defecto inicial es 'dark'.
        let defaultTheme = 'dark';

        // --- PRIORIDAD 2 preferencia del Sistema Operativo.


        if (window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches) {
            defaultTheme = 'dark'; // Si el SO está en modo oscuro, se convierte en el nuevo defecto.
        }

        setTheme(defaultTheme);

        //  Se guarda el tema por defecto para futuras páginas. ---
        localStorage.setItem('bs-theme', defaultTheme);
    })();
</script>

<%-- Favicons y Manifest --%>
<link rel="icon" href="${pageContext.request.contextPath}/favicon.ico" sizes="any">
<link rel="icon" type="image/png" sizes="96x96" href="${pageContext.request.contextPath}/images/favicon-96x96.png">
<link rel="icon" type="image/svg+xml" href="${pageContext.request.contextPath}/images/favicon.svg">
<link rel="apple-touch-icon" href="${pageContext.request.contextPath}/images/apple-touch-icon.png">

<meta name="apple-mobile-web-app-title" content="eWAF" />
<link rel="manifest" href="${pageContext.request.contextPath}/images/site.webmanifest" />