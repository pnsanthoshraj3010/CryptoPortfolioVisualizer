import { apiClient } from '../services/apiClient.js';

// Redirect if already authenticated
apiClient.getSessionUser()
  .then(user => {
    if (user && user.username) {
      window.location.href = './index.html';
    }
  })
  .catch(() => {});

document.querySelectorAll('.toggle-pw-btn').forEach(btn => {
  btn.addEventListener('click', () => {
    const input = document.getElementById(btn.dataset.target);
    if (!input) return;
    const isHidden = input.type === 'password';
    input.type = isHidden ? 'text' : 'password';
    btn.textContent = isHidden ? 'Hide' : 'Show';
  });
});

// Login Handler
const loginForm = document.getElementById('loginForm');
if (loginForm) {
  loginForm.addEventListener('submit', async e => {
    e.preventDefault();
    const errEl = document.getElementById('loginError');
    const submitBtn = document.getElementById('loginSubmitBtn');
    errEl.textContent = '';

    const usernameOrEmail = document.getElementById('loginIdentity').value.trim();
    const password = document.getElementById('loginPassword').value;

    submitBtn.disabled = true;
    const prevLabel = submitBtn.textContent;
    submitBtn.textContent = 'Signing in...';

    try {
      await apiClient.login({ usernameOrEmail, password });
      window.location.href = './index.html';
    } catch (err) {
      errEl.textContent = err.message || 'Invalid credentials';
      submitBtn.disabled = false;
      submitBtn.textContent = prevLabel;
    }
  });
}

// Register Handler
const registerForm = document.getElementById('registerForm');
if (registerForm) {
  const pwInput = document.getElementById('regPassword');
  const strengthBar = document.getElementById('pwStrengthBar');
  const strengthText = document.getElementById('pwStrengthText');

  pwInput?.addEventListener('input', () => {
    const val = pwInput.value;
    let score = 0;
    if (val.length >= 8) score += 1;
    if (/[A-Z]/.test(val) && /[a-z]/.test(val)) score += 1;
    if (/\d/.test(val)) score += 1;
    if (/[^A-Za-z0-9]/.test(val)) score += 1;

    const widths = ['0%', '28%', '55%', '80%', '100%'];
    const colors = ['#ef4444', '#ef4444', '#f59e0b', '#3b82f6', '#10b981'];
    const labels = [
      'Use 8+ chars with numbers & symbols',
      'Weak password',
      'Fair password',
      'Good password',
      'Strong password'
    ];
    strengthBar.style.width = widths[score];
    strengthBar.style.background = colors[score];
    strengthText.textContent = labels[score];
  });

  registerForm.addEventListener('submit', async e => {
    e.preventDefault();
    const errEl = document.getElementById('registerError');
    const submitBtn = document.getElementById('registerSubmitBtn');
    errEl.textContent = '';

    const username = document.getElementById('regUsername').value.trim();
    const email = document.getElementById('regEmail').value.trim();
    const password = document.getElementById('regPassword').value;
    const confirm = document.getElementById('regConfirmPassword').value;

    if (password !== confirm) {
      errEl.textContent = 'Passwords do not match.';
      return;
    }

    submitBtn.disabled = true;
    const prevLabel = submitBtn.textContent;
    submitBtn.textContent = 'Creating account...';

    try {
      await apiClient.register({ username, email, password });
      window.location.href = './index.html';
    } catch (err) {
      errEl.textContent = err.message || 'Unable to register account';
      submitBtn.disabled = false;
      submitBtn.textContent = prevLabel;
    }
  });
}
