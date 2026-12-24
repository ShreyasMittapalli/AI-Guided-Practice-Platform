let accessToken = ''
let refreshPromise = null
let expiryNotified = false
let handlers = {}

export function setApiToken(token) {
  accessToken = token || ''
  if (accessToken) expiryNotified = false
}

export function setAuthHandlers(next) {
  handlers = next || {}
}

function refreshAccessToken() {
  if (!refreshPromise) {
    refreshPromise = fetch('/api/v1/auth/refresh', {
      method: 'POST',
      credentials: 'include',
    })
      .then(async response => {
        if (!response.ok) return null
        const body = await response.json().catch(() => null)
        return body?.accessToken ? body : null
      })
      .catch(() => null)
      .finally(() => { refreshPromise = null })
  }
  return refreshPromise
}

export async function apiFetch(path, options = {}) {
  const { skipAuth = false, ...init } = options

  const send = token => {
    const headers = new Headers(init.headers || {})
    if (!skipAuth && token) headers.set('Authorization', `Bearer ${token}`)
    return fetch(path, { ...init, headers, credentials: 'include' })
  }

  let response = await send(skipAuth ? '' : accessToken)
  if (response.status === 401 && !skipAuth) {
    const refreshed = await refreshAccessToken()
    if (refreshed?.accessToken) {
      accessToken = refreshed.accessToken
      expiryNotified = false
      handlers.onTokenRefreshed?.(refreshed)
      response = await send(accessToken)
    }
    if (response.status === 401 && !expiryNotified) {
      expiryNotified = true
      accessToken = ''
      handlers.onSessionExpired?.()
    }
  }
  return response
}

export async function apiJson(path, options = {}) {
  const { body, headers, ...rest } = options
  const init = { ...rest, headers: { ...(headers || {}) } }
  if (body !== undefined) {
    if (typeof body === 'string' || body instanceof FormData) {
      init.body = body
    } else {
      init.body = JSON.stringify(body)
      if (!init.headers['Content-Type'] && !init.headers['content-type']) {
        init.headers['Content-Type'] = 'application/json'
      }
    }
  }

  const response = await apiFetch(path, init)
  if (response.status === 204) return null
  const payload = await response.json().catch(() => null)
  if (!response.ok) {
    const message = payload?.detail
      || (response.status === 401 ? 'Your session expired. Please sign in again.' : `Request failed (${response.status})`)
    const error = new Error(message)
    error.status = response.status
    error.payload = payload
    throw error
  }
  return payload
}
