import Keycloak from 'keycloak-js';
import { KEYCLOAK_CLIENT_ID, KEYCLOAK_REALM, KEYCLOAK_URL } from '../config';

export const keycloak = new Keycloak({
  url: KEYCLOAK_URL,
  realm: KEYCLOAK_REALM,
  clientId: KEYCLOAK_CLIENT_ID,
});

let initPromise: Promise<boolean> | null = null;
let refreshIntervalId: number | null = null;

/**
 * Initialize Keycloak once using Authorization Code + PKCE (S256).
 * Safe to invoke under React StrictMode.
 */
export function initKeycloak(): Promise<boolean> {
  if (initPromise) {
    return initPromise;
  }

  keycloak.onTokenExpired = () => {
    keycloak.updateToken(60).catch((err) => {
      console.warn('Keycloak token refresh failed on expiry:', err);
    });
  };

  // Prevent redirecting public production visitors to localhost if VITE_KEYCLOAK_URL is unset
  const isLocalHost =
    window.location.hostname === 'localhost' || window.location.hostname === '127.0.0.1';
  const pointsToLocalKeycloak =
    KEYCLOAK_URL.includes('localhost') || KEYCLOAK_URL.includes('127.0.0.1');

  if (!isLocalHost && pointsToLocalKeycloak) {
    console.warn(
      'VITE_KEYCLOAK_URL is not configured for production; skipping automatic SSO check.'
    );
    initPromise = Promise.resolve(false);
    return initPromise;
  }

  initPromise = keycloak
    .init({
      onLoad: 'check-sso',
      silentCheckSsoRedirectUri: `${window.location.origin}/silent-check-sso.html`,
      pkceMethod: 'S256',
      checkLoginIframe: false,
    })
    .then((authenticated) => {
      if (authenticated && refreshIntervalId === null) {
        // Proactively refresh the access token every 30s if it expires within 60s
        refreshIntervalId = window.setInterval(() => {
          if (keycloak.authenticated) {
            keycloak.updateToken(60).catch((err) => {
              console.warn('Proactive Keycloak token refresh failed:', err);
            });
          }
        }, 30000);
      }
      return authenticated;
    });

  return initPromise;
}

/**
 * Returns a fresh access token, refreshing it if within 30s of expiry.
 */
export async function getValidToken(): Promise<string | undefined> {
  if (!keycloak.authenticated) {
    return undefined;
  }
  try {
    await keycloak.updateToken(30);
  } catch (err) {
    console.warn('Token refresh failed before request:', err);
    return undefined;
  }
  return keycloak.token;
}

export function loginWithKeycloak(): Promise<void> {
  return keycloak.login({
    redirectUri: window.location.origin + '/',
  });
}

export function registerWithKeycloak(): Promise<void> {
  return keycloak.register({
    redirectUri: window.location.origin + '/',
  });
}

export function logoutWithKeycloak(): Promise<void> {
  if (refreshIntervalId !== null) {
    window.clearInterval(refreshIntervalId);
    refreshIntervalId = null;
  }
  return keycloak.logout({
    redirectUri: window.location.origin + '/',
  });
}

export function getTokenRole(): 'USER' | 'OFFICER' | 'ADMIN' {
  const roles = (keycloak.tokenParsed?.realm_access?.roles as string[] | undefined) || [];
  if (roles.some((r) => r.toUpperCase() === 'ADMIN')) return 'ADMIN';
  if (roles.some((r) => r.toUpperCase() === 'OFFICER')) return 'OFFICER';
  return 'USER';
}

export function getTokenSubject(): string | undefined {
  return keycloak.tokenParsed?.sub;
}
