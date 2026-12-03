import { mockMenu } from "./data/mockMenu";

// The Spring Boot API. Set REACT_APP_API_URL when it runs somewhere other than localhost:8080.
export const BASE_URL = process.env.REACT_APP_API_URL || 'http://localhost:8080';

export async function apiFetch(path, options = {}) {
  // Common wrapper for customer pages so every backend request uses the same base URL and auth header.
  const token = localStorage.getItem('token');
  const headers = { 'Content-Type': 'application/json', ...options.headers };

  if (token) headers['Authorization'] = `Bearer ${token}`;

  const res = await fetch(`${BASE_URL}${path}`, { ...options, headers });

  if (!res.ok) {
    const text = await res.text();
    const err = new Error(text || res.statusText);
    err.status = res.status;
    throw err;
  }

  if (res.status === 204) return null;

  return res.json();
}

export async function getMenu() {
  try {
    return await apiFetch('/api/menu');
  } catch (error) {
    // Mock menu keeps the customer UI usable during frontend-only testing.
    console.warn('Backend unavailable. Using mock menu data.');
    return mockMenu;
  }
}

export async function getMenuItem(itemId) {
  const menu = await getMenu();
  return menu.find(item => String(item.itemId) === String(itemId));
}

export async function makeHorsePayPayment(paymentPayload) {
  return apiFetch('/api/payment/horsepay', {
    method: 'POST',
    body: JSON.stringify(paymentPayload),
  });
}