import {
    ApiError,
    createHttpApiError,
    handleGlobalApiError,
    normalizeApiError
} from './apiErrorHandler';

export { ApiError };

const API_BASE_URL = import.meta.env.VITE_API_BASE_URL;
const DEV_USER_ID = import.meta.env.VITE_DEV_USER_ID;

const DEFAULT_CSRF_COOKIE = 'XSRF-TOKEN';
const DEFAULT_CSRF_HEADER = 'X-XSRF-TOKEN';

let csrfCookieName = DEFAULT_CSRF_COOKIE;
let csrfHeaderName = DEFAULT_CSRF_HEADER;
let csrfBootstrapPromise = null;

function getBaseUrl() {
    if (!API_BASE_URL) {
        throw new Error('VITE_API_BASE_URL is not configured.');
    }

    return API_BASE_URL.replace(/\/+$/, '');
}

function buildApiUrl(path) {
    const normalizedPath = String(path).replace(/^\/+/, '');

    return `${getBaseUrl()}/${normalizedPath}`;
}

function readCookie(name) {
    if (typeof document === 'undefined') {
        return null;
    }

    const prefix = `${name}=`;

    const cookie = document.cookie
        .split(';')
        .map((value) => value.trim())
        .find((value) => value.startsWith(prefix));

    if (!cookie) {
        return null;
    }

    return decodeURIComponent(cookie.substring(prefix.length));
}

async function parseResponse(response) {
    if (response.status === 204) {
        return null;
    }

    const contentType = response.headers.get('content-type') ?? '';

    if (contentType.includes('application/json')) {
        try {
            return await response.json();
        } catch {
            return null;
        }
    }

    return response.text();
}

/**
 * Initializes the CSRF cookie through the backend.
 *
 * The authentication cookie is HTTP-only.
 * The CSRF cookie is intentionally readable by JavaScript.
 *
 * Concurrent initialization requests share the same promise.
 */
async function bootstrapCsrfToken() {
    let response;

    try {
        response = await fetch(buildApiUrl('/csrf'), {
            method: 'GET',
            credentials: 'include',
            headers: {
                Accept: 'application/json'
            }
        });
    } catch (networkError) {
        throw handleGlobalApiError(normalizeApiError(networkError));
    }

    const data = await parseResponse(response);

    if (!response.ok) {
        throw handleGlobalApiError(createHttpApiError(response.status, data), {
            skipUnauthorizedHandler: true
        });
    }

    csrfCookieName = data?.cookieName || DEFAULT_CSRF_COOKIE;
    csrfHeaderName = data?.headerName || DEFAULT_CSRF_HEADER;

    const token = readCookie(csrfCookieName);

    if (!token) {
        throw new Error(
            'The backend did not issue a CSRF cookie.'
        );
    }

    return token;
}

async function ensureCsrfToken() {
    const existingToken = readCookie(csrfCookieName);

    if (existingToken) {
        return existingToken;
    }

    if (!csrfBootstrapPromise) {
        const request = bootstrapCsrfToken();

        csrfBootstrapPromise = request;

        try {
            return await request;
        } finally {
            if (csrfBootstrapPromise === request) {
                csrfBootstrapPromise = null;
            }
        }
    }

    return csrfBootstrapPromise;
}

/**
 * Initializes CSRF protection during application startup.
 */
export function initializeCsrfProtection() {
    return ensureCsrfToken();
}

/**
 * Executes an API request.
 *
 * All requests include browser credentials so that the HTTP-only
 * authentication cookie is automatically transmitted.
 *
 * Unsafe methods automatically receive the CSRF header.
 */
export async function apiRequest(path, options = {}) {
    const {
        body,
        headers: customHeaders,
        skipGlobalErrorHandling = false,
        skipUnauthorizedHandler = false,
        silentError = false,
        ...fetchOptions
    } = options;

    const method = String(
        fetchOptions.method ?? 'GET'
    ).toUpperCase();

    const headers = new Headers(customHeaders ?? {});

    headers.set('Accept', 'application/json');

    // Development identity is never added to production requests.
    // The backend ensures real cookie authentication takes precedence.
    if (import.meta.env.DEV && DEV_USER_ID) {
        headers.set('X-Dev-User-Id', DEV_USER_ID);
    }

    const safeMethods = ['GET', 'HEAD', 'OPTIONS', 'TRACE'];
    const requiresCsrf = !safeMethods.includes(method);

    if (requiresCsrf) {
        const csrfToken = await ensureCsrfToken();

        headers.set(csrfHeaderName, csrfToken);
    }

    let requestBody = body;

    if (
        body !== undefined &&
        body !== null &&
        typeof body !== 'string' &&
        !(typeof FormData !== 'undefined' && body instanceof FormData)
    ) {
        headers.set('Content-Type', 'application/json');

        requestBody = JSON.stringify(body);
    }

    let response;

    try {
        response = await fetch(buildApiUrl(path), {
            ...fetchOptions,
            method,
            credentials: 'include',
            headers,
            body: requestBody
        });
    } catch (networkError) {
        throw handleGlobalApiError(normalizeApiError(networkError), {
            skipGlobalErrorHandling,
            skipUnauthorizedHandler,
            silent: silentError
        });
    }

    const responseData = await parseResponse(response);

    if (!response.ok) {
        const httpError = createHttpApiError(response.status, responseData);

        throw handleGlobalApiError(httpError, {
            skipGlobalErrorHandling,
            skipUnauthorizedHandler,
            silent: silentError
        });
    }

    return responseData;
}