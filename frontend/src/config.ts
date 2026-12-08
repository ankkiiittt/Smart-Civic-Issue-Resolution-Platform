// Configuration for backend server and Keycloak OIDC URLs
const rawServerUrl = import.meta.env.VITE_API_URL || 'http://localhost:8080';

// Strip any trailing slashes from the server URL
export const SERVER_URL = rawServerUrl.replace(/\/+$/, '');

// REST API Base URL
export const API_BASE_URL = `${SERVER_URL}/api`;

// WebSocket Broker URL (auto-switches ws:// or wss:// based on http/https)
export const WS_BROKER_URL = (() => {
  if (import.meta.env.VITE_WS_URL) {
    return import.meta.env.VITE_WS_URL;
  }
  const wsProtocol = SERVER_URL.startsWith('https://') ? 'wss://' : 'ws://';
  const host = SERVER_URL.replace(/^https?:\/\//, '');
  return `${wsProtocol}${host}/ws`;
})();

// SockJS fallback endpoint (uses standard HTTP/HTTPS protocol)
export const SOCKJS_URL = `${SERVER_URL}/ws`;

// Keycloak Configuration (Authorization Code + PKCE)
export const KEYCLOAK_URL = (import.meta.env.VITE_KEYCLOAK_URL || 'http://localhost:8180').replace(/\/+$/, '');
export const KEYCLOAK_REALM = import.meta.env.VITE_KEYCLOAK_REALM || 'civic';
export const KEYCLOAK_CLIENT_ID = import.meta.env.VITE_KEYCLOAK_CLIENT_ID || 'civic-frontend';

// Helper function to resolve photo and static resource URLs safely
export function getPhotoUrl(photoUrl: string | undefined | null): string {
  if (!photoUrl) return '';
  if (photoUrl.startsWith('http://') || photoUrl.startsWith('https://') || photoUrl.startsWith('data:')) {
    return photoUrl;
  }
  const cleanPath = photoUrl.startsWith('/') ? photoUrl : `/${photoUrl}`;
  return `${SERVER_URL}${cleanPath}`;
}

// Swagger UI OpenAPI Documentation URL
export const SWAGGER_URL = `${SERVER_URL}/swagger-ui/index.html`;
