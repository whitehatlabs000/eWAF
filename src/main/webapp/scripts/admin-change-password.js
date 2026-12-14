document.addEventListener('DOMContentLoaded', () => {
    const form = document.getElementById('changePasswordForm');
    const newPassInput = document.getElementById('new_password');
    const confirmPassInput = document.getElementById('confirm_password');
    const errorBox = document.getElementById('jsError');
    const errorText = document.getElementById('jsErrorText');

    function showError(message) {
        if (!errorBox || !errorText) return;
        errorText.textContent = message;
        errorBox.classList.remove('d-none');
    }

    function clearError() {
        if (!errorBox || !errorText) return;
        errorText.textContent = '';
        errorBox.classList.add('d-none');
    }

    if (form && newPassInput && confirmPassInput) {
        form.addEventListener('submit', (event) => {
            const nueva = newPassInput.value;
            const repetir = confirmPassInput.value;

            if (nueva.length < 6 || nueva.length > 100) {
                event.preventDefault();
                showError('Password must be between 6 and 100 characters.');
                newPassInput.focus();
                return;
            }

            if (nueva !== repetir) {
                event.preventDefault();
                showError('Passwords do not match.');
                confirmPassInput.focus();
                return;
            }

            clearError();
        });

        newPassInput.addEventListener('input', clearError);
        confirmPassInput.addEventListener('input', clearError);
    }

    // Mostrar / ocultar contraseña
    document.querySelectorAll('.btn-password-toggle').forEach((btn) => {
        btn.addEventListener('click', () => {
            const targetId = btn.getAttribute('data-toggle-target');
            const input = targetId ? document.getElementById(targetId) : null;
            const icon = btn.querySelector('i');
            if (!input || !icon) return;

            const isPassword = input.type === 'password';
            input.type = isPassword ? 'text' : 'password';
            icon.classList.toggle('bi-eye', !isPassword);
            icon.classList.toggle('bi-eye-slash', isPassword);
        });
    });
});