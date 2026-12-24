import React, { useEffect, useRef, useState } from 'react'
import { Icon, GoogleMark } from './Icons'
import LearningArt from './LearningArt'
import AppShell from './AppShell'
import { setApiToken, setAuthHandlers } from './api'

let sessionRestorePromise
function restoreSession() {
  if (!sessionRestorePromise) {
    sessionRestorePromise = fetch('/api/v1/auth/refresh', {
      method: 'POST',
      credentials: 'include',
    })
      .then(response => (response.ok ? response.json() : null))
      .catch(() => null)
  }
  return sessionRestorePromise
}

const roles = [
  { id: 'student', label: 'Student' },
  { id: 'teacher', label: 'Teacher' },
  { id: 'parent', label: 'Parent' },
]

let googleScriptPromise
function loadGoogleScript() {
  if (window.google?.accounts?.id) return Promise.resolve()
  if (!googleScriptPromise) {
    googleScriptPromise = new Promise((resolve, reject) => {
      const script = document.createElement('script')
      script.src = 'https://accounts.google.com/gsi/client'
      script.async = true
      script.defer = true
      script.onload = resolve
      script.onerror = () => {
        googleScriptPromise = null
        reject(new Error('Failed to load Google Identity Services'))
      }
      document.head.appendChild(script)
    })
  }
  return googleScriptPromise
}

function App() {
  const [role, setRole] = useState('student')
  const [method, setMethod] = useState('phone')
  const [googleClientId, setGoogleClientId] = useState('')
  const [googleConfigReady, setGoogleConfigReady] = useState(false)
  const googleButtonRef = useRef(null)
  const methodTouched = useRef(false)
  const [showPassword, setShowPassword] = useState(false)
  const [notice, setNotice] = useState('')
  const [noticeTone, setNoticeTone] = useState('info')
  const [helpOpen, setHelpOpen] = useState(false)
  const [phone, setPhone] = useState('')
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [newPassword, setNewPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const [mustChangePassword, setMustChangePassword] = useState(false)
  const [needsCurrentPassword, setNeedsCurrentPassword] = useState(false)
  const [accessToken, setAccessToken] = useState('')
  const [user, setUser] = useState(null)
  const [checkingSession, setCheckingSession] = useState(true)
  const [signingOut, setSigningOut] = useState(false)
  const [loading, setLoading] = useState(false)

  function applyAccessToken(token) {
    setApiToken(token || '')
    setAccessToken(token || '')
  }

  useEffect(() => {
    setAuthHandlers({
      onTokenRefreshed: body => {
        applyAccessToken(body.accessToken)
        if (body.user) {
          setUser(body.user)
          if (!body.user.mustChangePassword) setMustChangePassword(false)
        }
      },
      onSessionExpired: () => {
        applyAccessToken('')
        setUser(null)
        setMustChangePassword(false)
        setNeedsCurrentPassword(false)
        setRole('student')
        setMethod('phone')
        methodTouched.current = false
        setPhone('')
        setUsername('')
        setPassword('')
        setNewPassword('')
        setConfirmPassword('')
        setShowPassword(false)
        setNotice('Your session expired. Please sign in again.')
        setNoticeTone('error')
        setHelpOpen(false)
        setSigningOut(false)
        window.history.replaceState(null, '', window.location.pathname + window.location.search)
      },
    })
    return () => setAuthHandlers({})
  }, [])

  useEffect(() => {
    let cancelled = false
    restoreSession()
      .then(body => {
        if (cancelled || !body?.accessToken || !body?.user) return
        applyAccessToken(body.accessToken)
        setUser(body.user)
        if (body.user.mustChangePassword) {
          setMustChangePassword(true)
          setNeedsCurrentPassword(true)
        }
      })
      .finally(() => {
        if (!cancelled) setCheckingSession(false)
      })
    return () => { cancelled = true }
  }, [])

  useEffect(() => {
    let cancelled = false
    fetch('/api/v1/auth/google/config')
      .then(response => (response.ok ? response.json() : null))
      .then(body => {
        if (cancelled) return
        setGoogleClientId(body?.enabled && body?.clientId ? body.clientId : '')
      })
      .catch(() => {})
      .finally(() => { if (!cancelled) setGoogleConfigReady(true) })
    return () => { cancelled = true }
  }, [])

  useEffect(() => {
    if (googleConfigReady && googleClientId && role !== 'student'
        && !methodTouched.current && !mustChangePassword) {
      setMethod('google')
    }
  }, [googleConfigReady, googleClientId, role, mustChangePassword])

  useEffect(() => {
    if (checkingSession || user || role === 'student' || method !== 'google'
        || !googleClientId || mustChangePassword) return
    let cancelled = false
    loadGoogleScript()
      .then(() => {
        if (cancelled) return
        const container = googleButtonRef.current
        if (!container || !window.google?.accounts?.id) return
        container.innerHTML = ''
        window.google.accounts.id.initialize({
          client_id: googleClientId,
          callback: response => {
            if (response?.credential) {
              signInWithGoogle(response.credential, role)
            } else {
              showNotice('Google sign-in did not return a credential. Please try again.', 'error')
            }
          },
        })
        window.google.accounts.id.renderButton(container, {
          theme: 'filled_black',
          size: 'large',
          shape: 'pill',
          text: 'continue_with',
          width: 280,
        })
      })
      .catch(() => {
        if (!cancelled) {
          showNotice('Could not load Google sign-in. Check your connection and try again.', 'error')
        }
      })
    return () => { cancelled = true }
  }, [role, method, googleClientId, mustChangePassword, checkingSession, user])

  function showNotice(message, tone = 'info') {
    setNotice(message)
    setNoticeTone(tone)
  }
  function changeRole(next) {
    setRole(next)
    methodTouched.current = false
    setMethod(googleClientId ? 'google' : 'phone')
    setShowPassword(false)
    setNotice('')
    setNoticeTone('info')
    setPhone('')
    setUsername('')
    setPassword('')
    setNewPassword('')
    setConfirmPassword('')
    setMustChangePassword(false)
    setNeedsCurrentPassword(false)
    applyAccessToken('')
    setUser(null)
    setLoading(false)
  }
  async function signInWithPhone(event) {
    event.preventDefault()
    setNotice('')
    setLoading(true)
    try {
      const response = await fetch('/api/v1/auth/login', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        credentials: 'include',
        body: JSON.stringify({ phone, password, role: role.toUpperCase() }),
      })
      const body = await response.json().catch(() => null)
      if (!response.ok) {
        showNotice(body?.detail || 'Unable to sign in. Check your phone number and password.', 'error')
        return
      }
      applyAccessToken(body.accessToken)
      setUser(body.user)
      if (body.user?.mustChangePassword) {
        setMustChangePassword(true)
        showNotice('For your first sign-in, choose a new password.', 'info')
      } else {
        setPassword('')
        showNotice(`Signed in as ${body.user.fullName} (${body.user.role.toLowerCase()}).`, 'success')
      }
    } catch {
      showNotice('Could not reach the server. Please try again.', 'error')
    } finally {
      setLoading(false)
    }
  }
  async function signInWithGoogle(credential, selectedRole) {
    setNotice('')
    setLoading(true)
    try {
      const response = await fetch('/api/v1/auth/google', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        credentials: 'include',
        body: JSON.stringify({ idToken: credential, role: selectedRole.toUpperCase() }),
      })
      const body = await response.json().catch(() => null)
      if (!response.ok) {
        showNotice(body?.detail || 'Unable to sign in with Google. Please try again.', 'error')
        return
      }
      applyAccessToken(body.accessToken)
      setUser(body.user)
      setPassword('')
      showNotice(`Signed in as ${body.user.fullName} (${body.user.role.toLowerCase()}).`, 'success')
    } catch {
      showNotice('Could not reach the server. Please try again.', 'error')
    } finally {
      setLoading(false)
    }
  }
  async function signInStudent(event) {
    event.preventDefault()
    setNotice('')
    setLoading(true)
    try {
      const response = await fetch('/api/v1/auth/student/login', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        credentials: 'include',
        body: JSON.stringify({ username, password }),
      })
      const body = await response.json().catch(() => null)
      if (!response.ok) {
        showNotice(body?.detail || 'Unable to sign in. Check your username and password.', 'error')
        return
      }
      applyAccessToken(body.accessToken)
      setUser(body.user)
      if (body.user?.mustChangePassword) {
        setMustChangePassword(true)
        showNotice('For your first sign-in, choose a new password.', 'info')
      } else {
        setPassword('')
        showNotice(`Signed in as ${body.user.fullName} (student).`, 'success')
      }
    } catch {
      showNotice('Could not reach the server. Please try again.', 'error')
    } finally {
      setLoading(false)
    }
  }
  async function changePassword(event) {
    event.preventDefault()
    if (!newPassword || !confirmPassword) {
      showNotice('Enter and confirm your new password.', 'error')
      return
    }
    if (newPassword !== confirmPassword) {
      showNotice('New passwords do not match.', 'error')
      return
    }
    setNotice('')
    setLoading(true)
    try {
      const response = await fetch('/api/v1/auth/password', {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          Authorization: `Bearer ${accessToken}`,
        },
        credentials: 'include',
        body: JSON.stringify({ currentPassword: password, newPassword }),
      })
      const body = await response.json().catch(() => null)
      if (!response.ok) {
        showNotice(body?.detail || 'Unable to change password. Please try again.', 'error')
        return
      }
      applyAccessToken(body.accessToken)
      setUser(body.user)
      setMustChangePassword(false)
      setNeedsCurrentPassword(false)
      setPassword('')
      setNewPassword('')
      setConfirmPassword('')
      setUsername('')
      showNotice(`Password updated. Signed in as ${body.user.fullName} (${body.user.role.toLowerCase()}).`, 'success')
    } catch {
      showNotice('Could not reach the server. Please try again.', 'error')
    } finally {
      setLoading(false)
    }
  }

  async function signOut() {
    setSigningOut(true)
    try {
      await fetch('/api/v1/auth/logout', { method: 'POST', credentials: 'include' })
    } catch {
      // The local session is cleared even if the network request fails.
    }
    setUser(null)
    applyAccessToken('')
    setMustChangePassword(false)
    setNeedsCurrentPassword(false)
    setRole('student')
    setMethod('phone')
    methodTouched.current = false
    setPhone('')
    setUsername('')
    setPassword('')
    setNewPassword('')
    setConfirmPassword('')
    setShowPassword(false)
    setNotice('You have been signed out.', 'info')
    setNoticeTone('info')
    setHelpOpen(false)
    setSigningOut(false)
    window.history.replaceState(null, '', window.location.pathname + window.location.search)
  }

  if (checkingSession) {
    return <div className="app-shell">
      <header className="site-header">
        <div className="brand">
          <div className="brand-mark"><Icon name="book" size={27}/></div>
          <div><div className="brand-name">Guided Practice</div><div className="brand-caption">AI learning platform</div></div>
        </div>
      </header>
      <main className="main-content">
        <section className="session-loading" role="status" aria-live="polite">
          <span className="loading-spinner" aria-hidden="true"/>
          <strong>Checking your session</strong>
          <span>Restoring your secure workspace…</span>
        </section>
      </main>
      <footer className="site-footer"><span>Guided Practice</span><span className="footer-divider"/> <span>School learning workspace</span></footer>
    </div>
  }

  if (user && accessToken && !mustChangePassword) {
    return <AppShell user={user} onSignOut={signOut} signingOut={signingOut}/>
  }

  return <div className="app-shell">
    <header className="site-header">
      <div className="brand">
        <div className="brand-mark"><Icon name="book" size={27}/></div>
        <div><div className="brand-name">Guided Practice</div><div className="brand-caption">AI learning platform</div></div>
      </div>
      <div className="portal-tag"><Icon name="school" size={17}/><span>School portal</span></div>
    </header>

    <main className="main-content">
      <section className="login-card" aria-label="School portal sign in">
        <aside className="story-panel">
          <div className="story-pattern" aria-hidden="true"/>
          <div className="story-content">
            <div className="eyebrow"><span className="eyebrow-line"/> GUIDED LEARNING</div>
            <h1>Every step is<br/>progress.</h1>
            <p>Practice with purpose, build confidence, and learn at your own pace.</p>
            <LearningArt/>
            <div className="story-footer"><span className="story-dot"/> A space for curious minds</div>
          </div>
        </aside>

        <section className="form-panel">
          <div className="form-content">
            <div className="section-kicker"><span/> SCHOOL WORKSPACE</div>
            <h2>Welcome back</h2>
            <p className="intro">Choose your role to continue to your learning space.</p>

            <div className="role-tabs" role="group" aria-label="Choose your role">
              {roles.map(item => <button key={item.id} type="button"
                className={role === item.id ? 'role-tab selected' : 'role-tab'}
                aria-pressed={role === item.id} onClick={() => changeRole(item.id)}>
                <Icon name={item.id} size={20}/><span>{item.label}</span>
              </button>)}
            </div>

            {mustChangePassword ?
              <form key="change-password" className="sign-in-form" onSubmit={changePassword}>
                <p className="form-hint">First sign-in: choose a new password different from the one you just used.</p>
                {needsCurrentPassword && <>
                  <label htmlFor="current-password">Current password</label>
                  <div className="input-wrap"><Icon name="lock" size={19}/><input id="current-password" name="currentPassword" type={showPassword ? 'text' : 'password'} placeholder="Enter your temporary password" autoComplete="current-password" value={password} onChange={e => setPassword(e.target.value)} required/></div>
                </>}
                <label htmlFor="new-password">New password</label>
                <div className="input-wrap"><Icon name="lock" size={19}/><input id="new-password" name="newPassword" type={showPassword ? 'text' : 'password'} placeholder="Enter a new password" autoComplete="new-password" value={newPassword} onChange={e => setNewPassword(e.target.value)} required/>
                  <button className="icon-button" type="button" aria-label={showPassword ? 'Hide password' : 'Show password'} onClick={() => setShowPassword(!showPassword)}><Icon name="eye" size={19}/></button>
                </div>
                <label htmlFor="confirm-password">Confirm password</label>
                <div className="input-wrap"><Icon name="lock" size={19}/><input id="confirm-password" name="confirmPassword" type={showPassword ? 'text' : 'password'} placeholder="Confirm your new password" autoComplete="new-password" value={confirmPassword} onChange={e => setConfirmPassword(e.target.value)} required/></div>
                <button className="primary-button" type="submit" disabled={loading}>{loading ? 'Saving…' : 'Save new password'}</button>
              </form> :
              role === 'student' ?
              <form key="student" className="sign-in-form" onSubmit={signInStudent}>
                <label htmlFor="username">Username</label>
                <div className="input-wrap"><Icon name="user" size={19}/><input id="username" name="username" placeholder="Enter your username" autoComplete="username" value={username} onChange={e => setUsername(e.target.value)} required/></div>
                <label htmlFor="password">Password</label>
                <div className="input-wrap"><Icon name="lock" size={19}/><input id="password" name="password" type={showPassword ? 'text' : 'password'} placeholder="Enter your password" autoComplete="current-password" value={password} onChange={e => setPassword(e.target.value)} required/>
                  <button className="icon-button" type="button" aria-label={showPassword ? 'Hide password' : 'Show password'} onClick={() => setShowPassword(!showPassword)}><Icon name="eye" size={19}/></button>
                </div>
                <button className="primary-button" type="submit" disabled={loading}>{loading ? 'Signing in…' : 'Sign in as student'} {!loading && <Icon name="arrow" size={20}/>}</button>
              </form>
              : <div className="sign-in-form">
              <div className="method-switch" role="group" aria-label="Sign-in method">
                <button type="button" className={method === 'google' ? 'active' : ''} onClick={() => { methodTouched.current = true; setMethod('google'); setNotice(''); setNoticeTone('info') }}>Google</button>
                <button type="button" className={method === 'phone' ? 'active' : ''} onClick={() => { methodTouched.current = true; setMethod('phone'); setNotice(''); setNoticeTone('info') }}>Phone</button>
              </div>
              {method === 'google' ? <div className="google-signin">
                {googleClientId ? <>
                  <div ref={googleButtonRef} className="google-button-host"/>
                  <p className="form-hint">Use the Google account whose email is registered with your school.</p>
                </> : <>
                  <button type="button" className="google-button" disabled><GoogleMark/> Continue with Google</button>
                  <p className="form-hint">{googleConfigReady ? 'Google sign-in is not configured yet. Use Phone for now.' : 'Checking Google sign-in…'}</p>
                </>}
              </div> :
                <form className="phone-form" onSubmit={signInWithPhone}>
                  <label htmlFor="phone">Phone number</label>
                  <div className="input-wrap"><Icon name="phone" size={19}/><input id="phone" name="phone" type="tel" placeholder="Include country code" autoComplete="tel" value={phone} onChange={e => setPhone(e.target.value)} required/></div>
                  <label htmlFor="phone-password">Password</label>
                  <div className="input-wrap"><Icon name="lock" size={19}/><input id="phone-password" name="password" type={showPassword ? 'text' : 'password'} placeholder="Enter your password" autoComplete="current-password" value={password} onChange={e => setPassword(e.target.value)} required/>
                    <button className="icon-button" type="button" aria-label={showPassword ? 'Hide password' : 'Show password'} onClick={() => setShowPassword(!showPassword)}><Icon name="eye" size={19}/></button>
                  </div>
                  <p className="form-hint">Use the phone number registered with your school.</p>
                  <button className="primary-button" type="submit" disabled={loading}>{loading ? 'Signing in…' : `Sign in as ${role}`} {!loading && <Icon name="arrow" size={20}/>}</button>
                </form>}
            </div>}

            {notice && <p className={`notice ${noticeTone}`} role="status">{notice}</p>}
            <div className="help-area">
              <button type="button" className="help-button" aria-expanded={helpOpen} onClick={() => setHelpOpen(!helpOpen)}>
                <Icon name="help" size={18}/> Need help signing in?
              </button>
              {helpOpen && <p className="help-copy">Contact your teacher or school administrator for help with your account.</p>}
            </div>
          </div>
        </section>
      </section>
    </main>

    <footer className="site-footer"><span>Guided Practice</span><span className="footer-divider"/> <span>School learning workspace</span></footer>
  </div>
}
export default App
