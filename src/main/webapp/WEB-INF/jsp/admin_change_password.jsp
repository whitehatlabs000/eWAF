<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>

<!DOCTYPE html>
<html lang="en" data-bs-theme="light">
<head>
  <meta charset="UTF-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <meta name="csrf-token" content="${csrfToken}">
  <title>Admin Reset · <c:out value="${targetUser}" /> · eWAF Console</title>

  <link href="${pageContext.request.contextPath}/css/bootstrap.min.css" rel="stylesheet">
  <link href="${pageContext.request.contextPath}/css/bootstrap-icons.css" rel="stylesheet">
  <link href="${pageContext.request.contextPath}/css/login.css" rel="stylesheet">
  <link href="${pageContext.request.contextPath}/css/admin-change-password.css" rel="stylesheet">

  <jsp:include page="/WEB-INF/jsp/common/head_setup.jsp" />
</head>
<body class="waf-login-body bg-body-tertiary">

<%-- Theme Switcher Flotante --%>
<div class="theme-toggle-wrapper shadow-sm px-3 py-2">
  <div class="d-flex align-items-center justify-content-center">
    <i class="bi bi-sun-fill text-warning me-2" style="font-size: 1.1rem;"></i>
    <div class="form-check form-switch m-0 p-0 d-flex align-items-center">
      <input class="form-check-input shadow-none m-0 float-none" type="checkbox" id="themeSwitch" title="Change theme" style="cursor: pointer; width: 2.5em; height: 1.25em;">
    </div>
    <i class="bi bi-moon-stars-fill text-info ms-2" style="font-size: 1rem;"></i>
  </div>
</div>

<main class="form-signin w-100 m-auto">
  <div class="card login-card shadow">
    <div class="card-body p-4 p-md-5">

      <div class="text-center mb-4">
        <div class="shield-container d-inline-block mb-2">
          <i class="bi bi-shield-lock text-primary shield-icon"></i>
        </div>
        <h1 class="h4 mb-1 fw-bold tracking-tight">Admin Reset</h1>
        <p class="text-muted small text-uppercase tracking-widest fw-semibold mb-3">Credential Override</p>

        <div class="target-user-pill d-inline-flex align-items-center gap-2 px-3 py-1">
          <i class="bi bi-person-badge text-primary"></i>
          <span class="text-muted small">Target:</span>
          <span class="font-monospace small fw-semibold"><c:out value="${targetUser}" /></span>
        </div>
      </div>

      <%-- Error de servidor --%>
      <c:if test="${not empty error}">
        <div class="alert alert-danger d-flex align-items-center alert-custom fade-in" role="alert">
          <i class="bi bi-shield-exclamation fs-5 me-3"></i>
          <div class="small fw-medium"><c:out value="${error}" /></div>
        </div>
      </c:if>

      <%-- Éxito de servidor --%>
      <c:if test="${not empty ok}">
        <div class="alert alert-success d-flex align-items-center alert-custom-success fade-in" role="alert">
          <i class="bi bi-shield-check fs-5 me-3"></i>
          <div class="small fw-medium"><c:out value="${ok}" /></div>
        </div>
      </c:if>

      <%-- Error de validación cliente --%>
      <div id="jsError" class="alert alert-danger d-flex align-items-center alert-custom d-none" role="alert">
        <i class="bi bi-exclamation-triangle-fill fs-5 me-3"></i>
        <div id="jsErrorText" class="small fw-medium"></div>
      </div>

      <form id="changePasswordForm" action="admin_change_password" method="post" autocomplete="off">
        <input type="hidden" name="target_user" value="<c:out value='${targetUser}' />" />
        <input type="hidden" name="csrfToken" value="${csrfToken}" />

        <div class="form-floating mb-3 custom-floating password-field">
          <input type="password" class="form-control" id="new_password" name="new_password"
                 placeholder="New password" required minlength="6" maxlength="100"
                 autocomplete="new-password" autofocus>
          <label for="new_password"><i class="bi bi-key me-2 text-muted"></i>New password</label>
          <button type="button" class="btn-password-toggle" data-toggle-target="new_password"
                  aria-label="Toggle new password visibility" title="Show/Hide password">
            <i class="bi bi-eye"></i>
          </button>
        </div>

        <div class="form-floating mb-4 custom-floating password-field">
          <input type="password" class="form-control" id="confirm_password" name="confirm_password"
                 placeholder="Repeat new password" required minlength="6" maxlength="100"
                 autocomplete="new-password">
          <label for="confirm_password"><i class="bi bi-check2-circle me-2 text-muted"></i>Repeat new password</label>
          <button type="button" class="btn-password-toggle" data-toggle-target="confirm_password"
                  aria-label="Toggle confirm password visibility" title="Show/Hide password">
            <i class="bi bi-eye"></i>
          </button>
        </div>

        <button class="btn btn-primary w-100 py-2 fw-bold btn-login text-uppercase tracking-widest" type="submit">
          Update Password <i class="bi bi-shield-check ms-1"></i>
        </button>

        <a href="admin-manage_users" class="btn btn-back-users w-100 mt-3 py-2 small fw-semibold">
          <i class="bi bi-arrow-left me-1"></i> Return to user list
        </a>
      </form>

      <div class="watchdog-terminal mt-4 p-3 rounded">
        <div class="terminal-header d-flex gap-1 mb-2">
          <span class="dot bg-danger"></span>
          <span class="dot bg-warning"></span>
          <span class="dot bg-success"></span>
        </div>
        <div class="terminal-body font-monospace small">
          <span class="text-success">sys@ewaf:~$</span> passwd --policy<br>
          <span class="text-info">></span> Length: <span class="text-white">6–100 chars</span><br>
          <span class="text-info">></span> Audit: <span class="text-secondary">Action logged</span>
        </div>
      </div>

    </div>
  </div>

  <footer class="mt-4 text-center">
    <p class="text-muted small fw-medium">© <%= java.time.Year.now().getValue() %> eWAF Security. All rights reserved.</p>
  </footer>
</main>

<script src="${pageContext.request.contextPath}/js/bootstrap.bundle.min.js"></script>
<script src="${pageContext.request.contextPath}/scripts/csrf-refresher.js" defer></script>
<jsp:include page="/scripts/theme-switcher-baseUrl-CSRFrefresher.jsp" />
<script src="${pageContext.request.contextPath}/scripts/admin-change-password.js" defer></script>

</body>
</html>