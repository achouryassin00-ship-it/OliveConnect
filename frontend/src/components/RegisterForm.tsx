import { useState, useRef, type FormEvent } from "react";
import { Link } from "react-router-dom";
import { apiRequest } from "../api/client";
import type { AuthResponse } from "../types/api";

export function RegisterForm() {
  const [created, setCreated] = useState(false);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const lock = useRef(false);
  async function submit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    if (lock.current) return;
    lock.current = true;
    setBusy(true);
    setError("");
    const f = new FormData(e.currentTarget);
    try {
      await apiRequest<AuthResponse>("/auth/register", {
        method: "POST",
        body: JSON.stringify({
          name: f.get("name"),
          email: f.get("email"),
          password: f.get("password"),
        }),
      });
      setCreated(true);
    } catch (e) {
      setError(e instanceof Error ? e.message : "Inscription impossible.");
    } finally {
      lock.current = false;
      setBusy(false);
    }
  }
  if (created)
    return (
      <p role="status">
        Compte agriculteur créé. <Link to="/connexion">Se connecter</Link>
      </p>
    );
  return (
    <form className="stack-form" onSubmit={submit}>
      <label>
        Nom complet
        <input
          name="name"
          autoComplete="name"
          required
          minLength={2}
          maxLength={100}
        />
      </label>
      <label>
        Adresse e-mail
        <input type="email" name="email" autoComplete="email" required />
      </label>
      <label>
        Mot de passe
        <input
          type="password"
          name="password"
          autoComplete="new-password"
          required
          minLength={6}
          maxLength={100}
        />
      </label>
      {error && <p role="alert">{error}</p>}
      <button type="submit" disabled={busy}>
        Créer mon compte agriculteur
      </button>
    </form>
  );
}
