// Shared by the login and register pages. Kept in a file (not inline) so the
// Content Security Policy can forbid inline scripts.
"use strict";

(function () {
  const params = new URLSearchParams(location.search);
  const box = document.getElementById("error");
  const messages = {
    login: {
      "1": "Wrong email or password.",
      locked: "Too many wrong passwords. For your safety this account is locked for "
        + (params.get("minutes") || "15") + " minutes.",
    },
    register: {
      "1": "That email already has an account. Try logging in instead.",
      email: "Please enter a valid email address.",
      password: "Your password must be 8 to 128 characters and contain at least one letter and one number.",
      name: "Display name can be at most 50 characters.",
    },
  };
  const page = document.body.dataset.page;
  const error = params.get("error");
  if (box && error && messages[page]) {
    box.textContent = messages[page][error] || "Something went wrong, please try again.";
    box.hidden = false;
  }

  const form = document.getElementById("register-form");
  if (!form) return;
  const password = document.getElementById("password");
  const confirm = document.getElementById("confirm");
  const strength = document.getElementById("password-hint");

  function check() {
    const value = password.value;
    const ok = value.length >= 8 && /\p{L}/u.test(value) && /\d/.test(value);
    strength.textContent = ok ? "Looks good." : "At least 8 characters, with a letter and a number.";
    strength.className = ok ? "hint success" : "hint";
    password.setCustomValidity(ok || value === "" ? "" : "At least 8 characters, with a letter and a number");
    confirm.setCustomValidity(confirm.value && confirm.value !== value ? "Passwords do not match" : "");
  }
  password.addEventListener("input", check);
  confirm.addEventListener("input", check);
  form.addEventListener("submit", (event) => {
    check();
    if (!form.checkValidity()) {
      event.preventDefault();
      form.reportValidity();
    }
  });
})();
