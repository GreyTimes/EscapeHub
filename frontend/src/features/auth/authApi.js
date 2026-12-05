import { apiRequest } from '../../services/api';

// POST /api/v1/auth/register
export function registerUser({
                                 username,
                                 email,
                                 password,
                                 displayName
                             }) {
    return apiRequest('/auth/register', {
        method: 'POST',
        body: {
            username,
            email,
            password,
            displayName
        }
    });
}

// POST /api/v1/auth/login
export function loginUser(identifier, password) {
    return apiRequest('/auth/login', {
        method: 'POST',
        body: {
            identifier,
            password
        }
    });
}

// POST /api/v1/auth/logout
export function logoutUser() {
    return apiRequest('/auth/logout', {
        method: 'POST'
    });
}

// GET /api/v1/auth/me
export function getCurrentUser() {
    return apiRequest('/auth/me');
}