import { LogLevel } from '@azure/msal-browser';

const tenantId = import.meta.env.VITE_ENTRA_TENANT_ID;

export const msalConfig = {
  auth: {
    clientId: import.meta.env.VITE_ENTRA_CLIENT_ID,
    authority: `https://login.microsoftonline.com/${tenantId}`,
    redirectUri: import.meta.env.VITE_ENTRA_REDIRECT_URI,
    postLogoutRedirectUri: import.meta.env.VITE_ENTRA_REDIRECT_URI,
  },
  cache: {
    cacheLocation: 'sessionStorage', // la sesión se borra al cerrar la pestaña
  },
  system: {
    loggerOptions: {
      logLevel: LogLevel.Warning,
      piiLoggingEnabled: false,
      loggerCallback: (level, message, containsPii) => {
        if (!containsPii && level <= LogLevel.Warning) console.warn(message);
      },
    },
  },
};

/** Scope delegado de la API (Access Token con aud = API y scp = MesaTech.Access). */
export const apiRequest = {
  scopes: [import.meta.env.VITE_API_SCOPE],
};

export const loginRequest = {
  scopes: ['openid', 'profile', import.meta.env.VITE_API_SCOPE],
};

export const API_BASE_URL = import.meta.env.VITE_API_BASE_URL;
