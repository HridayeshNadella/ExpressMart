const API_URL = import.meta.env.VITE_API_URL || 'http://localhost:8081';
export const ASSISTANT_URL = import.meta.env.VITE_ASSISTANT_URL || 'http://localhost:8000';

export class ApiError extends Error {
  constructor(message, status) {
    super(message);
    this.status = status;
  }
}

// Calls the backend. If it fails, the error's message can be shown to the shopper.
// With "file" the answer is a file, such as a PDF, and not JSON.
export async function api(path, { method = 'GET', body, token, url = API_URL, file = false } = {}) {
  const headers = {};
  if (body) headers['Content-Type'] = 'application/json';
  if (token) headers.Authorization = `Bearer ${token}`;

  let response;
  try {
    response = await fetch(url + path, { method, headers, body: body && JSON.stringify(body) });
  } catch {
    const who = url === ASSISTANT_URL ? 'the assistant' : 'the shop';
    throw new ApiError(`Can't reach ${who} right now. Please try again in a moment.`, 0);
  }
  if (file && response.ok) return response.blob();
  const data = await response.json().catch(() => null);
  if (!response.ok) {
    const message = typeof data?.detail === 'string' ? data.detail : 'Something went wrong. Please try again.';
    throw new ApiError(message, response.status);
  }
  return data;
}
