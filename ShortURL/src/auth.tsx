import {
  useCallback,
  useMemo,
  useRef,
  useState,
  type PropsWithChildren,
} from 'react'
import { ApiError } from './api-errors'
import { AuthContext, type TokenResponse } from './auth-context'

const storageKey = 'shorturl.session'

interface StoredSession {
  tokens: TokenResponse | null
  remember: boolean
}

function readStoredTokens(storage: Storage): TokenResponse | null {
  try {
    const stored = storage.getItem(storageKey)
    if (!stored) return null
    const value: unknown = JSON.parse(stored)
    if (
      typeof value === 'object' &&
      value !== null &&
      'accessToken' in value &&
      'refreshToken' in value &&
      typeof value.accessToken === 'string' &&
      typeof value.refreshToken === 'string'
    ) {
      return value as TokenResponse
    }
    storage.removeItem(storageKey)
  } catch {
    storage.removeItem(storageKey)
  }
  return null
}

function readSession(): StoredSession {
  const persistentTokens = readStoredTokens(localStorage)
  if (persistentTokens) {
    sessionStorage.removeItem(storageKey)
    return { tokens: persistentTokens, remember: true }
  }
  return { tokens: readStoredTokens(sessionStorage), remember: false }
}

async function responseData<T>(response: Response): Promise<T> {
  if (!response.ok) {
    let message = `Request failed (${response.status})`
    try {
      const body: unknown = await response.json()
      if (
        typeof body === 'object' &&
        body !== null &&
        'message' in body &&
        typeof body.message === 'string'
      ) {
        message = body.message
      }
    } catch {
      // The server may return an empty or non-JSON error response.
    }
    throw new ApiError(message, response.status)
  }
  if (response.status === 204) return undefined as T
  return (await response.json()) as T
}

export function AuthProvider({ children }: PropsWithChildren) {
  const [storedSession, setStoredSession] = useState<StoredSession>(readSession)
  const tokens = storedSession.tokens
  const tokenRef = useRef(tokens)
  const rememberSession = useRef(storedSession.remember)
  const refreshPromise = useRef<Promise<boolean> | null>(null)

  const saveTokens = useCallback((next: TokenResponse | null) => {
    tokenRef.current = next
    if (next) {
      const storage = rememberSession.current ? localStorage : sessionStorage
      const otherStorage = rememberSession.current ? sessionStorage : localStorage
      storage.setItem(storageKey, JSON.stringify(next))
      otherStorage.removeItem(storageKey)
      setStoredSession({ tokens: next, remember: rememberSession.current })
      return
    }

    localStorage.removeItem(storageKey)
    sessionStorage.removeItem(storageKey)
    rememberSession.current = false
    setStoredSession({ tokens: null, remember: false })
  }, [setStoredSession])

  const refresh = useCallback(async () => {
    const current = tokenRef.current
    if (!current?.refreshToken) {
      saveTokens(null)
      return false
    }
    if (refreshPromise.current) return refreshPromise.current

    const pending = (async () => {
      const response = await fetch('/api/auth/refresh', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ refreshToken: current.refreshToken }),
      })
      if (!response.ok) {
        saveTokens(null)
        return false
      }
      saveTokens(await response.json() as TokenResponse)
      return true
    })()
    refreshPromise.current = pending
    try {
      return await pending
    } finally {
      refreshPromise.current = null
    }
  }, [saveTokens])

  const request = useCallback(async <T,>(path: string, init: RequestInit = {}) => {
    const send = (accessToken?: string) => {
      const headers = new Headers(init.headers)
      if (init.body && !headers.has('Content-Type')) {
        headers.set('Content-Type', 'application/json')
      }
      if (accessToken) headers.set('Authorization', `Bearer ${accessToken}`)
      return fetch(path, { ...init, headers })
    }

    let response = await send(tokenRef.current?.accessToken)
    if (response.status === 401 && tokenRef.current?.refreshToken) {
      if (await refresh()) response = await send(tokenRef.current?.accessToken)
    }
    return responseData<T>(response)
  }, [refresh])

  const login = useCallback(async (email: string, password: string, remember: boolean) => {
    const response = await fetch('/api/auth/login', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ email, password }),
    })
    const nextTokens = await responseData<TokenResponse>(response)
    rememberSession.current = remember
    saveTokens(nextTokens)
  }, [saveTokens])

  const logout = useCallback(async () => {
    const current = tokenRef.current
    try {
      if (current?.refreshToken) {
        await fetch('/api/auth/logout', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ refreshToken: current.refreshToken }),
        })
      }
    } finally {
      saveTokens(null)
    }
  }, [saveTokens])

  const clearSession = useCallback(() => saveTokens(null), [saveTokens])

  const value = useMemo(() => ({
    authenticated: tokens !== null,
    login,
    logout,
    clearSession,
    request,
  }), [tokens, login, logout, clearSession, request])

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
