export const API_ERROR_CATEGORY = Object.freeze({
    UNAUTHORIZED: 'UNAUTHORIZED',
    FORBIDDEN: 'FORBIDDEN',
    VALIDATION: 'VALIDATION',
    CLIENT: 'CLIENT',
    SERVER: 'SERVER',
    NETWORK: 'NETWORK',
    UNKNOWN: 'UNKNOWN'
});

const DEFAULT_MESSAGES = Object.freeze({
    [API_ERROR_CATEGORY.UNAUTHORIZED]: 'Your session has expired. Please sign in again.',
    [API_ERROR_CATEGORY.FORBIDDEN]: 'You do not have permission to perform this action.',
    [API_ERROR_CATEGORY.VALIDATION]: 'Please check the information you entered and try again.',
    [API_ERROR_CATEGORY.CLIENT]: 'The request could not be completed. Please try again.',
    [API_ERROR_CATEGORY.SERVER]: 'Something went wrong on our end. Please try again later.',
    [API_ERROR_CATEGORY.NETWORK]: 'Unable to reach the server. Please check your connection and try again.',
    [API_ERROR_CATEGORY.UNKNOWN]: 'An unexpected error occurred. Please try again.'
});

const INTERNAL_ERROR_PATTERNS = [
    /<!doctype\s+html/i,
    /<html[\s>]/i,
    /\bexception\b/i,
    /\bstacktrace\b/i,
    /\bsql\b/i,
    /\bhibernate\b/i,
    /\bjdbc\b/i,
    /\borg\.springframework\b/i,
    /\bjava\.(lang|util|io|sql)\b/i
];

let unauthorizedHandler = null;
const errorSubscribers = new Set();

export class ApiError extends Error {
    constructor(message, status = null, data = null, options = {}) {
        const category = options.category ?? classifyHttpStatus(status);
        const safeMessage = message || DEFAULT_MESSAGES[category] || DEFAULT_MESSAGES[API_ERROR_CATEGORY.UNKNOWN];

        super(safeMessage);

        this.name = 'ApiError';
        this.status = status;
        this.data = data;
        this.category = category;
        this.isNetworkError = category === API_ERROR_CATEGORY.NETWORK;
        this.isUnauthorized = category === API_ERROR_CATEGORY.UNAUTHORIZED;
        this.isForbidden = category === API_ERROR_CATEGORY.FORBIDDEN;
        this.isValidationError = category === API_ERROR_CATEGORY.VALIDATION;
        this.isServerError = category === API_ERROR_CATEGORY.SERVER;
    }
}

export function classifyHttpStatus(status) {
    if (status === null || status === undefined) {
        return API_ERROR_CATEGORY.NETWORK;
    }

    if (status === 401) {
        return API_ERROR_CATEGORY.UNAUTHORIZED;
    }

    if (status === 403) {
        return API_ERROR_CATEGORY.FORBIDDEN;
    }

    if (status === 400 || status === 422) {
        return API_ERROR_CATEGORY.VALIDATION;
    }

    if (status >= 400 && status < 500) {
        return API_ERROR_CATEGORY.CLIENT;
    }

    if (status >= 500) {
        return API_ERROR_CATEGORY.SERVER;
    }

    return API_ERROR_CATEGORY.UNKNOWN;
}

function isSafeUserMessage(message) {
    if (typeof message !== 'string') {
        return false;
    }

    const trimmed = message.trim();

    if (!trimmed || trimmed.length > 300) {
        return false;
    }

    return !INTERNAL_ERROR_PATTERNS.some((pattern) => pattern.test(trimmed));
}

export function extractSafeErrorMessage(data, status, category = classifyHttpStatus(status)) {
    // Never expose internal backend messages for 5xx server errors.
    if (category === API_ERROR_CATEGORY.SERVER) {
        return DEFAULT_MESSAGES[API_ERROR_CATEGORY.SERVER];
    }

    if (data && typeof data === 'object') {
        const candidate = data.message ?? data.error ?? data.detail;

        if (isSafeUserMessage(candidate)) {
            return candidate.trim();
        }
    }

    if (isSafeUserMessage(data)) {
        return data.trim();
    }

    return DEFAULT_MESSAGES[category] || DEFAULT_MESSAGES[API_ERROR_CATEGORY.UNKNOWN];
}

export function normalizeApiError(error, fallbackStatus = null, fallbackData = null) {
    if (error instanceof ApiError) {
        return error;
    }

    // Network failures (fetch throws TypeError when offline or backend is unreachable).
    if (
        error instanceof TypeError ||
        error?.name === 'AbortError' ||
        fallbackStatus === null
    ) {
        return new ApiError(
            DEFAULT_MESSAGES[API_ERROR_CATEGORY.NETWORK],
            null,
            null,
            { category: API_ERROR_CATEGORY.NETWORK }
        );
    }

    const status = typeof error?.status === 'number' ? error.status : fallbackStatus;
    const data = error?.data ?? fallbackData;
    const category = classifyHttpStatus(status);
    const message = extractSafeErrorMessage(data, status, category);

    return new ApiError(message, status, data, { category });
}

export function createHttpApiError(status, data) {
    const category = classifyHttpStatus(status);
    const message = extractSafeErrorMessage(data, status, category);

    return new ApiError(message, status, data, { category });
}

export function registerUnauthorizedHandler(handler) {
    unauthorizedHandler = typeof handler === 'function' ? handler : null;

    return () => {
        if (unauthorizedHandler === handler) {
            unauthorizedHandler = null;
        }
    };
}

export function subscribeToApiErrors(listener) {
    if (typeof listener !== 'function') {
        return () => {};
    }

    errorSubscribers.add(listener);

    return () => {
        errorSubscribers.delete(listener);
    };
}

export function handleGlobalApiError(error, options = {}) {
    const apiError = normalizeApiError(error);

    if (options.skipGlobalErrorHandling) {
        return apiError;
    }

    if (
        apiError.isUnauthorized &&
        !options.skipUnauthorizedHandler &&
        typeof unauthorizedHandler === 'function'
    ) {
        try {
            unauthorizedHandler(apiError);
        } catch {
            // Prevent handler errors from causing unhandled rejections.
        }
    }

    if (!options.silent) {
        for (const listener of errorSubscribers) {
            try {
                listener(apiError);
            } catch {
                // Keep error notification isolated from subscriber failures.
            }
        }
    }

    return apiError;
}

export function resetGlobalApiErrorHandlers() {
    unauthorizedHandler = null;
    errorSubscribers.clear();
}